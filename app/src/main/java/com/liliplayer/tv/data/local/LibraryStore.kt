package com.liliplayer.tv.data.local

import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.domain.Profile
import com.liliplayer.tv.domain.ProfileType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LibraryItem(
    val item: MediaItem,
    val favorite: Boolean,
    val watchedAt: Long,
    val position: Long,
    val duration: Long,
    val episodeId: String = "",
    val completed: Boolean = false,
)

class LibraryStore(private val dao: LiLiDao) {
    /** Oku-değiştir-yaz işlemleri birbirini ezmesin. */
    private val lock = Mutex()

    private fun toProfile(it: ProfileEntity) = Profile(
        it.id, it.name, ProfileType.valueOf(it.type), it.url, it.username, it.password, it.cloudId, it.cloudRevision,
    )

    val profiles: Flow<List<Profile>> = dao.profiles().map { list -> list.map(::toProfile) }

    suspend fun save(profile: Profile): Long {
        val entity = ProfileEntity(
            profile.id, profile.name, profile.type.name, profile.url, profile.username, profile.password,
            profile.cloudId, profile.cloudRevision,
        )
        if (profile.id == 0L) return dao.insert(entity)
        dao.update(entity)
        return profile.id
    }

    suspend fun delete(profileId: Long) {
        dao.deleteLibrary(profileId)
        dao.deleteProfile(profileId)
    }

    /** Panelden gelen profil (en fazla bir tane). */
    suspend fun cloudProfile(): Profile? = lock.withLock { dao.cloudProfile()?.let(::toProfile) }

    /**
     * Panelden gelen profili yerel profile yazar. Aynı bulut profili güncellenirse satır (ve favori/geçmiş) korunur;
     * panelde farklı bir profil atanmışsa eski bulut profili ve geçmişi silinip yenisi eklenir.
     * @return yerel profil kimliği
     */
    suspend fun installCloudProfile(
        cloudId: String, revision: Long, name: String, type: ProfileType, url: String, username: String, password: String,
    ): Long = lock.withLock {
        val existing = dao.cloudProfile()
        if (existing != null && existing.cloudId == cloudId) {
            dao.update(existing.copy(
                name = name, type = type.name, url = url, username = username, password = password, cloudRevision = revision,
            ))
            existing.id
        } else {
            if (existing != null) {
                dao.deleteLibrary(existing.id)
                dao.deleteProfile(existing.id)
            }
            dao.insert(ProfileEntity(0, name, type.name, url, username, password, cloudId, revision))
        }
    }

    /** Panelde atama kalktı: bulut profili ve geçmişi cihazdan silinir. */
    suspend fun removeCloudProfile() {
        lock.withLock {
            val row = dao.cloudProfile()
            if (row != null) {
                dao.deleteLibrary(row.id)
                dao.deleteProfile(row.id)
            }
        }
    }

    /** Bağlantı kesildi: profil cihazda yerel profil olarak kalır (veri kaybı olmaz). */
    suspend fun detachCloudProfile() {
        lock.withLock { dao.detachCloud() }
    }

    fun library(profileId: Long): Flow<List<LibraryItem>> = dao.library(profileId).map { list ->
        list.map {
            val type = MediaType.valueOf(it.type)
            LibraryItem(
                MediaItem(
                    it.itemId, it.title, type, poster = it.poster, url = it.url,
                    year = it.year, genre = it.genre, description = it.description, epgId = it.epgId,
                    remoteId = it.remoteId, season = it.season, episode = it.episode,
                    note = if (type == MediaType.SERIES && it.watchedAt > 0 && it.episode > 0)
                        "Sezon ${it.season} • Bölüm ${it.episode}" else "",
                ),
                it.favorite, it.watchedAt, it.position, it.duration, it.episodeId, it.completed,
            )
        }
    }

    suspend fun toggleFavorite(profileId: Long, item: MediaItem) = change(profileId, item) {
        it.copy(favorite = !it.favorite)
    }

    /**
     * Film ve kanallar kendi kimliğiyle, bölümler ise dizinin kimliğiyle tek kayıt olarak tutulur:
     * bölüm değişince aynı dizi kaydı güncellenir.
     */
    suspend fun saveProgress(profileId: Long, item: MediaItem, position: Long, duration: Long) {
        // Son %5'e gelindiyse izlenmiş sayılır ve baştan başlar.
        val finished = duration > 0 && position > duration * 95 / 100
        val shown = if (finished) 0 else position
        val now = System.currentTimeMillis()
        if (item.type == MediaType.EPISODE && item.remoteId.startsWith("series:")) {
            val series = MediaItem(
                item.remoteId, item.seriesTitle.ifBlank { item.title }, MediaType.SERIES,
                poster = item.seriesPoster.ifBlank { item.poster },
                remoteId = item.remoteId.removePrefix("series:"),
            )
            change(profileId, series) {
                it.copy(
                    watchedAt = now, episodeId = item.id, season = item.season, episode = item.episode,
                    position = shown, duration = duration, completed = finished,
                )
            }
        } else {
            change(profileId, item) {
                it.copy(watchedAt = now, position = shown, duration = duration, completed = finished)
            }
        }
    }

    /** Katalog yüklenince dizi kayıtlarının ad ve afişini güncel katalogla eşitler. */
    suspend fun syncSeries(profileId: Long, series: List<MediaItem>) = lock.withLock {
        val byId = series.associateBy { it.id }
        library(profileId).first().filter { it.item.type == MediaType.SERIES }.forEach { saved ->
            val current = byId[saved.item.id] ?: return@forEach
            if (current.title != saved.item.title || current.remoteId != saved.item.remoteId ||
                (saved.item.poster.isBlank() && current.poster.isNotBlank())
            ) {
                dao.entry(profileId, current.id)?.let {
                    dao.upsert(it.copy(title = current.title, remoteId = current.remoteId,
                        poster = current.poster.ifBlank { it.poster }))
                }
            }
        }
    }

    suspend fun clearHistory(profileId: Long) = lock.withLock {
        dao.deleteWatchedOnly(profileId)
        dao.resetHistory(profileId)
    }

    suspend fun position(profileId: Long, item: MediaItem): Long {
        if (item.type == MediaType.EPISODE) {
            val row = dao.entry(profileId, item.remoteId)
            return if (row != null && row.episodeId == item.id) row.position else 0
        }
        return dao.entry(profileId, item.id)?.position ?: 0
    }

    private suspend fun change(profileId: Long, item: MediaItem, transform: (LibraryEntity) -> LibraryEntity) {
        lock.withLock {
            val current = dao.entry(profileId, item.id) ?: LibraryEntity(
                profileId, item.id, item.title, item.type.name, item.poster, item.url, item.year,
                item.genre, item.description, item.epgId, item.remoteId, item.season, item.episode,
                favorite = false, watchedAt = 0, position = 0, duration = 0, episodeId = "", completed = false,
            )
            // Bağlantı bilgisi değişmiş olabilir; güncel adresi yaz.
            dao.upsert(transform(current.copy(title = item.title, url = item.url, remoteId = item.remoteId)))
        }
    }
}

package com.liliplayer.tv.ui.main

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liliplayer.tv.LiLiApp
import com.liliplayer.tv.data.local.LibraryItem
import com.liliplayer.tv.domain.Catalog
import com.liliplayer.tv.domain.Hidden
import com.liliplayer.tv.domain.hiddenIds
import com.liliplayer.tv.domain.visible
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.domain.Profile
import com.liliplayer.tv.domain.Shelf
import com.liliplayer.tv.domain.ProfileType
import com.liliplayer.tv.domain.Program
import com.liliplayer.tv.player.PlayRequest
import com.liliplayer.tv.player.PlayerActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LiLiApp
    private val prefs = app.getSharedPreferences("liliplayer", Context.MODE_PRIVATE)

    var profiles by mutableStateOf<List<Profile>>(emptyList()); private set
    var active by mutableStateOf<Profile?>(null); private set
    /** Profil listesi veritabanından en az bir kez okundu mu? (okunmadan "profil yok" denmez) */
    var profilesLoaded by mutableStateOf(false); private set
    private var fullCatalog by mutableStateOf(Catalog())
    var hidden by mutableStateOf<Set<String>>(emptySet()); private set
    var pin by mutableStateOf(""); private set

    /** Gizlenenler çıkarılmış katalog. */
    val catalog by derivedStateOf { fullCatalog.visible(hidden) }
    val allCatalog get() = fullCatalog
    private val hiddenIds by derivedStateOf { fullCatalog.hiddenIds(hidden) }
    var library by mutableStateOf<List<LibraryItem>>(emptyList()); private set
    var guide by mutableStateOf<Map<String, List<Program>>>(emptyMap()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    /** Açık detay sayfası. */
    var detail by mutableStateOf<MediaItem?>(null)

    /** Detaydan veya oynatıcıdan dönünce odaklanacak öğe. */
    var lastOpened: String? = null
    /** Sol menüden her bölüm seçişte artar (kategori panelini yeniden açmak için). */
    var railEntry by mutableStateOf(0)
    val selectedCategory = mutableStateMapOf<String, String>()

    val cloud get() = app.cloud
    val updater get() = app.updater
    val cloudStable get() = app.cloudStore.stableNumber
    private var pendingActivate = 0L

    private var loadJob: Job? = null
    private var libraryJob: Job? = null

    val favorites get() = library.filter { it.favorite }.map { it.item }.filter(::isVisible)
    val history get() = library.filter { it.watchedAt > 0 }.map { it.item }.filter(::isVisible)

    private fun isVisible(item: MediaItem): Boolean {
        if (hidden.isEmpty()) return true
        // Katalog yüklenmeden neyin gizli olduğu bilinemez.
        if (loading || error != null) return false
        val series = if (item.type == MediaType.EPISODE) item.remoteId else item.id
        return Hidden.item(item.id) !in hidden && item.id !in hiddenIds && series !in hiddenIds
    }

    fun setHidden(key: String, value: Boolean) {
        val profile = active ?: return
        hidden = if (value) hidden + key else hidden - key
        prefs.edit().putStringSet("hidden_${profile.id}", HashSet(hidden)).apply()
    }

    fun updatePin(value: String) {
        pin = value
        prefs.edit().putString("pin", value).apply()
    }

    fun clearSearch() {
        selectedCategory.remove("search")
        selectedCategory.remove("liveQuery")
    }

    fun clearHistory() {
        val profile = active ?: return
        viewModelScope.launch { app.library.clearHistory(profile.id) }
    }

    init {
        pin = prefs.getString("pin", "").orEmpty()
        viewModelScope.launch {
            app.library.profiles.collect { list ->
                profiles = list
                profilesLoaded = true
                val current = active
                val pending = list.firstOrNull { it.id == pendingActivate }
                if (pending != null) {
                    // Panelden yeni profil geldi: otomatik geç.
                    pendingActivate = 0L
                    activate(pending)
                } else if (current == null || list.none { it.id == current.id }) {
                    val saved = prefs.getLong("profile", 0)
                    val next = list.firstOrNull { it.id == saved } ?: list.firstOrNull()
                    if (next != null) activate(next) else clear()
                } else {
                    val updated = list.first { it.id == current.id }
                    if (updated != current) {
                        // Panelde adres/kullanıcı/şifre değiştiyse yeniden yükle.
                        val changed = updated.url != current.url || updated.username != current.username ||
                            updated.password != current.password
                        if (changed) activate(updated) else active = updated
                    }
                }
            }
        }
        viewModelScope.launch {
            app.cloud.installed.collect { id ->
                val ready = profiles.firstOrNull { it.id == id }
                if (ready != null) activate(ready) else pendingActivate = id
            }
        }
        app.cloud.startAutoSync()
    }

    private fun clear() {
        loadJob?.cancel()
        libraryJob?.cancel()
        active = null
        fullCatalog = Catalog()
        hidden = emptySet()
        library = emptyList()
        guide = emptyMap()
        loading = false
        error = null
        detail = null
    }

    fun activate(profile: Profile) {
        clear()
        active = profile
        hidden = prefs.getStringSet("hidden_${profile.id}", emptySet())?.toSet().orEmpty()
        selectedCategory.clear()
        prefs.edit().putLong("profile", profile.id).apply()
        libraryJob = viewModelScope.launch { app.library.library(profile.id).collect { library = it } }
        reload()
    }

    fun reload() {
        val profile = active ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            try {
                val loaded = app.repository.load(profile)
                fullCatalog = loaded
                viewModelScope.launch { app.library.syncSeries(profile.id, loaded.series.items) }
                loading = false
                guide = app.repository.guide(loaded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Hata metni adres ve şifre içerebilir; yalnızca güvenli kısmı göster.
                error = if (e.message?.contains("://") == false) e.message
                else "Sunucuya bağlanılamadı. Adresi ve internet bağlantısını kontrol edin."
                loading = false
            } catch (e: OutOfMemoryError) {
                error = "Liste bu cihazın belleği için çok büyük."
                loading = false
            }
        }
    }

    fun addProfile(profile: Profile) {
        viewModelScope.launch {
            val id = app.library.save(profile)
            activate(profile.copy(id = id))
        }
    }

    fun deleteProfile(profile: Profile) {
        // Panelden yönetilen profil yalnızca panelden kaldırılır.
        if (profile.cloudId.isNotEmpty()) return
        prefs.edit().remove("hidden_${profile.id}").apply()
        viewModelScope.launch { app.library.delete(profile.id) }
    }

    /** Dizinin izleme kaydı (son izlenen bölüm), yoksa null. */
    fun seriesProgress(seriesId: String) = library.firstOrNull { it.item.id == seriesId && it.watchedAt > 0 }

    fun isFavorite(item: MediaItem) = library.any { it.favorite && it.item.id == item.id }

    fun resumePosition(item: MediaItem) = library.firstOrNull { it.item.id == item.id }?.position ?: 0

    fun toggleFavorite(item: MediaItem) {
        val profile = active ?: return
        viewModelScope.launch { app.library.toggleFavorite(profile.id, item) }
    }

    suspend fun movieDetail(item: MediaItem): MediaItem =
        active?.let { app.repository.movieDetail(it, item) } ?: item

    suspend fun episodes(series: MediaItem): List<MediaItem> =
        app.repository.episodes(checkNotNull(active), fullCatalog, series)

    suspend fun programs(channel: MediaItem): List<Program> {
        val profile = active ?: return emptyList()
        return if (profile.type == ProfileType.XTREAM) app.repository.shortEpg(profile, channel)
        else guide[channel.epgId].orEmpty()
    }

    fun play(context: Context, item: MediaItem, queue: List<MediaItem> = listOf(item), fromStart: Boolean = false) {
        val profile = active ?: return
        if (item.type == MediaType.SERIES) {
            detail = item
            return
        }
        viewModelScope.launch {
            val index = queue.indexOfFirst { it.id == item.id }
            val position = if (fromStart || item.type == MediaType.CHANNEL) 0L
            else app.library.position(profile.id, item)
            val shelf = when (item.type) {
                MediaType.MOVIE -> fullCatalog.movies
                MediaType.CHANNEL -> fullCatalog.live
                else -> Shelf()
            }
            val names = shelf.categories.associate { it.id to it.name }
            app.playRequest = if (index >= 0) PlayRequest(profile.id, queue, index, position, names)
            else PlayRequest(profile.id, listOf(item), 0, position, names)
            context.startActivity(Intent(context, PlayerActivity::class.java))
        }
    }

    /** Kartta OK: kanal ve bölüm oynar, film ve dizi detay açar. */
    fun open(context: Context, item: MediaItem, queue: List<MediaItem>) {
        lastOpened = item.id
        if (item.type == MediaType.MOVIE || item.type == MediaType.SERIES) detail = item
        else play(context, item, queue.filter { it.type == item.type })
    }
}

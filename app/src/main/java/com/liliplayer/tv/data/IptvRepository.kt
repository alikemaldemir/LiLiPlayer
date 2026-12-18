package com.liliplayer.tv.data

import com.liliplayer.tv.data.parser.M3uParser
import com.liliplayer.tv.data.parser.XmltvParser
import com.liliplayer.tv.data.parser.XtreamMapper
import com.liliplayer.tv.data.remote.IptvClient
import com.liliplayer.tv.domain.Catalog
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.Profile
import com.liliplayer.tv.domain.ProfileType
import com.liliplayer.tv.domain.Program
import com.liliplayer.tv.domain.Shelf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

class IptvRepository(private val client: IptvClient) {

    suspend fun load(profile: Profile): Catalog = withContext(Dispatchers.IO) {
        when (profile.type) {
            ProfileType.M3U -> client.api.file(profile.url.trim()).use { body ->
                body.charStream().buffered().useLines { M3uParser.parse(it) }
            }.also {
                if (it.live.items.isEmpty() && it.movies.items.isEmpty() && it.series.items.isEmpty()) {
                    throw IOException("Listede içerik bulunamadı. Bağlantıyı kontrol edin.")
                }
            }
            ProfileType.XTREAM -> loadXtream(profile)
        }
    }

    private suspend fun call(profile: Profile, action: String = "", extra: String = ""): Any =
        client.api.json(XtreamMapper.apiUrl(profile.url, profile.username, profile.password, action, extra))

    private suspend fun loadXtream(p: Profile): Catalog {
        val account = call(p)
        if (!XtreamMapper.isAuthorized(account)) {
            throw IOException("Giriş reddedildi. Kullanıcı adı, şifre veya abonelik durumunu kontrol edin.")
        }
        val ext = XtreamMapper.liveExtension(account)
        // Sunucuların eşzamanlı istek sınırına takılmamak için sırayla istenir.
        val live = Shelf(
            XtreamMapper.categories(call(p, "get_live_categories")),
            XtreamMapper.live(call(p, "get_live_streams"), p.url, p.username, p.password, ext),
        )
        val movies = Shelf(
            XtreamMapper.categories(call(p, "get_vod_categories")),
            XtreamMapper.movies(call(p, "get_vod_streams"), p.url, p.username, p.password),
        )
        val series = Shelf(
            XtreamMapper.categories(call(p, "get_series_categories")),
            XtreamMapper.series(call(p, "get_series")),
        )
        return Catalog(live, movies, series)
    }

    suspend fun movieDetail(profile: Profile, item: MediaItem): MediaItem = safe(item) {
        if (profile.type != ProfileType.XTREAM) item
        else XtreamMapper.movieDetail(call(profile, "get_vod_info", "&vod_id=${item.remoteId}"), item)
    }

    suspend fun episodes(profile: Profile, catalog: Catalog, series: MediaItem): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val list = if (profile.type == ProfileType.M3U) {
                catalog.episodes[series.remoteId].orEmpty()
            } else {
                val info = call(profile, "get_series_info", "&series_id=${series.remoteId}")
                XtreamMapper.episodes(info, profile.url, profile.username, profile.password)
            }
            // Bölümün remoteId alanı dizisini gösterir (son izlenen ve gizleme için).
            list.map {
                it.copy(
                    remoteId = series.id, poster = it.poster.ifEmpty { series.poster },
                    seriesTitle = series.title, seriesPoster = series.poster,
                )
            }
        }

    suspend fun shortEpg(profile: Profile, channel: MediaItem): List<Program> = safe(emptyList()) {
        XtreamMapper.programs(call(profile, "get_short_epg", "&stream_id=${channel.epgId}&limit=8"))
    }

    /** M3U listesindeki XMLTV rehberi. Anahtar: tvg-id. */
    suspend fun guide(catalog: Catalog): Map<String, List<Program>> = safe(emptyMap()) {
        val ids = catalog.live.items.map { it.epgId }.filter { it.isNotEmpty() }.toSet()
        if (catalog.epgUrl.isEmpty() || ids.isEmpty()) return@safe emptyMap()
        client.api.file(catalog.epgUrl).use { body ->
            val buffered = BufferedInputStream(body.byteStream())
            buffered.mark(2)
            val gzip = buffered.read() == 0x1f && buffered.read() == 0x8b
            buffered.reset()
            val now = System.currentTimeMillis()
            XmltvParser.parse(
                if (gzip) GZIPInputStream(buffered) else buffered,
                ids, now - 2 * HOUR, now + 12 * HOUR,
            )
        }
    }

    /** İsteğe bağlı veriler: hata olursa varsayılan döner, iptal korunur. */
    private suspend fun <T> safe(fallback: T, block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fallback
        }
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}

package com.liliplayer.tv.data.parser

import com.liliplayer.tv.domain.Category
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.domain.Program
import java.net.URLEncoder
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Xtream yanıtlarını modele çevirir. Sunucular sayıları bazen metin, bazen sayı
 * gönderdiği için alanlar tipten bağımsız okunur.
 */
object XtreamMapper {

    fun normalizeServer(input: String): String {
        val trimmed = input.trim().substringBefore("/player_api.php").trimEnd('/')
        return if (trimmed.contains("://")) trimmed else "http://$trimmed"
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun apiUrl(server: String, user: String, pass: String, action: String = "", extra: String = ""): String {
        val base = "${normalizeServer(server)}/player_api.php?username=${encode(user)}&password=${encode(pass)}"
        return base + (if (action.isEmpty()) "" else "&action=$action") + extra
    }

    fun streamUrl(server: String, kind: String, user: String, pass: String, id: String, ext: String) =
        "${normalizeServer(server)}/$kind/${encode(user)}/${encode(pass)}/$id.$ext"

    fun str(value: Any?): String = when (value) {
        null -> ""
        is Double -> if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
        is String -> if (value == "null") "" else value
        else -> value.toString()
    }

    fun asMap(value: Any?): Map<*, *> = value as? Map<*, *> ?: emptyMap<Any, Any>()

    private fun maps(value: Any?): List<Map<*, *>> =
        (value as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }

    fun isAuthorized(response: Any?): Boolean {
        val user = asMap(asMap(response)["user_info"])
        val status = str(user["status"])
        return str(user["auth"]) == "1" && (status.isEmpty() || status.equals("Active", true))
    }

    /** Canlı yayında HLS izinliyse m3u8, değilse MPEG-TS kullanılır. */
    fun liveExtension(response: Any?): String {
        val formats = asMap(asMap(response)["user_info"])["allowed_output_formats"] as? List<*>
        return if (formats == null || "m3u8" in formats) "m3u8" else "ts"
    }

    fun categories(response: Any?): List<Category> = maps(response)
        .map { Category(str(it["category_id"]), str(it["category_name"])) }
        .distinctBy { it.id }

    fun live(response: Any?, server: String, user: String, pass: String, ext: String): List<MediaItem> =
        maps(response).mapNotNull {
            val id = str(it["stream_id"])
            if (id.isEmpty()) null else MediaItem(
                "live:$id", str(it["name"]), MediaType.CHANNEL, str(it["category_id"]),
                str(it["stream_icon"]), streamUrl(server, "live", user, pass, id, ext),
                epgId = id, remoteId = id,
            )
        }.distinctBy { it.id }

    fun movies(response: Any?, server: String, user: String, pass: String): List<MediaItem> =
        maps(response).mapNotNull {
            val id = str(it["stream_id"])
            val ext = str(it["container_extension"]).ifEmpty { "mp4" }
            if (id.isEmpty()) null else MediaItem(
                "movie:$id", str(it["name"]), MediaType.MOVIE, str(it["category_id"]),
                str(it["stream_icon"]), streamUrl(server, "movie", user, pass, id, ext),
                year = str(it["year"]), remoteId = id,
                added = str(it["added"]).toLongOrNull() ?: 0,
                rating = str(it["rating"]).toDoubleOrNull() ?: 0.0,
            )
        }.distinctBy { it.id }

    fun series(response: Any?): List<MediaItem> = maps(response).mapNotNull {
        val id = str(it["series_id"])
        if (id.isEmpty()) null else MediaItem(
            "series:$id", str(it["name"]), MediaType.SERIES, str(it["category_id"]),
            str(it["cover"]), remoteId = id,
            year = str(it["releaseDate"]).ifEmpty { str(it["release_date"]) }.take(4),
            genre = str(it["genre"]), description = str(it["plot"]),
            added = str(it["last_modified"]).toLongOrNull() ?: 0,
            rating = str(it["rating"]).toDoubleOrNull() ?: 0.0,
        )
    }.distinctBy { it.id }

    fun movieDetail(response: Any?, base: MediaItem): MediaItem {
        val info = asMap(asMap(response)["info"])
        return base.copy(
            description = str(info["plot"]).ifEmpty { str(info["description"]) }.ifEmpty { base.description },
            genre = str(info["genre"]).ifEmpty { base.genre },
            year = str(info["releasedate"]).take(4).ifEmpty { base.year },
        )
    }

    fun episodes(response: Any?, server: String, user: String, pass: String): List<MediaItem> {
        val raw = asMap(response)["episodes"]
        // Bazı sunucular sezonları nesne, bazıları dizi olarak döndürür.
        val seasons: List<Any?> = when (raw) {
            is Map<*, *> -> raw.values.toList()
            is List<*> -> raw
            else -> emptyList()
        }
        return seasons.flatMap { maps(it) }.mapNotNull {
            val id = str(it["id"])
            val info = asMap(it["info"])
            val ext = str(it["container_extension"]).ifEmpty { "mp4" }
            if (id.isEmpty()) null else MediaItem(
                "ep:$id", str(it["title"]), MediaType.EPISODE,
                poster = str(info["movie_image"]),
                url = streamUrl(server, "series", user, pass, id, ext),
                description = str(info["plot"]), remoteId = id,
                season = str(it["season"]).toIntOrNull() ?: 1,
                episode = str(it["episode_num"]).toIntOrNull() ?: 0,
            )
        }.distinctBy { it.id }.sortedWith(compareBy({ it.season }, { it.episode }))
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun decode(value: String): String =
        runCatching { String(Base64.decode(value), Charsets.UTF_8) }.getOrDefault(value)

    fun programs(response: Any?): List<Program> = maps(asMap(response)["epg_listings"]).mapNotNull {
        val start = str(it["start_timestamp"]).toLongOrNull() ?: return@mapNotNull null
        val end = str(it["stop_timestamp"]).toLongOrNull() ?: return@mapNotNull null
        Program(decode(str(it["title"])), decode(str(it["description"])), start * 1000, end * 1000)
    }
}

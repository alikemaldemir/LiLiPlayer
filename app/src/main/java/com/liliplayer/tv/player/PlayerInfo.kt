package com.liliplayer.tv.player

import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import java.util.Locale

private val turkish = Locale("tr", "TR")

/** Oynatıcının sol üstünde gösterilen satırlar. */
fun infoLines(item: MediaItem, categories: Map<String, String>): List<String> = when (item.type) {
    MediaType.MOVIE -> listOf(
        item.title,
        listOf(item.year, categories[item.categoryId] ?: item.genre)
            .filter { it.isNotBlank() }.joinToString("  •  "),
    )
    MediaType.EPISODE -> listOf(
        item.seriesTitle.ifBlank { item.title },
        "Sezon ${item.season} • Bölüm ${item.episode}",
        if (item.seriesTitle.isNotBlank()) item.title else "",
    )
    MediaType.CHANNEL -> listOf(item.title, categories[item.categoryId] ?: "Canlı")
    MediaType.SERIES -> listOf(item.title)
}.filter { it.isNotBlank() }

fun formatTime(millis: Long): String {
    val total = (millis.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun languageName(code: String?, fallback: String, locale: Locale = turkish): String {
    if (code.isNullOrBlank() || code == "und" || code == "zxx") return fallback
    val name = Locale.forLanguageTag(code).getDisplayLanguage(locale)
    if (name.isBlank() || name.equals(code, ignoreCase = true)) return fallback
    return name.replaceFirstChar { it.titlecase(locale) }
}

/** Bölümün sonuna bu kadar kala "Sonraki Bölüme Geç" uyarısı çıkar. */
const val NEXT_EPISODE_WINDOW_MS = 90_000L

/**
 * Yalnızca dizi bölümlerinde, sonraki bölüm varsa ve bölümün son 1,5 dakikasındayken true.
 * Çok kısa videolarda (3 dakikadan kısa) hemen görünmesin diye gösterilmez.
 */
fun showNextEpisodePrompt(isEpisode: Boolean, hasNext: Boolean, position: Long, duration: Long): Boolean {
    if (!isEpisode || !hasNext || duration < 180_000L) return false
    val remaining = duration - position
    return remaining in 1..NEXT_EPISODE_WINDOW_MS
}

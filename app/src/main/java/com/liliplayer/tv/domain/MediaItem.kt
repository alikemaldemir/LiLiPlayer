package com.liliplayer.tv.domain

enum class MediaType { CHANNEL, MOVIE, SERIES, EPISODE }

data class MediaItem(
    val id: String,
    val title: String,
    val type: MediaType,
    val categoryId: String = "",
    val poster: String = "",
    val url: String = "",
    val year: String = "",
    val genre: String = "",
    val description: String = "",
    /** Canlı kanalda EPG kimliği (M3U) veya yayın numarası (Xtream). */
    val epgId: String = "",
    /** Xtream tarafındaki sayısal kimlik ya da M3U dizi anahtarı. */
    val remoteId: String = "",
    val added: Long = 0,
    val rating: Double = 0.0,
    val season: Int = 0,
    val episode: Int = 0,
    /** Bölümlerde bağlı olduğu dizinin adı ve afişi. */
    val seriesTitle: String = "",
    val seriesPoster: String = "",
    /** Varsa alt başlık yerine gösterilir (ör. "Sezon 1 • Bölüm 2"). */
    val note: String = "",
) {
    val subtitle: String
        get() = if (note.isNotBlank()) note else when (type) {
            MediaType.CHANNEL -> "Canlı"
            MediaType.EPISODE -> "S$season B$episode"
            else -> listOf(year, genre).filter { it.isNotBlank() }.joinToString("  •  ")
        }
}

/** "Son eklenenler": tarih varsa ona göre, yoksa (M3U) listenin sonundakiler en yeni sayılır. */
fun List<MediaItem>.latestAdded(count: Int): List<MediaItem> =
    if (any { it.added > 0 }) sortedByDescending { it.added }.take(count) else takeLast(count).reversed()

data class Category(val id: String, val name: String)

data class Shelf(
    val categories: List<Category> = emptyList(),
    val items: List<MediaItem> = emptyList(),
)

data class Catalog(
    val live: Shelf = Shelf(),
    val movies: Shelf = Shelf(),
    val series: Shelf = Shelf(),
    /** Yalnızca M3U: dizi anahtarı -> bölümler. */
    val episodes: Map<String, List<MediaItem>> = emptyMap(),
    val epgUrl: String = "",
)

data class Program(val title: String, val description: String, val start: Long, val end: Long)

enum class ProfileType { XTREAM, M3U }

data class Profile(
    val id: Long = 0,
    val name: String,
    val type: ProfileType,
    /** Xtream sunucu adresi veya M3U bağlantısı. */
    val url: String,
    val username: String = "",
    val password: String = "",
    /** Boş değilse profil panelden (LiLiPlayer Cloud) gelir ve buluttan yönetilir. */
    val cloudId: String = "",
    val cloudRevision: Long = 0,
)

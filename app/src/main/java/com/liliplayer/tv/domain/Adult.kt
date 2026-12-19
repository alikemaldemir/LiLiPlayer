package com.liliplayer.tv.domain

/**
 * Yetişkin içerik tespiti: kategori adı (ve tür alanı) belirgin yetişkin sözcükleri içeriyorsa
 * o kategorideki içerikler "Son Eklenen" gibi vitrin raflarında gösterilmez.
 * Başlığa bakılmaz ("Sex Education" gibi normal diziler yanlışlıkla elenmesin).
 * Kategoriler listede durur; kullanıcı isterse oradan açabilir.
 */
private val ADULT = Regex(
    """(?<![\p{L}\p{N}])(xxx|porn\p{L}*|adults?|erotic\p{L}*|erotik\p{L}*|yeti[sş]kin\p{L}*|nsfw|hentai|sexy|playboy|brazzers|\+18|18\+|18 ?plus)(?![\p{L}\p{N}])""",
    RegexOption.IGNORE_CASE,
)

fun isAdultText(text: String): Boolean {
    if (text.isBlank()) return false
    // Türkçe büyük İ / noktalı i farkı için önce küçük harfe çevir.
    val t = text.lowercase(java.util.Locale.ROOT).replace("i̇", "i")
    return ADULT.containsMatchIn(t)
}

/** Yetişkin sayılan kategorilerin kimlikleri. */
fun Shelf.adultCategoryIds(): Set<String> =
    categories.filter { isAdultText(it.name) }.mapTo(HashSet()) { it.id }

/** Vitrin raflarında gösterilecek öğeler: yetişkin kategorisi veya türü olanlar çıkarılır. */
fun Shelf.withoutAdult(): List<MediaItem> {
    val adult = adultCategoryIds()
    return items.filterNot { it.categoryId in adult || isAdultText(it.genre) }
}

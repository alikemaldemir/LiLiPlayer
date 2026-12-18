package com.liliplayer.tv.domain

/** Gizlenen kategori ve öğelerin anahtarları. */
object Hidden {
    fun category(shelf: String, id: String) = "cat:$shelf:$id"
    fun item(id: String) = "item:$id"
}

private fun Shelf.visible(shelf: String, hidden: Set<String>) = Shelf(
    categories.filterNot { Hidden.category(shelf, it.id) in hidden },
    items.filterNot {
        Hidden.category(shelf, it.categoryId) in hidden || Hidden.item(it.id) in hidden
    },
)

fun Catalog.visible(hidden: Set<String>): Catalog =
    if (hidden.isEmpty()) this else copy(
        live = live.visible("live", hidden),
        movies = movies.visible("movies", hidden),
        series = series.visible("series", hidden),
    )

/** Favori ve geçmişte de gösterilmemesi gereken kimlikler (bölümler dizisi üzerinden denetlenir). */
fun Catalog.hiddenIds(hidden: Set<String>): Set<String> {
    if (hidden.isEmpty()) return emptySet()
    val shown = visible(hidden)
    fun diff(all: Shelf, visible: Shelf): Set<String> {
        val ids = visible.items.mapTo(HashSet()) { it.id }
        return all.items.mapNotNullTo(HashSet()) { item -> item.id.takeIf { it !in ids } }
    }
    return diff(live, shown.live) + diff(movies, shown.movies) + diff(series, shown.series)
}

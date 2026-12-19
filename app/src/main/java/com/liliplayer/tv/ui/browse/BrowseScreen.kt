package com.liliplayer.tv.ui.browse

import com.liliplayer.tv.ui.theme.LiLiColors
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.domain.Shelf
import com.liliplayer.tv.domain.latestAdded
import com.liliplayer.tv.domain.withoutAdult
import com.liliplayer.tv.ui.components.CategoryPanel
import com.liliplayer.tv.ui.components.Message
import com.liliplayer.tv.ui.components.PosterCard
import com.liliplayer.tv.ui.components.RequestFocus
import com.liliplayer.tv.ui.components.TextButton
import com.liliplayer.tv.ui.components.showInput
import com.liliplayer.tv.ui.main.MainViewModel
import com.liliplayer.tv.ui.theme.LiLiDimens

/** Film ve dizi ekranı: solda kategoriler (seçince kapanır), sağda afiş ızgarası. */
@Composable
fun BrowseScreen(model: MainViewModel, key: String, shelf: Shelf) {
    if (shelf.items.isEmpty()) {
        Message("Bu profilde içerik yok.")
        return
    }
    val selected = model.selectedCategory[key] ?: ""
    val history = model.history
    val favorites = model.favorites
    val items = remember(shelf, selected, history, favorites) {
        when (selected) {
            "" -> shelf.items
            NEW -> shelf.withoutAdult().latestAdded(60)
            RECENT -> {
                val byId = shelf.items.associateBy { it.id }
                history.mapNotNull { byId[if (it.type == MediaType.EPISODE) it.remoteId else it.id] }.distinct()
            }
            FAV -> {
                val ids = favorites.map { it.id }.toSet()
                shelf.items.filter { it.id in ids }
            }
            else -> shelf.items.filter { it.categoryId == selected }
        }
    }
    var panelOpen by rememberSaveable(key, model.railEntry) { mutableStateOf(true) }
    var focusGrid by remember { mutableStateOf(false) }
    val selectedFocus = remember { FocusRequester() }
    val selectedIndex = when (selected) {
        "" -> 0
        NEW -> 1
        RECENT -> 2
        FAV -> 3
        else -> 4 + shelf.categories.indexOfFirst { it.id == selected }.coerceAtLeast(0)
    }
    fun pick(id: String) {
        model.selectedCategory[key] = id
        focusGrid = true
        panelOpen = false
    }
    @Composable
    fun Entry(id: String, label: String) {
        TextButton(label, { pick(id) },
            Modifier.fillMaxWidth().let { if (selected == id) it.focusRequester(selectedFocus) else it },
            selected = selected == id, maxLines = 3)
    }
    Row(Modifier.fillMaxSize()) {
        CategoryPanel(panelOpen, { panelOpen = it }, 210.dp, selectedIndex, selectedFocus) {
            item(key = "all") { Entry("", "Tümü") }
            item(key = "new") { Entry(NEW, "Son Eklenenler") }
            item(key = "recent") { Entry(RECENT, "Son İzlenenler") }
            item(key = "fav") { Entry(FAV, "Favoriler") }
            items(shelf.categories, key = { "c" + it.id }) { category -> Entry(category.id, category.name) }
        }
        // Her kategori kendi ızgara ve odak durumuyla başlar.
        key(selected) {
            if (items.isEmpty()) {
                // Boş kategoride odak kaybolmasın: panel açık kalsın.
                LaunchedEffect(Unit) { panelOpen = true }
                Message(if (selected == FAV) "Bu bölümde favori yok. Bir içeriğe uzun basarak veya detay sayfasından favori ekleyin."
                else "Bu bölümde henüz içerik yok.")
            } else {
                MediaGrid(model, items, focusFirst = focusGrid, onFocusedFirst = { focusGrid = false })
            }
        }
    }
}

private const val NEW = "__new"
private const val RECENT = "__recent"
private const val FAV = "__fav"

@Composable
fun MediaGrid(
    model: MainViewModel,
    items: List<MediaItem>,
    modifier: Modifier = Modifier,
    /** Kategori seçildikten sonra ilk afişe odaklan. */
    focusFirst: Boolean = false,
    onFocusedFirst: () -> Unit = {},
) {
    val context = LocalContext.current
    val returnFocus = remember { FocusRequester() }
    val returnId = remember { model.lastOpened?.takeIf { id -> items.any { it.id == id } } }
    if (returnId != null) RequestFocus(returnFocus)
    val firstFocus = remember { FocusRequester() }
    // Aynı kategori yeniden seçilince ızgara yeniden kurulmaz; bu yüzden istek bayrağın değişimine bağlıdır.
    LaunchedEffect(focusFirst) {
        if (focusFirst && returnId == null) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
            onFocusedFirst()
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(132.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = LiLiDimens.SafeHorizontal,
            top = LiLiDimens.SafeVertical, bottom = LiLiDimens.SafeVertical,
        ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
            val base = (if (item.type == MediaType.CHANNEL) Modifier else Modifier.fillMaxWidth())
                .let { if (index == 0 && focusFirst && returnId == null) it.focusRequester(firstFocus) else it }
            PosterCard(
                item,
                onClick = { model.open(context, item, items) },
                onPlay = {
                    model.lastOpened = item.id
                    model.play(context, item, items.filter { it.type == item.type })
                },
                modifier = if (item.id == returnId) base.focusRequester(returnFocus) else base,
            )
        }
    }
}

@Composable
fun CollectionScreen(
    model: MainViewModel,
    title: String,
    items: List<MediaItem>,
    onClear: (() -> Unit)? = null,
) {
    if (items.isEmpty()) {
        Message("$title listesi henüz boş.")
        return
    }
    Column(Modifier.fillMaxSize()) {
        Text(title, Modifier.padding(start = 16.dp, top = LiLiDimens.SafeVertical),
            style = MaterialTheme.typography.headlineSmall)
        if (onClear != null) {
            TextButton("Son İzlenenleri Temizle", onClear, Modifier.padding(start = 16.dp, top = 10.dp))
        }
        MediaGrid(model, items)
    }
}

@Composable
fun SearchScreen(model: MainViewModel) {
    val query = model.selectedCategory["search"].orEmpty()
    val catalog = model.catalog
    val results = remember(catalog, query) {
        if (query.length < 2) emptyList()
        else sequenceOf(catalog.live.items, catalog.movies.items, catalog.series.items)
            .flatMap { it.asSequence() }
            .filter { it.title.contains(query, ignoreCase = true) }
            .take(120)
            .toList()
    }
    // Arama kutusu doğrudan sayfada: yazdıkça sonuçlar altta anında güncellenir (pencere/Tamam yok).
    var text by remember { mutableStateOf(query) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var fieldFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = LiLiDimens.SafeVertical)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(LiLiColors.Surface)
                .border(2.dp, if (fieldFocused) LiLiColors.Turquoise else Color.Transparent, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (text.isEmpty()) Text("Kanal, film veya dizi ara", color = LiLiColors.Muted)
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it
                    model.selectedCategory["search"] = it.trim()
                },
                singleLine = true,
                textStyle = TextStyle(color = LiLiColors.Text, fontSize = 20.sp),
                cursorBrush = SolidColor(LiLiColors.Turquoise),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    focusManager.moveFocus(FocusDirection.Down)
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { fieldFocused = it.isFocused },
            )
        }
        if (results.isEmpty()) {
            Message(if (query.length < 2) "En az 2 harf yazın." else "Sonuç bulunamadı.")
        } else {
            MediaGrid(model, results)
        }
    }
}

package com.liliplayer.tv.ui.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import coil.compose.AsyncImage
import com.liliplayer.tv.domain.Hidden
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.Program
import com.liliplayer.tv.ui.components.CategoryPanel
import com.liliplayer.tv.ui.components.FocusableSurface
import com.liliplayer.tv.ui.components.Message
import com.liliplayer.tv.ui.components.RequestFocus
import com.liliplayer.tv.ui.components.TextButton
import com.liliplayer.tv.ui.components.onPlayKey
import com.liliplayer.tv.ui.components.showChoices
import com.liliplayer.tv.ui.components.showInput
import com.liliplayer.tv.ui.main.MainViewModel
import com.liliplayer.tv.ui.theme.LiLiColors
import com.liliplayer.tv.ui.theme.LiLiDimens
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LiveScreen(model: MainViewModel) {
    val shelf = model.catalog.live
    if (shelf.items.isEmpty()) {
        Message("Bu profilde canlı kanal yok.")
        return
    }
    val context = LocalContext.current
    val selected = model.selectedCategory["live"] ?: ""
    val query = model.selectedCategory["liveQuery"].orEmpty()
    val favorites = model.favorites
    val channels = remember(shelf, selected, query, favorites) {
        val favIds = if (selected == FAV) favorites.map { it.id }.toSet() else emptySet()
        shelf.items.filter {
            (selected.isEmpty() || (if (selected == FAV) it.id in favIds else it.categoryId == selected)) &&
                (query.isEmpty() || it.title.contains(query, ignoreCase = true))
        }
    }
    // Geniş ekranda (TV, tablet, yatay telefon) OK: önce önizleme, ikinci OK: tam ekran.
    // Dar ekranda (dikey telefon) OK doğrudan tam ekran açar.
    val wide = LocalConfiguration.current.screenWidthDp >= 720
    val preview = remember { LivePreview(context) }
    DisposableEffect(Unit) { onDispose { preview.release() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) preview.release() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Geri tuşu önce önizlemeyi kapatır.
    BackHandler(enabled = preview.item != null) { preview.release() }
    var panelOpen by rememberSaveable(model.railEntry) { mutableStateOf(true) }
    var focusList by remember { mutableStateOf(false) }
    val selectedFocus = remember { FocusRequester() }
    val firstChannelFocus = remember { FocusRequester() }
    val selectedIndex = when (selected) {
        "" -> 1
        FAV -> 2
        else -> 3 + shelf.categories.indexOfFirst { it.id == selected }.coerceAtLeast(0)
    }
    fun pick(id: String) {
        model.selectedCategory["live"] = id
        focusList = true
        panelOpen = false
    }
    if (focusList && channels.isNotEmpty()) {
        LaunchedEffect(selected) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { firstChannelFocus.requestFocus() }
            focusList = false
        }
    }
    if (channels.isEmpty() && !panelOpen) LaunchedEffect(Unit) { panelOpen = true }
    var focused by remember { mutableStateOf<MediaItem?>(null) }
    val schedules = remember { mutableStateMapOf<String, List<Program>>() }
    val returnFocus = remember { FocusRequester() }
    val returnId = remember { model.lastOpened?.takeIf { id -> channels.any { it.id == id } } }
    if (returnId != null) RequestFocus(returnFocus)

    val guide = model.guide
    LaunchedEffect(focused?.id, guide) {
        val channel = focused ?: return@LaunchedEffect
        // Hızlı gezinirken her kanal için istek atma.
        delay(400)
        schedules[channel.id] = model.programs(channel)
    }

    Row(Modifier.fillMaxSize()) {
        CategoryPanel(panelOpen, { panelOpen = it }, 190.dp, selectedIndex, selectedFocus) {
            item(key = "search") {
                TextButton(
                    if (query.isEmpty()) "Kanal ara" else "✕ $query",
                    {
                        if (query.isEmpty()) {
                            showInput(context, "Kanal ara", model.selectedCategory["liveQuery"].orEmpty(),
                                onChange = { model.selectedCategory["liveQuery"] = it }) { model.selectedCategory["liveQuery"] = it }
                        } else model.selectedCategory["liveQuery"] = ""
                    },
                    Modifier.fillMaxWidth(),
                )
            }
            item(key = "all") {
                TextButton("Tümü", { pick("") },
                    Modifier.fillMaxWidth().let { if (selected.isEmpty()) it.focusRequester(selectedFocus) else it },
                    selected = selected.isEmpty(), maxLines = 3)
            }
            item(key = "fav") {
                TextButton("Favoriler", { pick(FAV) },
                    Modifier.fillMaxWidth().let { if (selected == FAV) it.focusRequester(selectedFocus) else it },
                    selected = selected == FAV, maxLines = 3)
            }
            items(shelf.categories, key = { "c" + it.id }) { category ->
                TextButton(category.name, { pick(category.id) },
                    Modifier.fillMaxWidth().let { if (selected == category.id) it.focusRequester(selectedFocus) else it },
                    selected = selected == category.id, maxLines = 3)
            }
        }
        LazyColumn(
            Modifier.width(330.dp).fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = LiLiDimens.SafeVertical),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(channels, key = { _, it -> it.id }) { index, channel ->
                val play = {
                    // Önizlemedeki yayın kesilmeden tam ekrana devredilir; başka kanalsa önizleme kapanır.
                    if (!preview.handOff(channel.id)) preview.release()
                    model.lastOpened = channel.id
                    model.play(context, channel, channels)
                }
                val activate = {
                    when {
                        !wide -> play()
                        preview.item?.id == channel.id -> play()
                        else -> preview.show(channel)
                    }
                }
                var modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .onFocusChanged { if (it.isFocused) focused = channel }
                    .onPlayKey(play)
                if (channel.id == returnId) modifier = modifier.focusRequester(returnFocus)
                else if (index == 0 && focusList) modifier = modifier.focusRequester(firstChannelFocus)
                FocusableSurface(
                    onClick = activate,
                    onLongClick = {
                        showChoices(context, channel.title, listOf(
                            (if (model.isFavorite(channel)) "Favorilerden çıkar" else "Favorilere ekle") to
                                { model.toggleFavorite(channel) },
                            "Kanalı gizle" to { model.setHidden(Hidden.item(channel.id), true) },
                        ))
                    },
                    modifier = modifier,
                    focusedScale = 1.03f,
                ) {
                    Row(
                        Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(channel.poster.ifEmpty { null }, null, Modifier.size(40.dp))
                        Column {
                            Text(
                                (if (model.isFavorite(channel)) "★ " else "") + channel.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            val schedule = schedules[channel.id] ?: model.guide[channel.epgId].orEmpty()
                            val now = current(schedule)
                            if (now != null) {
                                Text(now.title, style = MaterialTheme.typography.bodySmall,
                                    color = LiLiColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight()
                .padding(start = 12.dp, end = LiLiDimens.SafeHorizontal, top = LiLiDimens.SafeVertical),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (wide) {
                LivePreviewBox(preview, Modifier.fillMaxWidth().widthIn(max = 420.dp))
                preview.item?.let {
                    Text("▶ " + it.title, style = MaterialTheme.typography.bodySmall, color = LiLiColors.Turquoise,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val channel = focused
            if (channel != null) {
                Text(channel.title,
                    style = if (wide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                    maxLines = if (wide) 1 else 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (wide) "OK: önizleme  •  tekrar OK: tam ekran  •  OK basılı tut: favori / gizle"
                    else "OK: izle  •  OK basılı tut: favori / gizle",
                    style = MaterialTheme.typography.bodySmall, color = LiLiColors.Turquoise)
                val upcoming = schedules[channel.id].orEmpty()
                    .filter { it.end > System.currentTimeMillis() }.take(if (wide) 3 else 5)
                if (upcoming.isEmpty()) {
                    Text("Yayın akışı bilgisi yok.", color = LiLiColors.Muted)
                }
                val clock = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
                upcoming.forEach {
                    Column {
                        Text("${clock.format(Date(it.start))}  ${it.title}",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(it.description, style = MaterialTheme.typography.bodySmall,
                            color = LiLiColors.Muted, maxLines = if (wide) 1 else 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun current(programs: List<Program>): Program? {
    val now = System.currentTimeMillis()
    return programs.firstOrNull { now in it.start until it.end }
}

private const val FAV = "__fav"

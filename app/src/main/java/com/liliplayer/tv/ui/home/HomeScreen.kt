package com.liliplayer.tv.ui.home

import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.domain.latestAdded
import com.liliplayer.tv.domain.withoutAdult
import com.liliplayer.tv.ui.components.RequestFocus
import com.liliplayer.tv.ui.main.MainViewModel
import com.liliplayer.tv.ui.components.FocusableSurface
import com.liliplayer.tv.ui.components.PosterCard
import com.liliplayer.tv.ui.components.onPlayKey
import com.liliplayer.tv.ui.theme.LiLiColors
import com.liliplayer.tv.ui.theme.LiLiDimens
import kotlinx.coroutines.launch

private data class ContentRow(val id: String, val title: String, val items: List<MediaItem>)

@Composable
fun HomeScreen(model: MainViewModel) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val heroFocus = remember { FocusRequester() }
    val returnFocus = remember { FocusRequester() }
    val catalog = model.catalog
    val history = model.history
    val rows = listOf(
        ContentRow("continue", "İzlemeye Devam Et",
            history.filter { it.type != MediaType.CHANNEL && model.resumePosition(it) > 0 }),
        ContentRow("new", "Son Eklenen Filmler", remember(catalog) { catalog.movies.withoutAdult().latestAdded(30) }),
        ContentRow("newSeries", "Son Eklenen Diziler", remember(catalog) { catalog.series.withoutAdult().latestAdded(30) }),
        ContentRow("series", "Popüler Diziler",
            remember(catalog) { catalog.series.withoutAdult().sortedByDescending { it.rating }.take(30) }),
        ContentRow("channels", "Son İzlenen Kanallar", history.filter { it.type == MediaType.CHANNEL }.take(30)),
        ContentRow("favorites", "Favorilerim", model.favorites),
    ).filter { it.items.isNotEmpty() }
    val featured = rows.firstOrNull { it.id == "new" }?.items?.first()
        ?: catalog.series.items.firstOrNull() ?: catalog.live.items.firstOrNull() ?: return
    // Dönüşte son açılan karta, yoksa banner'a odaklan.
    val returnKey = remember {
        model.lastOpened?.let { id ->
            rows.firstOrNull { row -> row.items.any { it.id == id } }?.let { "${it.id}/$id" }
        }
    }
    RequestFocus(if (returnKey != null) returnFocus else heroFocus)
    // Açılışta liste, odak ve içerik yüklenmesi yüzünden yukarı kayık kalabiliyordu: banner tam görünsün.
    if (returnKey == null) {
        LaunchedEffect(featured.id, rows.size) {
            repeat(3) { withFrameNanos { } }
            listState.scrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LiLiDimens.SafeVertical + 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hero") {
            HeroBanner(
                item = featured,
                isFavorite = model.isFavorite(featured),
                playFocus = heroFocus,
                onPlay = {
                    model.lastOpened = null
                    model.play(context, featured)
                },
                onToggleFavorite = { model.toggleFavorite(featured) },
                onFocused = { scope.launch { listState.animateScrollToItem(0) } },
            )
        }
        items(rows, key = { it.id }) { row ->
            MediaRow(
                row = row,
                returnKey = returnKey,
                returnFocus = returnFocus,
                onSelect = { model.open(context, it, row.items) },
                onPlay = {
                    model.lastOpened = it.id
                    model.play(context, it, row.items)
                },
            )
        }
    }
}

@Composable
private fun HeroBanner(
    item: MediaItem,
    isFavorite: Boolean,
    playFocus: FocusRequester,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onFocused: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(340.dp)
            .background(
                Brush.linearGradient(
                    listOf(LiLiColors.Background, LiLiColors.Blue.copy(alpha = 0.35f),
                        LiLiColors.Purple.copy(alpha = 0.55f)),
                ),
            )
            .background(Brush.verticalGradient(0.6f to LiLiColors.Background.copy(alpha = 0f),
                1f to LiLiColors.Background)),
    ) {
        if (item.poster.isNotBlank()) {
            AsyncImage(
                model = item.poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 16.dp, end = LiLiDimens.SafeHorizontal)
                    .width(170.dp)
                    .height(255.dp)
                    .shadow(18.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(LiLiColors.Surface)
                    .border(2.dp, LiLiColors.Turquoise, RoundedCornerShape(14.dp)),
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 24.dp, bottom = 16.dp)
                .width(520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("ÖNE ÇIKAN", style = MaterialTheme.typography.labelLarge, color = LiLiColors.Turquoise)
            Text(item.title, style = MaterialTheme.typography.displaySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = LiLiColors.Muted)
            Text(item.description, style = MaterialTheme.typography.bodyLarge,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(
                Modifier
                    .padding(top = 8.dp)
                    .onFocusChanged { if (it.hasFocus) onFocused() }
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HeroButton("▶  Oynat", onPlay, Modifier.focusRequester(playFocus).onPlayKey(onPlay))
                HeroButton(if (isFavorite) "✓  Favorilerde" else "+  Favorilere Ekle", onToggleFavorite)
            }
        }
    }
}

@Composable
private fun HeroButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusableSurface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(24.dp)) {
        Text(label, Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MediaRow(
    row: ContentRow,
    returnKey: String?,
    returnFocus: FocusRequester,
    onSelect: (MediaItem) -> Unit,
    onPlay: (MediaItem) -> Unit,
) {
    Column {
        Text(row.title, Modifier.padding(start = 24.dp), style = MaterialTheme.typography.titleMedium)
        LazyRow(
            // Satıra geri dönüldüğünde son seçili karta odaklanır.
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(
                start = 24.dp, end = LiLiDimens.SafeHorizontal, top = 14.dp, bottom = 14.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(row.items, key = { it.id }) { item ->
                PosterCard(
                    item,
                    onClick = { onSelect(item) },
                    onPlay = { onPlay(item) },
                    modifier = if (returnKey == "${row.id}/${item.id}") {
                        Modifier.focusRequester(returnFocus)
                    } else Modifier,
                )
            }
        }
    }
}

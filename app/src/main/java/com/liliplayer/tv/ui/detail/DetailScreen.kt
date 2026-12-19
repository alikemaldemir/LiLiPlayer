package com.liliplayer.tv.ui.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import coil.compose.AsyncImage
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.ui.components.FocusableSurface
import com.liliplayer.tv.ui.components.RequestFocus
import com.liliplayer.tv.ui.components.TextButton
import com.liliplayer.tv.ui.main.MainViewModel
import com.liliplayer.tv.ui.theme.LiLiColors
import com.liliplayer.tv.ui.theme.LiLiDimens
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DetailScreen(model: MainViewModel, item: MediaItem) {
    val context = LocalContext.current
    val isSeries = item.type == MediaType.SERIES
    var shown by remember(item.id) { mutableStateOf(item) }
    var episodes by remember(item.id) { mutableStateOf<List<MediaItem>?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var season by rememberSaveable(item.id) { mutableIntStateOf(-1) }
    val focus = remember { FocusRequester() }

    BackHandler { model.detail = null }
    RequestFocus(focus, item.id)
    LaunchedEffect(item.id, attempt) {
        if (!isSeries) {
            shown = model.movieDetail(item)
            return@LaunchedEffect
        }
        failed = false
        try {
            episodes = model.episodes(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }

    val all = episodes.orEmpty()
    val seasons = all.map { it.season }.distinct()
    // Dizinin tek geçmiş kaydı: son izlenen bölüm (bittiyse sıradaki bölüm).
    val progress = if (isSeries) model.seriesProgress(item.id) else null
    val last = progress?.let { p -> all.firstOrNull { it.id == p.episodeId } }
    val next = when {
        last == null -> all.firstOrNull()
        progress?.completed == true -> all.getOrNull(all.indexOf(last) + 1) ?: last
        else -> last
    }
    val activeSeason = if (season in seasons) season else next?.season ?: seasons.firstOrNull() ?: -1

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 24.dp, end = LiLiDimens.SafeHorizontal,
            top = LiLiDimens.SafeVertical, bottom = 80.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                AsyncImage(
                    shown.poster.ifEmpty { null }, null,
                    Modifier.width(180.dp).height(270.dp), contentScale = ContentScale.Crop,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(shown.title, style = MaterialTheme.typography.displayMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(shown.subtitle, color = LiLiColors.Muted)
                    Text(shown.description.ifEmpty { "Açıklama bulunmuyor." },
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val resume = model.resumePosition(item)
                        val label = when {
                            !isSeries && resume > 0 -> "▶  Devam Et"
                            !isSeries -> "▶  Oynat"
                            failed -> "Tekrar Dene"
                            next == null -> if (episodes == null) "Yükleniyor…" else "Bölüm yok"
                            else -> (if (last != null) "▶  Devam Et" else "▶  Oynat") + " S${next.season} B${next.episode}"
                        }
                        TextButton(label, {
                            when {
                                !isSeries -> model.play(context, shown)
                                failed -> attempt++
                                next != null -> model.play(context, next, all)
                            }
                        }, Modifier.focusRequester(focus))
                        if (!isSeries && resume > 0) {
                            TextButton("Baştan İzle", { model.play(context, shown, fromStart = true) })
                        }
                        TextButton(
                            if (model.isFavorite(item)) "✓  Favorilerde" else "+  Favorilere Ekle",
                            { model.toggleFavorite(shown) },
                        )
                    }
                }
            }
        }
        if (seasons.isNotEmpty()) {
            item(key = "seasons") {
                LazyRow(
                    Modifier.focusRestorer(),
                    contentPadding = PaddingValues(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(seasons, key = { it }) { number ->
                        TextButton("Sezon $number", { season = number }, selected = number == activeSeason)
                    }
                }
            }
        }
        items(all.filter { it.season == activeSeason }, key = { it.id }) { episode ->
            FocusableSurface(
                onClick = { model.play(context, episode, all) },
                modifier = Modifier.fillMaxWidth(),
                focusedScale = 1.02f,
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("${episode.episode}. ${episode.title}", style = MaterialTheme.typography.labelLarge)
                    if (episode.description.isNotEmpty()) {
                        Text(episode.description, style = MaterialTheme.typography.bodySmall,
                            color = LiLiColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

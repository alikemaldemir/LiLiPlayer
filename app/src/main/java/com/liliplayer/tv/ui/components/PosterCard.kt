package com.liliplayer.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import coil.compose.AsyncImage
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.ui.theme.LiLiColors

private val posterTints = listOf(LiLiColors.Turquoise, LiLiColors.Purple, LiLiColors.Blue)

@Composable
fun PosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit = onClick,
) {
    val isChannel = item.type == MediaType.CHANNEL
    val tint = posterTints[(item.id.hashCode() and Int.MAX_VALUE) % posterTints.size]
    FocusableSurface(
        onClick = onClick,
        modifier = modifier
            .width(if (isChannel) 176.dp else 132.dp)
            .height(if (isChannel) 99.dp else 198.dp)
            .onPlayKey(onPlay),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.65f), LiLiColors.Surface))),
        ) {
            if (item.poster.isNotBlank()) {
                AsyncImage(
                    model = item.poster,
                    contentDescription = null,
                    contentScale = if (isChannel) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = LiLiColors.Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

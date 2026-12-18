package com.liliplayer.tv.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import com.liliplayer.tv.ui.theme.LiLiColors

/** Uygulamadaki tüm seçilebilir öğelerin ortak odak görünümü: büyüme, parlak çerçeve, ışıma. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    containerColor: Color = LiLiColors.Surface,
    focusedScale: Float = 1.08f,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    // TV Material yalnızca kumanda tuşlarını dinler; telefon ve tablet için dokunma eklenir.
    val tap by rememberUpdatedState(onClick)
    val longPress by rememberUpdatedState(onLongClick)
    val hasLongPress = onLongClick != null
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.pointerInput(hasLongPress) {
            detectTapGestures(
                onTap = { tap() },
                onLongPress = if (hasLongPress) {
                    { longPress?.invoke() }
                } else null,
            )
        },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerColor,
            contentColor = LiLiColors.Text,
            focusedContainerColor = containerColor,
            focusedContentColor = LiLiColors.Text,
            pressedContainerColor = containerColor,
            pressedContentColor = LiLiColors.Text,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, LiLiColors.Turquoise), shape = shape),
        ),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = LiLiColors.Turquoise, elevation = 14.dp),
        ),
        content = content,
    )
}

/** Kumandadaki Oynat/Duraklat tuşunu yakalar. */
fun Modifier.onPlayKey(action: () -> Unit): Modifier = onKeyEvent { event ->
    val code = event.nativeKeyEvent.keyCode
    val isPlay = code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || code == KeyEvent.KEYCODE_MEDIA_PLAY
    if (isPlay && event.nativeKeyEvent.action == KeyEvent.ACTION_UP) action()
    isPlay
}

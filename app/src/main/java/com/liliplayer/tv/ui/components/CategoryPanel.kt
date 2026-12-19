package com.liliplayer.tv.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.ui.theme.LiLiDimens
import kotlinx.coroutines.delay

/**
 * Soldaki kategori paneli. Bir kategori seçilince kapanır ve yerinde dar bir şerit kalır;
 * kumandada sola gidince (şeride odaklanınca) veya şeride dokunup tıklayınca yeniden açılır.
 *
 * @param selectedIndex seçili kategorinin listedeki sırası (açılınca görünür olsun ve odağı alsın)
 * @param reopenFocus panel yeniden açılınca odak verilecek öğenin istekçisi (seçili kategori düğmesi)
 */
@Composable
fun CategoryPanel(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    width: Dp,
    selectedIndex: Int,
    reopenFocus: FocusRequester,
    content: LazyListScope.() -> Unit,
) {
    var wasOpen by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        // Yalnızca kapalıyken açılınca odağı seçili kategoriye taşı (ilk çizimde odağa dokunma).
        if (open && !wasOpen) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { reopenFocus.requestFocus() }
        }
        wasOpen = open
    }
    // Panel kapanır kapanmaz odak geçici olarak şeride düşebilir; bu yanlışlıkla yeniden açmasın diye
    // şeride odaklanma, kapandıktan kısa süre sonra "silahlanır".
    var armed by remember(open) { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (!open) {
            delay(700)
            armed = true
        }
    }
    if (open) {
        // Açılışta seçili kategori ekranda olsun diye liste oradan başlar.
        val listState = remember { LazyListState((selectedIndex - 1).coerceAtLeast(0)) }
        // Odak panelin içindeyken sonra dışarı (sağdaki içeriğe) geçerse panel yine küçülür.
        var hadFocus by remember { mutableStateOf(false) }
        // Menüden girişte odak birkaç kare içinde oynayabilir; ilk 0,7 sn'de kapatma.
        val openedAt = remember { System.currentTimeMillis() }
        val windowInfo = LocalWindowInfo.current
        LazyColumn(
            Modifier.width(width).fillMaxHeight().onFocusChanged {
                if (it.hasFocus) hadFocus = true
                else if (hadFocus && windowInfo.isWindowFocused && System.currentTimeMillis() - openedAt > 700) {
                    hadFocus = false
                    onOpenChange(false)
                }
            },
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = LiLiDimens.SafeVertical),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    } else {
        Box(Modifier.width(44.dp).fillMaxHeight().padding(horizontal = 4.dp, vertical = LiLiDimens.SafeVertical)) {
            FocusableSurface(
                onClick = { onOpenChange(true) },
                modifier = Modifier.fillMaxSize().onFocusChanged { if (it.hasFocus && armed) onOpenChange(true) },
                shape = RoundedCornerShape(12.dp),
                focusedScale = 1f,
            ) {
                Text("›", Modifier.align(Alignment.Center), style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

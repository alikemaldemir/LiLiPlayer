@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.liliplayer.tv.player

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.ui.components.FocusableSurface
import com.liliplayer.tv.ui.components.RequestFocus
import com.liliplayer.tv.ui.components.TextButton
import com.liliplayer.tv.ui.theme.LiLiColors
import kotlin.math.abs

enum class Panel { AUDIO_LANGUAGE, AUDIO_TRACKS, SUBTITLES, SETTINGS, INFO }

@Stable
class PlayerUiState {
    var player by mutableStateOf<ExoPlayer?>(null)
    var tracks by mutableStateOf(Tracks.EMPTY)
    var textDisabled by mutableStateOf(false)
    var playWhenReady by mutableStateOf(true)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var index by mutableIntStateOf(0)
    var controls by mutableStateOf(false)
    var panel by mutableStateOf<Panel?>(null)
    var seekLabel by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var speed by mutableFloatStateOf(1f)
    var volume by mutableFloatStateOf(1f)
    var resizeMode by mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT)

    /** Her kumanda tuşu ve dokunuşta artar; kontrol panelinin otomatik gizlenme süresini yeniler. */
    var interaction by mutableIntStateOf(0)
}

class PlayerActions(
    val togglePlay: () -> Unit,
    val seek: (Int) -> Unit,
    val seekToFraction: (Float) -> Unit,
    val step: (Int) -> Unit,
    val pick: (TrackOption) -> Unit,
    val setSpeed: (Float) -> Unit,
    val interact: () -> Unit,
    val toggleControls: () -> Unit,
    val openPanel: (Panel?) -> Unit,
    val skip: (Int) -> Unit,
    val setVolume: (Float) -> Unit,
    val cycleResize: () -> Unit,
)

private class PanelOption(val label: String, val selected: Boolean, val onClick: () -> Unit)

private val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
fun PlayerScreen(state: PlayerUiState, request: PlayRequest, isTv: Boolean, actions: PlayerActions) {
    val config = LocalConfiguration.current
    val compact = !isTv && (config.screenWidthDp < 600 || config.screenHeightDp < 480)
    val portrait = config.screenHeightDp > config.screenWidthDp
    val edge = if (isTv) 48.dp else if (compact) 16.dp else 32.dp
    val item = request.items.getOrNull(state.index) ?: return
    val live = item.type == MediaType.CHANNEL

    LaunchedEffect(state.player) {
        val player = state.player ?: return@LaunchedEffect
        while (true) {
            state.position = player.currentPosition
            state.duration = player.duration.coerceAtLeast(0L)
            kotlinx.coroutines.delay(500)
        }
    }
    // Oynatılırken kontroller 5 sn sonra kaybolur; duraklatılınca veya menü açıkken kalır.
    LaunchedEffect(state.controls, state.interaction, state.playWhenReady, state.panel) {
        if (state.controls && state.playWhenReady && state.panel == null) {
            kotlinx.coroutines.delay(5000)
            state.controls = false
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    isFocusable = false
                    keepScreenOn = true
                    // Altyazı: şeffaf zemin, yazının kenarında ince koyu çizgi (videoyu kapatmaz, okunur kalır).
                    subtitleView?.apply {
                        setApplyEmbeddedStyles(false)
                        setStyle(
                            androidx.media3.ui.CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                                androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                android.graphics.Color.BLACK,
                                null,
                            ),
                        )
                    }
                }
            },
            update = {
                it.player = state.player
                it.resizeMode = state.resizeMode
            },
            modifier = Modifier.fillMaxSize(),
        )
        // Telefon: dokununca kontroller açılır/kapanır, çift dokunuşla sol/sağ yarıdan sarılır.
        Box(
            Modifier.fillMaxSize().pointerInput(live) {
                detectTapGestures(
                    onTap = { actions.toggleControls() },
                    onDoubleTap = { offset ->
                        if (!live) actions.seek(if (offset.x < size.width / 2) -1 else 1)
                    },
                )
            },
        )

        AnimatedVisibility(
            visible = state.controls || !state.playWhenReady || state.seekLabel != null,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Column(
                Modifier
                    .fillMaxWidth(if (compact) 0.9f else 0.6f)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                    .safeDrawingPadding()
                    .padding(start = edge, end = 16.dp, top = if (isTv) 27.dp else 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val lines = infoLines(item, request.categories)
                lines.forEachIndexed { i, line ->
                    Text(
                        line,
                        style = if (i == 0) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                        color = if (i == 0) LiLiColors.Text else LiLiColors.Muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val label = state.seekLabel
        var shown by remember { mutableStateOf("") }
        LaunchedEffect(label) { if (label != null) shown = label }
        AnimatedVisibility(
            visible = label != null, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 28.dp, vertical = 14.dp),
            ) {
                Text(shown, style = MaterialTheme.typography.displayMedium, color = LiLiColors.Turquoise)
            }
        }

        state.error?.let {
            Box(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.8f)).padding(20.dp).widthIn(max = 520.dp),
            ) { Text(it, textAlign = TextAlign.Center) }
        }

        AnimatedVisibility(
            visible = state.controls && state.panel == null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Controls(state, request, live, compact, edge, actions)
        }

        val hasNextEpisode = item.type == MediaType.EPISODE && state.index < request.items.size - 1
        AnimatedVisibility(
            visible = showNextEpisodePrompt(item.type == MediaType.EPISODE, hasNextEpisode, state.position, state.duration) &&
                !state.controls && state.panel == null,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            NextEpisodePrompt(isTv, edge, { actions.step(1) })
        }

        state.panel?.let { panel ->
            val title: String
            val options: List<PanelOption>
            when (panel) {
                Panel.AUDIO_LANGUAGE -> {
                    title = "Ses Dili"
                    options = TrackOptions.audio(state.tracks, true).map { o -> PanelOption(o.label, o.selected) { actions.pick(o) } }
                }
                Panel.AUDIO_TRACKS -> {
                    title = "Ses Parçaları"
                    options = TrackOptions.audio(state.tracks, false).map { o -> PanelOption(o.label, o.selected) { actions.pick(o) } }
                }
                Panel.SUBTITLES -> {
                    title = "Altyazı Dili"
                    options = TrackOptions.subtitles(state.tracks, state.textDisabled).map { o -> PanelOption(o.label, o.selected) { actions.pick(o) } }
                }
                Panel.INFO -> {
                    title = "Bilgi"
                    options = (infoLines(item, request.categories) + listOfNotNull(item.description.takeIf { it.isNotBlank() }))
                        .map { line -> PanelOption(line, false) { } }
                }
                Panel.SETTINGS -> {
                    title = "Oynatma Ayarları"
                    options = if (live) emptyList() else speeds.map { s ->
                        PanelOption("Oynatma hızı  ${if (s == 1f) "Normal" else "${s}x"}", abs(state.speed - s) < 0.01f) { actions.setSpeed(s) }
                    }
                }
            }
            OptionPanel(title, options, portrait && compact) { actions.openPanel(null) }
        }
    }
}

@Composable
private fun Controls(state: PlayerUiState, request: PlayRequest, live: Boolean, compact: Boolean, edge: Dp, actions: PlayerActions) {
    val playFocus = remember { FocusRequester() }
    val barFocus = remember { FocusRequester() }
    // Çubukta basılı tutarak veya sürükleyerek seçilen konum (0..1); bırakılınca uygulanır.
    var scrub by remember { mutableStateOf<Float?>(null) }
    // Kontroller açıldığında veya panel kapanıp geri dönüldüğünde odak ilerleme çubuğuna (canlıda Duraklat düğmesine) gelir.
    RequestFocus(if (live) playFocus else barFocus)
    val item = request.items[state.index]
    val hasNext = (item.type == MediaType.EPISODE && state.index < request.items.size - 1) ||
        (item.type == MediaType.CHANNEL && request.items.size > 1)
    val shownPosition = scrub?.let { (it * state.duration).toLong() } ?: state.position

    @Composable
    fun Left() {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphButton(if (state.playWhenReady) Glyph.PAUSE else Glyph.PLAY,
                if (state.playWhenReady) "Duraklat" else "Oynat", { actions.togglePlay() }, Modifier.focusRequester(playFocus))
            if (!live) {
                GlyphButton(Glyph.REWIND, "10 saniye geri", { actions.skip(-10) })
                GlyphButton(Glyph.FORWARD, "10 saniye ileri", { actions.skip(10) })
            }
            if (hasNext) GlyphButton(Glyph.NEXT, if (live) "Sonraki Kanal" else "Sonraki Bölüm", { actions.step(1) })
            if (!compact) {
                GlyphButton(Glyph.VOLUME, "Ses", { actions.setVolume(if (state.volume > 0f) 0f else 1f) })
                VolumeSlider(state.volume, actions)
            }
            if (live) {
                Text("CANLI", color = LiLiColors.Turquoise, style = MaterialTheme.typography.labelLarge)
            } else {
                Text(formatTime(shownPosition) + " / " + formatTime(state.duration), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }

    @Composable
    fun Right() {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphButton(Glyph.SUBTITLES, "Altyazı Dili", { actions.openPanel(Panel.SUBTITLES) })
            GlyphButton(Glyph.AUDIO, "Ses Dili", { actions.openPanel(Panel.AUDIO_LANGUAGE) })
            if (!live) GlyphButton(Glyph.SPEED, "Oynatma Hızı", { actions.openPanel(Panel.SETTINGS) })
            GlyphButton(Glyph.INFO, "Bilgi", { actions.openPanel(Panel.INFO) })
            GlyphButton(Glyph.FIT, "Görüntü Boyutu", { actions.cycleResize() })
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
            .pointerInput(Unit) { detectTapGestures { actions.interact() } }
            .safeDrawingPadding()
            .padding(start = edge, end = edge, top = 24.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!live) ProgressBar(state, actions, barFocus, scrub) { scrub = it }
        if (compact) {
            Left()
            Right()
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Left()
                Right()
            }
        }
    }
}

/**
 * İlerleme çubuğu. Odaktayken kumandada sol/sağ basışları sarar (arka arkaya basış 30 sn, 45 sn… diye birikir),
 * OK duraklatır/oynatır. Dokunmayla istenen noktaya gidilir.
 */
@Composable
private fun ProgressBar(
    state: PlayerUiState, actions: PlayerActions, focus: FocusRequester,
    scrub: Float?, onScrub: (Float?) -> Unit,
) {
    val duration = state.duration
    val playing = if (duration > 0) (state.position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val fraction = scrub ?: playing
    var focused by remember { mutableStateOf(false) }
    var okDown by remember { mutableStateOf(false) }
    val thickness = if (focused) 10.dp else 6.dp
    Box(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                val down = native.action == android.view.KeyEvent.ACTION_DOWN
                when (native.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val dir = if (native.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                        if (down) {
                            // Basılı tutunca (tuş tekrarı) çubuk istenen yere akıcı kayar; hız giderek artar.
                            if (native.repeatCount > 0 && duration > 0) {
                                val step = (0.001f + 0.0002f * native.repeatCount).coerceAtMost(0.01f)
                                    .coerceAtLeast(1000f / duration)
                                onScrub(((scrub ?: playing) + dir * step).coerceIn(0f, 1f))
                                actions.interact()
                            }
                        } else {
                            // Bırakınca: kaydırma varsa o konuma git; kısa basışsa 30/45/60… sn birikimli sarma.
                            val target = scrub
                            if (target != null) {
                                actions.seekToFraction(target)
                                onScrub(null)
                            } else actions.seek(dir)
                        }
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        // Kontrolleri açan basışın "bırakma" olayı yanlışlıkla duraklatmasın: önce basış görülmeli.
                        if (down) okDown = true
                        else if (okDown) {
                            okDown = false
                            actions.togglePlay()
                        }
                        true
                    }
                    else -> false
                }
            }
            .focusable()
            .pointerInput(duration) {
                detectTapGestures { offset -> if (duration > 0) actions.seekToFraction(offset.x / size.width) }
            }
            .pointerInput(duration) {
                // Dokunmatik: parmağı sürükleyerek istenen yere git.
                detectHorizontalDragGestures(
                    onDragStart = { offset -> if (duration > 0) onScrub((offset.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { scrub?.let { actions.seekToFraction(it) }; onScrub(null) },
                    onDragCancel = { onScrub(null) },
                ) { change, _ ->
                    if (duration > 0) onScrub((change.position.x / size.width).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(thickness).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.25f)))
        Box(Modifier.fillMaxWidth(fraction).height(thickness).clip(RoundedCornerShape(5.dp)).background(LiLiColors.Turquoise))
        if (focused) {
            // Odak göstergesi: çubuğun üzerinde küçük yuvarlak.
            Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                drawCircle(LiLiColors.Turquoise, radius = 11.dp.toPx(), center = Offset(size.width * fraction, size.height / 2))
            }
        }
    }
}

enum class Glyph { PLAY, PAUSE, REWIND, FORWARD, NEXT, VOLUME, SUBTITLES, AUDIO, SPEED, INFO, FIT }

/** Yazı yerine sembol: ek kütüphane gerekmesin diye çizilir. */
@Composable
private fun GlyphIcon(glyph: Glyph, modifier: Modifier = Modifier) {
    val color = LiLiColors.Text
    Box(modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = 0.09f * w, cap = StrokeCap.Round)
            fun poly(vararg pts: Pair<Float, Float>) {
                val path = Path().apply {
                    moveTo(pts[0].first * w, pts[0].second * h)
                    for (i in 1 until pts.size) lineTo(pts[i].first * w, pts[i].second * h)
                    close()
                }
                drawPath(path, color)
            }
            when (glyph) {
                Glyph.PLAY -> poly(0.25f to 0.1f, 0.88f to 0.5f, 0.25f to 0.9f)
                Glyph.PAUSE -> {
                    drawRect(color, Offset(0.2f * w, 0.12f * h), Size(0.2f * w, 0.76f * h))
                    drawRect(color, Offset(0.6f * w, 0.12f * h), Size(0.2f * w, 0.76f * h))
                }
                Glyph.NEXT -> {
                    poly(0.12f to 0.15f, 0.72f to 0.5f, 0.12f to 0.85f)
                    drawRect(color, Offset(0.76f * w, 0.15f * h), Size(0.12f * w, 0.7f * h))
                }
                Glyph.REWIND, Glyph.FORWARD -> {
                    // Dairesel ok: üstten başlar, neredeyse tam tur döner; ok ucu üstte, dönüş yönünü gösterir.
                    val back = glyph == Glyph.REWIND
                    val r = 0.36f * w
                    drawArc(color, startAngle = -90f, sweepAngle = if (back) 290f else -290f, useCenter = false,
                        topLeft = Offset(0.5f * w - r, 0.54f * h - r), size = Size(2 * r, 2 * r), style = stroke)
                    val top = 0.54f * h - r
                    val dir = if (back) -1f else 1f
                    poly(0.5f to (top / h - 0.13f), (0.5f + dir * 0.2f) to top / h, 0.5f to (top / h + 0.13f))
                }
                Glyph.VOLUME -> {
                    poly(0.08f to 0.38f, 0.28f to 0.38f, 0.5f to 0.18f, 0.5f to 0.82f, 0.28f to 0.62f, 0.08f to 0.62f)
                    drawArc(color, -50f, 100f, false, Offset(0.3f * w, 0.28f * h), Size(0.44f * w, 0.44f * h), style = stroke)
                    drawArc(color, -55f, 110f, false, Offset(0.2f * w, 0.14f * h), Size(0.68f * w, 0.72f * h), style = stroke)
                }
                Glyph.SUBTITLES -> {
                    drawRoundRect(color, Offset(0.06f * w, 0.18f * h), Size(0.88f * w, 0.64f * h),
                        CornerRadius(0.1f * w), style = stroke)
                    drawRect(color, Offset(0.2f * w, 0.5f * h), Size(0.24f * w, 0.07f * h))
                    drawRect(color, Offset(0.5f * w, 0.5f * h), Size(0.3f * w, 0.07f * h))
                    drawRect(color, Offset(0.2f * w, 0.64f * h), Size(0.4f * w, 0.07f * h))
                }
                Glyph.AUDIO -> {
                    drawOval(color, Offset(0.14f * w, 0.62f * h), Size(0.36f * w, 0.28f * h))
                    drawRect(color, Offset(0.44f * w, 0.1f * h), Size(0.09f * w, 0.62f * h))
                    poly(0.5f to 0.1f, 0.88f to 0.3f, 0.88f to 0.5f, 0.5f to 0.32f)
                }
                Glyph.SPEED -> {
                    drawArc(color, 150f, 240f, false, Offset(0.08f * w, 0.14f * h), Size(0.84f * w, 0.84f * h), style = stroke)
                    drawLine(color, Offset(0.5f * w, 0.56f * h), Offset(0.76f * w, 0.3f * h), strokeWidth = 0.1f * w, cap = StrokeCap.Round)
                    drawCircle(color, 0.07f * w, Offset(0.5f * w, 0.56f * h))
                }
                Glyph.INFO -> {
                    drawCircle(color, 0.46f * w, Offset(0.5f * w, 0.5f * h))
                    drawCircle(Color.Black, 0.06f * w, Offset(0.5f * w, 0.28f * h))
                    drawRect(Color.Black, Offset(0.44f * w, 0.42f * h), Size(0.12f * w, 0.36f * h))
                }
                Glyph.FIT -> {
                    // Dört köşe: tam ekran simgesi.
                    val c = 0.28f
                    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                        drawLine(color, Offset(x * w, y * h), Offset((x + dx * c) * w, y * h), 0.09f * w, StrokeCap.Round)
                        drawLine(color, Offset(x * w, y * h), Offset(x * w, (y + dy * c) * h), 0.09f * w, StrokeCap.Round)
                    }
                    corner(0.1f, 0.14f, 1f, 1f); corner(0.9f, 0.14f, -1f, 1f)
                    corner(0.1f, 0.86f, 1f, -1f); corner(0.9f, 0.86f, -1f, -1f)
                }
            }
        }
        if (glyph == Glyph.REWIND || glyph == Glyph.FORWARD) {
            Text("10", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun GlyphButton(glyph: Glyph, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = description },
        shape = CircleShape,
        containerColor = Color.Transparent,
        focusedScale = 1.1f,
    ) {
        GlyphIcon(glyph, Modifier.padding(11.dp))
    }
}

/** Ses seviyesi çubuğu (uygulama içi). Odaktayken sol/sağ %5 değiştirir. */
@Composable
private fun VolumeSlider(volume: Float, actions: PlayerActions) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .width(130.dp)
            .height(30.dp)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                val code = native.keyCode
                if (code != android.view.KeyEvent.KEYCODE_DPAD_LEFT && code != android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                    false
                } else {
                    if (native.action == android.view.KeyEvent.ACTION_DOWN) {
                        val delta = if (code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) -0.05f else 0.05f
                        actions.setVolume((volume + delta).coerceIn(0f, 1f))
                    }
                    true
                }
            }
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures { offset -> actions.setVolume((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    actions.setVolume((change.position.x / size.width).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val track = if (focused) 6.dp else 4.dp
        Box(Modifier.fillMaxWidth().height(track).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.3f)))
        Box(Modifier.fillMaxWidth(volume).height(track).clip(RoundedCornerShape(3.dp)).background(Color.White))
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            drawCircle(Color.White, radius = (if (focused) 9.dp else 7.dp).toPx(), center = Offset(size.width * volume, size.height / 2))
        }
    }
}

/** Dizide son 1,5 dakikada sağ altta çıkan "Sonraki Bölüme Geç" uyarısı. */
@Composable
private fun NextEpisodePrompt(isTv: Boolean, edge: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.padding(end = edge, bottom = edge.coerceAtLeast(24.dp)),
        shape = RoundedCornerShape(24.dp),
        focusedScale = 1.03f,
    ) {
        Text(
            if (isTv) "Sonraki Bölüme Geç  (OK)" else "Sonraki Bölüme Geç",
            Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
            style = MaterialTheme.typography.labelLarge, maxLines = 1,
        )
    }
}

@Composable
private fun OptionPanel(title: String, options: List<PanelOption>, bottomSheet: Boolean, onClose: () -> Unit) {
    val selectedIndex = options.indexOfFirst { it.selected }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    val focus = remember { FocusRequester() }
    RequestFocus(focus)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Column(
            Modifier
                .align(if (bottomSheet) Alignment.BottomCenter else Alignment.CenterEnd)
                .then(if (bottomSheet) Modifier.fillMaxWidth().heightIn(max = 420.dp) else Modifier.width(380.dp).fillMaxHeight())
                .background(LiLiColors.Surface.copy(alpha = 0.97f))
                .pointerInput(Unit) { detectTapGestures { } }
                .safeDrawingPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (options.isEmpty()) {
                Text("Bu videoda seçenek bulunamadı.", color = LiLiColors.Muted)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f, fill = false),
                contentPadding = PaddingValues(6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(options) { i, option ->
                    FocusableSurface(
                        onClick = option.onClick,
                        focusedScale = 1.03f,
                        modifier = Modifier.fillMaxWidth().then(if (i == selectedIndex) Modifier.focusRequester(focus) else Modifier),
                    ) {
                        Text(
                            (if (option.selected) "✓  " else "      ") + option.label,
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item {
                    TextButton("Kapat", onClose, Modifier.fillMaxWidth().then(if (options.isEmpty()) Modifier.focusRequester(focus) else Modifier))
                }
            }
        }
    }
}

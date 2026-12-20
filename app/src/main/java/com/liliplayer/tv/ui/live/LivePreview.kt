@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.liliplayer.tv.ui.live

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.LiLiApp
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.ui.theme.LiLiColors
import androidx.media3.common.MediaItem as ExoItem

/**
 * Canlı TV'de kanala ilk OK: sağda küçük canlı önizleme. İkinci OK tam ekran oynatıcıyı açar.
 * Tam ekrana geçmeden önce [release] çağrılır; böylece aynı anda tek bağlantı kullanılır
 * (birçok IPTV sağlayıcısı eşzamanlı bağlantıyı sınırlar).
 */
class LivePreview(context: Context) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var retries = 0
    private var triedHls = false

    var player by mutableStateOf<ExoPlayer?>(null)
        private set
    var item by mutableStateOf<MediaItem?>(null)
        private set
    var failed by mutableStateOf(false)
        private set

    fun show(channel: MediaItem) {
        release()
        (appContext as LiLiApp).dropHandoff()
        item = channel
        failed = false
        retries = 0
        triedHls = false
        val app = appContext as LiLiApp
        val dataSource = DefaultDataSource.Factory(appContext, OkHttpDataSource.Factory(app.client.http))
        val exo = ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(appContext).setDataSourceFactory(dataSource))
            .setLoadControl(
                DefaultLoadControl.Builder().setBufferDurationsMs(8_000, 20_000, 1_000, 2_000).build(),
            )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.addListener(listener)
        exo.setMediaItem(toExo(channel, null))
        exo.playWhenReady = true
        exo.prepare()
        player = exo
    }

    /**
     * Önizlemede çalan oynatıcıyı kapatmadan tam ekran oynatıcıya devreder (kesintisiz geçiş).
     * Önizleme bu kanala ait değilse veya hata verdiyse false döner; çağıran [release] ile kapatır.
     */
    fun handOff(channelId: String): Boolean {
        val exo = player ?: return false
        if (item?.id != channelId || failed) return false
        handler.removeCallbacksAndMessages(null)
        exo.removeListener(listener)
        player = null
        item = null
        (appContext as LiLiApp).putHandoff(LiLiApp.PlayerHandoff(exo, channelId))
        return true
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        val old = player
        player = null
        item = null
        failed = false
        old?.let {
            it.removeListener(listener)
            it.release()
        }
    }

    private fun toExo(channel: MediaItem, mime: String?): ExoItem =
        ExoItem.Builder().setUri(channel.url).setMimeType(mime).build()

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            val exo = player ?: return
            val channel = item ?: return
            when {
                error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                    exo.seekToDefaultPosition()
                    exo.prepare()
                }
                // Uzantısız HLS adresleri için bir kez HLS olarak dene (tam ekran oynatıcıyla aynı).
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED && !triedHls -> {
                    triedHls = true
                    exo.setMediaItem(toExo(channel, MimeTypes.APPLICATION_M3U8))
                    exo.prepare()
                }
                retries < 2 -> {
                    retries++
                    handler.postDelayed({ player?.prepare() }, 1_500L)
                }
                else -> failed = true
            }
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) failed = false
        }
    }
}

/** 16:9 önizleme kutusu. Oynatıcı yokken ipucu metnini gösterir. */
@Composable
fun LivePreviewBox(preview: LivePreview, modifier: Modifier = Modifier) {
    Box(
        modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val exo = preview.player
        if (exo != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        isFocusable = false
                        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { it.player = exo },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                "Önizleme için bir kanala OK'a basın",
                style = MaterialTheme.typography.bodySmall, color = LiLiColors.Muted,
                textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp),
            )
        }
        if (preview.failed) {
            Text(
                "Önizleme açılamadı. Tam ekran için tekrar OK'a basın.",
                style = MaterialTheme.typography.bodySmall, color = LiLiColors.Turquoise,
                textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp),
            )
        }
    }
}

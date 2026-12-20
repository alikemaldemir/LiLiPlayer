package com.liliplayer.tv.player

import com.liliplayer.tv.ui.i18n.I18n

import androidx.media3.ui.AspectRatioFrameLayout
import android.app.UiModeManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.liliplayer.tv.LiLiApp
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.ui.theme.LiLiTheme
import kotlinx.coroutines.launch
import androidx.media3.common.MediaItem as ExoItem

data class PlayRequest(
    val profileId: Long,
    val items: List<MediaItem>,
    val index: Int,
    val startPosition: Long,
    /** Kategori kimliği -> ad (oynatıcıdaki bilgi satırı için). */
    val categories: Map<String, String> = emptyMap(),
)

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private val app get() = application as LiLiApp
    private val state = PlayerUiState()
    private lateinit var request: PlayRequest
    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val seek = SeekAccumulator()
    private var index = 0
    private var position = 0L
    private var resumePlaying = true
    private var retries = 0
    private var triedHls = false
    private var resetTracksOnce = true

    private val isLive get() = request.items[index].type == MediaType.CHANNEL

    private val retry = Runnable { player?.prepare() }
    private val clearSeekLabel = Runnable { state.seekLabel = null }

    /** Tekrar algılama aralığı dolunca birikmiş basışlar tek bir seekTo ile uygulanır. */
    private val applySeek = Runnable {
        val p = player ?: return@Runnable
        if (seek.pending) {
            p.seekTo(seek.target(p.duration.takeIf { it != C.TIME_UNSET } ?: 0L))
            seek.reset()
            state.position = p.currentPosition
        }
        handler.postDelayed(clearSeekLabel, 900)
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (player?.isPlaying == true) saveProgress()
            handler.postDelayed(this, 5_000)
        }
    }

    private val actions by lazy {
        PlayerActions(
            togglePlay = ::togglePlay,
            seek = ::pressSeek,
            seekToFraction = ::seekToFraction,
            step = ::step,
            pick = ::pickTrack,
            setSpeed = { player?.setPlaybackSpeed(it); state.panel = null },
            interact = ::interact,
            toggleControls = {
                state.controls = !state.controls
                interact()
            },
            openPanel = { state.panel = it },
            skip = ::skipBy,
            setVolume = { v -> state.volume = v.coerceIn(0f, 1f); player?.volume = state.volume; interact() },
            cycleResize = {
                state.resizeMode = when (state.resizeMode) {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                interact()
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pending = app.playRequest
        if (pending == null || pending.items.isEmpty()) {
            finish()
            return
        }
        request = pending
        index = pending.index
        position = pending.startPosition
        state.index = index
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.also {
                it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val uiMode = getSystemService(UiModeManager::class.java)
        val isTv = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature("android.software.leanback")
        setContent { LiLiTheme { PlayerScreen(state, request, isTv, actions) } }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    state.panel != null -> state.panel = null
                    state.controls -> state.controls = false
                    else -> finish()
                }
            }
        })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!::request.isInitialized) return
        val dataSource = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(app.client.http))
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
            .build()
        // Canlı TV önizlemesinden geliyorsa aynı oynatıcı kullanılır: yayın yeniden açılmaz, takılma olmaz.
        val handed = if (isLive) app.takeHandoff(request.items[index].id) else null
        val exo = handed ?: ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        if (handed != null) {
            // Çalan kanal yerinde kalır; önceki ve sonraki kanallar kuyruğa eklenir (kanal değiştirme için).
            exo.addMediaItems(0, request.items.subList(0, index).map { toExo(it) })
            exo.addMediaItems(request.items.subList(index + 1, request.items.size).map { toExo(it) })
        } else {
            exo.setMediaItems(request.items.map { toExo(it) }, index, if (isLive) C.TIME_UNSET else position)
        }
        exo.addListener(listener)
        exo.volume = state.volume
        exo.playWhenReady = isLive || resumePlaying
        exo.prepare()
        player = exo
        state.playWhenReady = exo.playWhenReady
        state.player = exo
        state.controls = false
        handler.postDelayed(ticker, 5_000)
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        seek.reset()
        state.seekLabel = null
        player?.let {
            saveProgress()
            index = it.currentMediaItemIndex
            position = it.currentPosition
            resumePlaying = it.playWhenReady
            state.index = index
            state.player = null
            it.removeListener(listener)
            it.release()
        }
        player = null
        super.onStop()
    }

    private fun interact() {
        state.interaction += 1
    }

    private fun toExo(item: MediaItem, mimeType: String? = null): ExoItem = ExoItem.Builder()
        .setUri(item.url)
        .setMimeType(mimeType)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).build())
        .build()

    private fun saveProgress() {
        val current = player ?: return
        val item = request.items.getOrNull(current.currentMediaItemIndex) ?: return
        val live = item.type == MediaType.CHANNEL
        // Yalnızca gerçekten açılmış içerik geçmişe yazılır.
        if (current.playbackState != Player.STATE_READY && current.playbackState != Player.STATE_ENDED) return
        val time = if (live) 0 else current.currentPosition
        val duration = if (live || current.duration == C.TIME_UNSET) 0 else current.duration
        app.scope.launch { app.library.saveProgress(request.profileId, item, time, duration) }
    }

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            state.playWhenReady = playWhenReady
            // Duraklatılınca alt menü açılır ve kapanmaz.
            if (!playWhenReady) state.controls = true
            interact()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                retries = 0
                state.error = null
                saveProgress()
            }
            if (playbackState == Player.STATE_ENDED) saveProgress()
        }

        override fun onTracksChanged(tracks: Tracks) {
            state.tracks = tracks
        }

        override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) {
            state.textDisabled = parameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            state.speed = playbackParameters.speed
        }

        override fun onMediaItemTransition(mediaItem: ExoItem?, reason: Int) {
            val current = player ?: return
            val newIndex = current.currentMediaItemIndex
            if (newIndex == index) return
            index = newIndex
            state.index = newIndex
            retries = 0
            triedHls = false
            state.error = null
            handler.removeCallbacks(applySeek)
            seek.reset()
            state.seekLabel = null
            val item = request.items[newIndex]
            if (item.type == MediaType.CHANNEL) {
                Toast.makeText(this@PlayerActivity, item.title, Toast.LENGTH_SHORT).show()
            } else {
                // Yeni bölümde bilgi satırı kısa süre görünür.
                state.controls = true
                interact()
            }
            // Dizi kaydı hemen yeni bölüme taşınır (aynı dizi için tek kayıt).
            saveProgress()
        }

        override fun onPlayerError(error: PlaybackException) {
            val current = player ?: return
            val trackProblem = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
            when {
                error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> {
                    current.seekToDefaultPosition()
                    current.prepare()
                }
                // Desteklenmeyen ses/altyazı seçildiyse varsayılan parçalara dön.
                trackProblem && resetTracksOnce -> {
                    resetTracksOnce = false
                    current.trackSelectionParameters =
                        current.trackSelectionParameters.buildUpon().clearOverrides().build()
                    Toast.makeText(this@PlayerActivity, I18n.tr("Bu parça desteklenmiyor, varsayılana dönüldü"), Toast.LENGTH_LONG).show()
                    current.prepare()
                }
                // Uzantısız HLS adresleri için bir kez HLS olarak dene.
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED && !triedHls -> {
                    triedHls = true
                    val at = current.currentPosition
                    current.replaceMediaItem(index, toExo(request.items[index], MimeTypes.APPLICATION_M3U8))
                    current.seekTo(index, at)
                    current.prepare()
                }
                retries < 5 -> {
                    retries++
                    Toast.makeText(this@PlayerActivity, I18n.tr("Yeniden bağlanılıyor ($retries/5)"), Toast.LENGTH_SHORT).show()
                    handler.removeCallbacks(retry)
                    handler.postDelayed(retry, retries * 2_000L)
                }
                else -> {
                    state.error = "Yayın açılamadı (${error.errorCodeName}). Tekrar denemek için OK'a basın veya ekrana dokunun."
                    state.controls = true
                }
            }
        }
    }

    private fun retryNow() {
        val current = player ?: return
        retries = 0
        state.error = null
        current.prepare()
    }

    private fun togglePlay() {
        val p = player ?: return
        if (p.playerError != null) {
            retryNow()
            return
        }
        if (p.playWhenReady && p.playbackState != Player.STATE_ENDED) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
        interact()
    }

    /** Basışlar kısa aralıkta toplanır; yalnızca aralık dolunca tek seekTo yapılır. */
    private fun pressSeek(direction: Int) {
        val p = player ?: return
        if (isLive) return
        handler.removeCallbacks(applySeek)
        handler.removeCallbacks(clearSeekLabel)
        val total = seek.press(direction, p.currentPosition)
        val duration = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        state.seekLabel = SeekAccumulator.label(total) + "  →  " + formatTime(seek.target(duration))
        interact()
        handler.postDelayed(applySeek, SEEK_WINDOW_MS)
    }

    /** Düğmelerle sabit adımlı sarma (örn. ±10 sn). */
    private fun skipBy(seconds: Int) {
        val p = player ?: return
        if (isLive) return
        val duration = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        handler.removeCallbacks(applySeek)
        seek.reset()
        val raw = p.currentPosition + seconds * 1000L
        p.seekTo(if (duration > 0) raw.coerceIn(0L, duration) else raw.coerceAtLeast(0L))
        state.position = p.currentPosition
        interact()
    }

    private fun seekToFraction(fraction: Float) {
        val p = player ?: return
        val duration = p.duration.takeIf { it != C.TIME_UNSET } ?: return
        handler.removeCallbacks(applySeek)
        seek.reset()
        p.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
        state.position = p.currentPosition
        interact()
    }

    /** Kanalda sonraki/önceki kanal (başa sarar); dizide sonraki/önceki bölüm. */
    private fun step(delta: Int) {
        val p = player ?: return
        val count = request.items.size
        if (count < 2) return
        val from = p.currentMediaItemIndex
        val target = if (isLive) (from + delta + count) % count else from + delta
        if (target !in 0 until count) return
        p.seekToDefaultPosition(target)
        p.prepare()
    }

    private fun pickTrack(option: TrackOption) {
        val p = player ?: return
        try {
            val builder = p.trackSelectionParameters.buildUpon()
            val group = option.group
            if (group == null) {
                builder.setTrackTypeDisabled(option.type, true).clearOverridesOfType(option.type)
            } else {
                builder.setTrackTypeDisabled(option.type, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.index))
            }
            // prepare() çağrılmaz: video yeniden yüklenmez, konum korunur.
            p.trackSelectionParameters = builder.build()
        } catch (e: Exception) {
            Toast.makeText(this, I18n.tr("Bu parça desteklenmiyor"), Toast.LENGTH_SHORT).show()
        }
        state.panel = null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val p = player ?: return super.dispatchKeyEvent(event)
        interact()
        val down = event.action == KeyEvent.ACTION_DOWN
        // Tuşa basılı tutmak (repeat) basış sayılmaz; her gerçek basış bir kez işlenir.
        val first = down && event.repeatCount == 0
        val code = event.keyCode
        when (code) {
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_FORWARD -> {
                if (first) pressSeek(1)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> {
                if (first) pressSeek(-1)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (first) togglePlay()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                if (first && !p.playWhenReady) togglePlay()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (first && p.playWhenReady) togglePlay()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> {
                if (first) step(1)
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (first) step(-1)
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (first) state.controls = !state.controls
                return true
            }
        }
        // Kontroller kapalıyken kumanda tuşları doğrudan oynatıcıyı yönetir.
        if (!state.controls && state.panel == null) {
            val live = isLive
            when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (first) {
                        val item = request.items[index]
                        val next = showNextEpisodePrompt(
                            item.type == MediaType.EPISODE, index < request.items.size - 1, state.position, state.duration,
                        )
                        // "Sonraki Bölüme Geç" uyarısı görünürken OK doğrudan sonraki bölüme geçer.
                        if (next) step(1)
                        else if (p.playerError != null) retryNow() else state.controls = true
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (first) if (live) state.controls = true else pressSeek(1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (first) if (live) state.controls = true else pressSeek(-1)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (first) if (live) step(1) else state.controls = true
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (first) if (live) step(-1) else state.controls = true
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private companion object {
        const val SEEK_WINDOW_MS = 700L
    }
}

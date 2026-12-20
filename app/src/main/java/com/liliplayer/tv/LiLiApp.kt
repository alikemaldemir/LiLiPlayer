package com.liliplayer.tv

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.room.Room
import android.content.res.Configuration
import com.liliplayer.tv.cloud.AndroidCloudStore
import com.liliplayer.tv.cloud.CloudApi
import com.liliplayer.tv.cloud.CloudConfig
import com.liliplayer.tv.cloud.CloudManager
import com.liliplayer.tv.cloud.DeviceMeta
import com.liliplayer.tv.cloud.LibraryProfileSink
import com.liliplayer.tv.cloud.cleanName
import com.liliplayer.tv.data.IptvRepository
import com.liliplayer.tv.data.local.LibraryStore
import com.liliplayer.tv.data.local.LiLiDatabase
import com.liliplayer.tv.data.remote.IptvClient
import com.liliplayer.tv.player.PlayRequest
import com.liliplayer.tv.update.AppUpdater
import com.liliplayer.tv.update.UpdateClient
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Basit bağımlılık kapsayıcısı. */
class LiLiApp : Application() {
    val client by lazy { IptvClient() }
    val library by lazy {
        LibraryStore(Room.databaseBuilder(this, LiLiDatabase::class.java, "liliplayer.db")
            .addMigrations(com.liliplayer.tv.data.local.MIGRATION_1_2, com.liliplayer.tv.data.local.MIGRATION_2_3)
            .build().dao())
    }
    val repository by lazy { IptvRepository(client) }

    /** LiLiPlayer Cloud: eşleştirme ve panelden profil eşitleme. İsteğe bağlıdır; bağlanılmazsa hiçbir ağ isteği yapılmaz. */
    val cloudStore by lazy { AndroidCloudStore(this) }
    val cloud by lazy {
        val info = packageManager.getPackageInfo(packageName, 0)
        val tv = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK == Configuration.UI_MODE_TYPE_TELEVISION
        @Suppress("DEPRECATION")
        val code = info.versionCode
        CloudManager(
            api = CloudApi(CloudConfig.API_URL, "LiLiPlayer/${info.versionName ?: code}"),
            store = cloudStore,
            sink = LibraryProfileSink(library),
            meta = DeviceMeta(
                name = cleanName("${Build.MANUFACTURER} ${Build.MODEL}", 64, "LiLiPlayer"),
                platform = if (tv) "android-tv" else "android",
                appVersion = code,
            ),
            scope = scope,
        )
    }

    /** Uygulama içi güncelleme (GitHub Releases). Açılışta en çok 6 saatte bir sessizce denetlenir. */
    val updater by lazy {
        val info = packageManager.getPackageInfo(packageName, 0)
        @Suppress("DEPRECATION")
        val code = info.versionCode.toLong()
        AppUpdater(this, scope, UpdateClient("LiLiPlayer/${info.versionName ?: code}"), code)
    }

    /** Ekran kapansa da veritabanı yazımının tamamlanması için. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.liliplayer.tv.ui.i18n.I18n.load(this)
        LauncherSwitch.apply(this)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Adreslerde şifre bulunabileceği için bağlantılar rapordan çıkarılır.
            val report = error.stackTraceToString().replace(Regex("""https?://\S+"""), "[adres]").take(1500)
            getSharedPreferences("liliplayer", Context.MODE_PRIVATE).edit().putString("crash", report).commit()
            previous?.uncaughtException(thread, error)
        }
    }

    /** Oynatıcıya verilen liste. Intent boyut sınırını aşmamak için bellekte tutulur. */
    var playRequest: PlayRequest? = null

    /**
     * Canlı TV önizlemesinden tam ekrana devredilen oynatıcı: aynı bağlantı sürer, kanal yeniden açılmaz.
     * [takeHandoff] kanal eşleşmezse oynatıcıyı serbest bırakır; böylece sahipsiz oynatıcı kalmaz.
     */
    class PlayerHandoff(val player: ExoPlayer, val channelId: String)

    private var handoff: PlayerHandoff? = null

    fun putHandoff(value: PlayerHandoff) {
        handoff?.player?.release()
        handoff = value
    }

    fun takeHandoff(channelId: String): ExoPlayer? {
        val h = handoff ?: return null
        handoff = null
        if (h.channelId == channelId) return h.player
        h.player.release()
        return null
    }

    fun dropHandoff() {
        handoff?.player?.release()
        handoff = null
    }
}

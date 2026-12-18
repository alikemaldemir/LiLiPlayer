package com.liliplayer.tv.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val percent: Int) : UpdateState
    /** Kurulum penceresi açıldı (veya "bilinmeyen kaynak" izni isteniyor). */
    data class Installing(val info: UpdateInfo, val needsPermission: Boolean) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Uygulama içi güncelleme: GitHub Release'teki update.json'a bakar, yeni sürüm varsa APK'yı indirir,
 * SHA-256 ve imzayı doğrular, sonra Android'in kurulum penceresini açar (kullanıcı bir kez "Kur"a basar).
 */
class AppUpdater(
    private val context: Context,
    private val scope: CoroutineScope,
    private val client: UpdateClient,
    private val currentVersionCode: Long,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val prefs = context.getSharedPreferences("liliplayer_update", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state
    private val busy = Mutex()
    private val dir get() = File(context.cacheDir, "updates")

    /** Açılışta: son denetimden yeterince zaman geçtiyse sessizce denetler. */
    /** Uygulama her açıldığında denetler (tek küçük istek); yeni sürüm varsa üstte "Güncelle" düğmesi çıkar. */
    fun checkAtStartup() = check()

    fun checkIfDue() {
        val last = prefs.getLong("lastCheck", 0)
        if (System.currentTimeMillis() - last < UpdateConfig.CHECK_INTERVAL_MS) return
        check()
    }

    fun check() {
        if (_state.value is UpdateState.Checking || _state.value is UpdateState.Downloading) return
        scope.launch {
            if (!busy.tryLock()) return@launch
            try {
                _state.value = UpdateState.Checking
                val info = withContext(io) { client.fetchInfo() }
                prefs.edit().putLong("lastCheck", System.currentTimeMillis()).apply()
                _state.value = if (isNewerVersion(info, currentVersionCode)) UpdateState.Available(info) else UpdateState.UpToDate
                if (!isNewerVersion(info, currentVersionCode)) cleanup(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                // Sessiz denetimde "henüz sürüm yok" hata sayılmaz.
                _state.value = if (e.kind == UpdateErrorKind.NOT_FOUND) UpdateState.UpToDate else UpdateState.Failed(e.message.orEmpty())
            } finally {
                busy.unlock()
            }
        }
    }

    /** Available durumundaki sürümü indirir, doğrular ve kurulum penceresini açar. */
    fun downloadAndInstall() {
        val info = (_state.value as? UpdateState.Available)?.info
            ?: (_state.value as? UpdateState.Installing)?.info
            ?: return
        scope.launch {
            if (!busy.tryLock()) return@launch
            try {
                // İzin yoksa önce izin sayfası açılır; kullanıcı döndüğünde aynı düğme yeniden denenir.
                if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                    _state.value = UpdateState.Installing(info, needsPermission = true)
                    openPermissionSettings()
                    return@launch
                }
                dir.mkdirs()
                cleanup(info)
                val target = File(dir, "LiLiPlayer-${info.versionName}.apk")
                _state.value = UpdateState.Downloading(info, 0)
                var lastPercent = -1
                withContext(io) {
                    client.download(info, target) { done, total ->
                        val percent = if (total > 0) (done * 100 / total).toInt() else 0
                        if (percent != lastPercent) {
                            lastPercent = percent
                            _state.value = UpdateState.Downloading(info, percent)
                        }
                    }
                }
                val problem = verifyArchive(target, info)
                if (problem != null) {
                    target.delete()
                    _state.value = UpdateState.Failed(problem)
                    return@launch
                }
                _state.value = UpdateState.Installing(info, needsPermission = false)
                launchInstaller(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                _state.value = UpdateState.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                _state.value = UpdateState.Failed("Güncelleme kurulamadı.")
            } finally {
                busy.unlock()
            }
        }
    }

    /** İndirilen dosyanın gerçekten bu uygulamanın daha yeni sürümü olduğunu ve aynı anahtarla imzalandığını denetler. */
    private fun verifyArchive(apk: File, info: UpdateInfo): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val archive = try {
            pm.getPackageArchiveInfo(apk.path, flags)
        } catch (e: Exception) {
            null
        } ?: return "İndirilen dosya geçerli bir uygulama değil."
        if (archive.packageName != context.packageName) return "İndirilen dosya bu uygulamaya ait değil."
        @Suppress("DEPRECATION")
        val archiveCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        if (archiveCode <= currentVersionCode) return "İndirilen sürüm mevcut sürümden yeni değil."
        if (archiveCode != info.versionCode) return "İndirilen dosya duyurulan sürümle uyuşmuyor."
        val theirs = signers(archive)
        val mine = try {
            signers(pm.getPackageInfo(context.packageName, flags))
        } catch (e: Exception) {
            emptySet()
        }
        // Bilgi alınamazsa karar Android'in kurulumuna bırakılır; alınıp farklıysa baştan durdurulur.
        if (theirs.isNotEmpty() && mine.isNotEmpty() && theirs != mine) {
            return "Yeni sürüm farklı bir imza anahtarıyla imzalı. Uygulamayı bir kez silip yeni sürümü elle kurun."
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun signers(info: android.content.pm.PackageInfo): Set<List<Byte>> {
        val raw = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return raw?.map { it.toByteArray().toList() }?.toSet().orEmpty()
    }

    private fun launchInstaller(apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            _state.value = UpdateState.Failed("Bu cihazda kurulum ekranı açılamadı.")
        }
    }

    private fun openPermissionSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            _state.value = UpdateState.Failed("Bu cihazda \"bilinmeyen kaynaklardan kurulum\" izni açılamadı. Ayarlar'dan elle izin verin.")
        }
    }

    /** Eski indirmeleri siler (yalnızca bu sürümün dosyası kalabilir). */
    private fun cleanup(keep: UpdateInfo?) {
        dir.listFiles()?.forEach { f ->
            if (keep == null || f.name != "LiLiPlayer-${keep.versionName}.apk") f.delete()
        }
    }
}

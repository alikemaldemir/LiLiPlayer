package com.liliplayer.tv.update

import com.liliplayer.tv.cloud.Json
import com.liliplayer.tv.cloud.JsonException
import java.io.InputStream
import java.security.MessageDigest

const val MAX_APK_BYTES = 300L * 1024 * 1024

/** Güncelleme yalnızca GitHub'dan (ve onun dosya sunucularından) indirilir. */
fun isAllowedUpdateHost(host: String): Boolean {
    val h = host.lowercase()
    return h == "github.com" || h.endsWith(".githubusercontent.com")
}

fun isNewerVersion(info: UpdateInfo, currentVersionCode: Long): Boolean = info.versionCode > currentVersionCode

fun sha256Hex(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        digest.update(buffer, 0, n)
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private fun invalid() = UpdateException(UpdateErrorKind.INVALID, "Güncelleme bilgisi geçersiz.")

/**
 * `update.json` doğrulaması. Beklenen biçim:
 * {"versionCode":10,"versionName":"0.8.0","apkUrl":"https://github.com/<repo>/releases/download/v0.8.0/LiLiPlayer-0.8.0.apk",
 *  "sha256":"<64 hane>","size":12345678,"notes":"..."}
 * APK adresi https olmalı, GitHub'da ve bu deponun release yolunda olmalı; böylece bozuk/saldırgan bir
 * update.json başka bir siteye yönlendiremez.
 */
fun parseUpdateInfo(
    text: String,
    repo: String = UpdateConfig.REPO,
    allowInsecure: Boolean = false,
    allowedHost: (String) -> Boolean = ::isAllowedUpdateHost,
): UpdateInfo {
    val root = try {
        Json.parse(text) as? Map<*, *>
    } catch (e: JsonException) {
        null
    } ?: throw invalid()
    val code = root["versionCode"] as? Long ?: throw invalid()
    val name = root["versionName"] as? String ?: throw invalid()
    val url = root["apkUrl"] as? String ?: throw invalid()
    val sha = (root["sha256"] as? String)?.lowercase() ?: throw invalid()
    val size = root["size"] as? Long ?: throw invalid()
    val notes = (root["notes"] as? String).orEmpty()
    if (code <= 0 || !Regex("^[0-9A-Za-z._-]{1,32}$").matches(name)) throw invalid()
    if (!Regex("^[0-9a-f]{64}$").matches(sha)) throw invalid()
    if (size <= 0) throw invalid()
    if (size > MAX_APK_BYTES) throw UpdateException(UpdateErrorKind.TOO_LARGE, "Güncelleme dosyası çok büyük.")
    val uri = try {
        java.net.URI(url)
    } catch (e: Exception) {
        throw invalid()
    }
    val schemeOk = uri.scheme == "https" || (allowInsecure && uri.scheme == "http")
    val host = uri.host ?: throw invalid()
    if (!schemeOk || !allowedHost(host) || uri.userInfo != null) throw invalid()
    if (!allowInsecure && !uri.path.startsWith("/$repo/releases/download/")) throw invalid()
    if (!uri.path.endsWith(".apk")) throw invalid()
    val cleanNotes = notes.filter { it == '\n' || it.code >= 0x20 && it.code != 0x7f }.trim().take(1000)
    return UpdateInfo(code, name, url, sha, size, cleanNotes)
}

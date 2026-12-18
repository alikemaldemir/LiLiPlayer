package com.liliplayer.tv.update

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

/**
 * `update.json` ve APK indirme (engelleyici çağrılar; arka plan iş parçacığında kullanılır).
 * - Yalnızca https ve izinli sunucular (GitHub). Yönlendirmeler elle, en çok 5 adım ve her adımda aynı kurallarla izlenir.
 * - APK, beklenen boyutu aşarsa kesilir; indirme bitince SHA-256 ve boyut denetlenir, uyuşmazsa dosya silinir.
 */
class UpdateClient(
    private val userAgent: String,
    private val allowInsecure: Boolean = false,
    private val allowedHost: (String) -> Boolean = ::isAllowedUpdateHost,
    private val repo: String = UpdateConfig.REPO,
    private val timeoutMs: Int = 20_000,
) {
    fun fetchInfo(url: String = UpdateConfig.INFO_URL): UpdateInfo {
        val conn = open(url)
        try {
            val out = ByteArrayOutputStream()
            conn.inputStream.use { stream ->
                val buffer = ByteArray(4096)
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    if (out.size() + n > MAX_INFO_BYTES) throw UpdateException(UpdateErrorKind.INVALID, "Güncelleme bilgisi geçersiz.")
                    out.write(buffer, 0, n)
                }
            }
            return parseUpdateInfo(out.toString("UTF-8"), repo, allowInsecure, allowedHost)
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw network()
        } finally {
            conn.disconnect()
        }
    }

    /** APK'yı [target] dosyasına indirir ve doğrular. [onProgress]: (inen bayt, toplam bayt). */
    fun download(info: UpdateInfo, target: File, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        val part = File(target.path + ".part")
        part.delete()
        val conn = open(info.apkUrl)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        // Beklenenden fazla veri gelirse hemen dur (sonsuz/yanlış dosya).
                        if (total > info.size) throw UpdateException(UpdateErrorKind.HASH_MISMATCH, "İndirilen dosya doğrulanamadı.")
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                        onProgress(total, info.size)
                    }
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (total != info.size || hex != info.sha256) {
                throw UpdateException(UpdateErrorKind.HASH_MISMATCH, "İndirilen dosya doğrulanamadı.")
            }
            target.delete()
            if (!part.renameTo(target)) throw network()
        } catch (e: UpdateException) {
            part.delete()
            throw e
        } catch (e: IOException) {
            part.delete()
            throw network()
        } finally {
            conn.disconnect()
        }
    }

    private fun network() = UpdateException(UpdateErrorKind.NETWORK, "Sunucuya ulaşılamadı. İnternet bağlantısını kontrol edin.")

    /** Yönlendirmeleri kendimiz izleriz: her adım https + izinli sunucu olmalı. */
    private fun open(start: String): HttpURLConnection {
        var current = start
        repeat(MAX_REDIRECTS + 1) {
            val uri = try {
                URI(current)
            } catch (e: Exception) {
                throw UpdateException(UpdateErrorKind.INVALID, "Güncelleme adresi geçersiz.")
            }
            val schemeOk = uri.scheme == "https" || (allowInsecure && uri.scheme == "http")
            val host = uri.host
            if (!schemeOk || host == null || !allowedHost(host)) {
                throw UpdateException(UpdateErrorKind.INVALID, "Güncelleme adresi geçersiz.")
            }
            val conn = try {
                uri.toURL().openConnection() as HttpURLConnection
            } catch (e: IOException) {
                throw network()
            }
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = timeoutMs
                conn.readTimeout = timeoutMs
                conn.useCaches = false
                conn.setRequestProperty("User-Agent", userAgent)
                val status = conn.responseCode
                when (status) {
                    200 -> return conn
                    301, 302, 303, 307, 308 -> {
                        val location = conn.getHeaderField("Location")
                        conn.disconnect()
                        if (location.isNullOrBlank()) throw UpdateException(UpdateErrorKind.INVALID, "Güncelleme adresi geçersiz.")
                        current = uri.resolve(location).toString()
                    }
                    404 -> {
                        conn.disconnect()
                        throw UpdateException(UpdateErrorKind.NOT_FOUND, "Henüz yayınlanmış bir sürüm bulunamadı.")
                    }
                    else -> {
                        conn.disconnect()
                        throw UpdateException(UpdateErrorKind.NETWORK, "Güncelleme sunucusu yanıt vermedi.")
                    }
                }
            } catch (e: IOException) {
                conn.disconnect()
                throw network()
            }
        }
        throw UpdateException(UpdateErrorKind.INVALID, "Güncelleme adresi geçersiz.")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        const val MAX_INFO_BYTES = 16 * 1024
    }
}

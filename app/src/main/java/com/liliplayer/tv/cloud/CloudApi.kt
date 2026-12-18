package com.liliplayer.tv.cloud

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * LiLiPlayer Cloud API istemcisi (engelleyici çağrılar; arka plan iş parçacığında kullanılır).
 * - Yalnızca https (test için allowInsecure ile http://localhost).
 * - Yönlendirme izlenmez (Authorization başlığı başka adrese sızmasın).
 * - Cevap en çok 64 KB; hata iletileri sabit metindir (token, adres, cevap içeriği yok).
 */
class CloudApi(
    baseUrl: String,
    private val userAgent: String,
    private val allowInsecure: Boolean = false,
    private val timeoutMs: Int = 15_000,
) {
    private val base = baseUrl.trimEnd('/')

    init {
        require(base.startsWith("https://") || (allowInsecure && base.startsWith("http://"))) {
            "Bulut adresi https olmalı."
        }
    }

    /** TV kendini numarasıyla kaydeder (ilk bağlanışta). Var olan kaydın profiline dokunmaz. */
    fun register(number: String, meta: DeviceMeta) {
        val body = mapOf("deviceName" to meta.name, "platform" to meta.platform, "appVersion" to meta.appVersion)
        call("POST", "/api/device/register", token = number, body = body)
    }

    /** Sunucudaki cihaz kaydını ve profilini siler. */
    fun disconnect(number: String) {
        call("DELETE", "/api/device", token = number)
    }

    fun sync(token: String): SyncInfo {
        val json = call("GET", "/api/device/sync", token = token)
        if (!json.bool("assigned")) return SyncInfo(false)
        return SyncInfo(true, json.string("profileId"), json.long("revision"))
    }

    /** Atanmış profil, yoksa null. */
    fun profile(token: String): CloudProfile? {
        val json = call("GET", "/api/device/profile", token = token)
        if (!json.bool("assigned")) return null
        val p = json.map("profile")
        return CloudProfile(
            p.string("profileId"), p.string("name"), p.string("type"), p.string("url"),
            p.string("username"), p.string("password"), p.long("revision"),
        )
    }

    private fun call(
        method: String,
        path: String,
        token: String? = null,
        extra: Map<String, String> = emptyMap(),
        body: Map<String, Any?>? = null,
    ): Map<String, Any?> {
        val conn = try {
            java.net.URI.create(base + path).toURL().openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw CloudException(CloudErrorKind.NETWORK, "Bağlantı kurulamadı.")
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", userAgent)
            if (token != null) conn.setRequestProperty("Authorization", "Bearer " + headerSafe(token))
            extra.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                val bytes = Json.encode(body).toByteArray(Charsets.UTF_8)
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.outputStream.use { it.write(bytes) }
            }
            val status = conn.responseCode
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val text = stream.use { readLimited(it) }
            return when {
                status in 200..299 -> parseObject(text)
                status == 401 -> throw CloudException(CloudErrorKind.UNAUTHORIZED, "Cihaz kayıtlı değil.")
                status == 429 -> throw CloudException(CloudErrorKind.RATE_LIMITED, "Çok sık istek gönderildi.")
                status in 500..599 -> throw CloudException(CloudErrorKind.SERVER, "Sunucu hatası.")
                status in 300..399 -> throw invalid()
                else -> throw CloudException(CloudErrorKind.REJECTED, "İstek reddedildi.")
            }
        } catch (e: CloudException) {
            throw e
        } catch (e: IOException) {
            throw CloudException(CloudErrorKind.NETWORK, "Sunucuya ulaşılamadı.")
        } finally {
            conn.disconnect()
        }
    }

    private fun readLimited(stream: InputStream?): String {
        if (stream == null) return ""
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_RESPONSE_BYTES) throw invalid()
            out.write(buffer, 0, n)
        }
        return out.toString("UTF-8")
    }

    private fun parseObject(text: String): Map<String, Any?> {
        val parsed = try {
            Json.parse(text)
        } catch (e: JsonException) {
            throw invalid()
        }
        @Suppress("UNCHECKED_CAST")
        return parsed as? Map<String, Any?> ?: throw invalid()
    }

    /** Başlığa yazılacak değerler: yalnızca görünür ASCII, makul uzunluk (başlık enjeksiyonu engellenir). */
    private fun headerSafe(value: String): String {
        if (value.isEmpty() || value.length > 512 || value.any { it !in '!'..'~' }) throw invalid()
        return value
    }

    private fun invalid() = CloudException(CloudErrorKind.INVALID_RESPONSE, "Sunucudan beklenmeyen cevap geldi.")

    private fun Map<String, Any?>.string(key: String): String = this[key] as? String ?: throw invalid()
    private fun Map<String, Any?>.bool(key: String): Boolean = this[key] as? Boolean ?: throw invalid()
    private fun Map<String, Any?>.long(key: String): Long = (this[key] as? Long) ?: throw invalid()

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.map(key: String): Map<String, Any?> = this[key] as? Map<String, Any?> ?: throw invalid()

    private companion object {
        const val MAX_RESPONSE_BYTES = 64 * 1024
    }
}

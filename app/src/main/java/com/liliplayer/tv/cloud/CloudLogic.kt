package com.liliplayer.tv.cloud

/** Senkron kararı: yerel bulut profili ile sunucudaki atamayı karşılaştırır. */
sealed interface SyncAction {
    /** Değişiklik yok. */
    data object None : SyncAction
    /** Yeni veya değişmiş profili sunucudan çek. */
    data object Fetch : SyncAction
    /** Sunucuda atama yok: yerel bulut profilini kaldır. */
    data object Remove : SyncAction
}

fun decideSync(remote: SyncInfo, localCloudId: String, localRevision: Long): SyncAction = when {
    !remote.assigned -> if (localCloudId.isEmpty()) SyncAction.None else SyncAction.Remove
    localCloudId != remote.profileId || localRevision != remote.revision -> SyncAction.Fetch
    else -> SyncAction.None
}

/** "A43F910C7E2B" -> "A4:3F:91:0C:7E:2B" (ekranda okunaklı gösterim). */
fun formatNumber(number: String): String = number.chunked(2).joinToString(":")

/** Bazı cihazlar/eski sürümler hepsinde aynı (veya boş) ANDROID_ID verir; bunlar kimlik olarak kullanılmaz. */
private val BAD_ANDROID_IDS = setOf("9774d56d682e549c", "0000000000000000", "unknown", "null", "android_id")

fun usableAndroidId(androidId: String?): Boolean {
    val id = androidId?.trim()?.lowercase().orEmpty()
    return id.length >= 8 && id !in BAD_ANDROID_IDS && id.any { it != '0' }
}

/**
 * Kalıcı cihaz numarası: ANDROID_ID'den HMAC-SHA256 ile türetilen 48 bit, 12 büyük onaltılık hane.
 * Aynı cihaz + aynı imza anahtarı = aynı numara (uygulama silinip kurulsa da değişmez).
 */
fun deriveDeviceNumber(androidId: String): String {
    val mac = javax.crypto.Mac.getInstance("HmacSHA256")
    mac.init(javax.crypto.spec.SecretKeySpec("liliplayer-cloud-device-v1".toByteArray(Charsets.UTF_8), "HmacSHA256"))
    val out = mac.doFinal(androidId.trim().lowercase().toByteArray(Charsets.UTF_8))
    return out.take(6).joinToString("") { "%02X".format(it.toInt() and 0xff) }
}

/** ANDROID_ID kullanılamıyorsa: rastgele 48 bit (uygulama verisi silinince değişir). */
fun randomDeviceNumber(random: ByteArray): String {
    require(random.size >= 6)
    return random.take(6).joinToString("") { "%02X".format(it.toInt() and 0xff) }
}

fun isValidDeviceNumber(number: String): Boolean = Regex("^[0-9A-F]{12}$").matches(number)

/** Sunucu 64 karakterden uzun adı reddeder; kontrol karakterleri atılır, kod noktası sınırından kısaltılır. */
fun cleanName(raw: String, max: Int, fallback: String): String {
    val cleaned = raw.filter { it.code >= 0x20 && it.code != 0x7f }.trim()
    if (cleaned.isEmpty()) return fallback
    if (cleaned.length <= max) return cleaned
    var end = max
    if (Character.isHighSurrogate(cleaned[end - 1])) end--
    return cleaned.substring(0, end).trim().ifEmpty { fallback }
}

/** Sunucudan gelen profil cihaza yazılmadan önce doğrulanır; bozuk/boş veri kaydedilmez. */
fun isUsableProfile(p: CloudProfile): Boolean {
    if (p.profileId.isEmpty() || p.name.isBlank()) return false
    val http = p.url.startsWith("http://") || p.url.startsWith("https://")
    if (!http || p.url.any { it.isWhitespace() }) return false
    return when (p.type) {
        "xtream" -> p.username.isNotBlank() && p.password.isNotEmpty()
        "m3u" -> true
        else -> false
    }
}

object CloudMessages {
    fun forError(kind: CloudErrorKind): String = when (kind) {
        CloudErrorKind.NETWORK -> "Sunucuya ulaşılamadı. İnternet bağlantısını kontrol edin."
        CloudErrorKind.SERVER -> "Sunucu şu an yanıt vermiyor. Daha sonra tekrar denenecek."
        CloudErrorKind.RATE_LIMITED -> "Çok sık denendi. Biraz sonra tekrar deneyin."
        CloudErrorKind.UNAUTHORIZED -> "Bu cihaz sunucuda kayıtlı değil."
        CloudErrorKind.REJECTED, CloudErrorKind.INVALID_RESPONSE -> "Sunucudan beklenmeyen bir cevap geldi."
    }
}

package com.liliplayer.tv.update

/** Adresler. Herkese açık; gizli değer içermez. Depo adı değişirse yalnızca burası değişir. */
object UpdateConfig {
    const val REPO = "alikemaldemir/LiLiPlayer"
    const val INFO_URL = "https://github.com/$REPO/releases/latest/download/update.json"

    /** Açılışta en çok bu aralıkta bir denetlenir (GitHub'a gereksiz istek atılmasın). */
    const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
}

enum class UpdateErrorKind { NETWORK, INVALID, TOO_LARGE, HASH_MISMATCH, NOT_FOUND }

/** Mesaj sabit ve güvenlidir: adres veya sunucu cevabı içermez. */
class UpdateException(val kind: UpdateErrorKind, message: String) : Exception(message)

/** GitHub Release'teki `update.json` içeriği (doğrulanmış). */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    /** APK'nın küçük harfli SHA-256 değeri (64 hane). */
    val sha256: String,
    val size: Long,
    val notes: String,
)

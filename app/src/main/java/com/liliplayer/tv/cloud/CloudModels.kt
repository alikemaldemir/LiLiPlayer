package com.liliplayer.tv.cloud

enum class CloudErrorKind {
    /** Cihaz numarası sunucuda kayıtlı değil (kayıt silinmiş). */
    UNAUTHORIZED,
    RATE_LIMITED,
    NETWORK,
    SERVER,
    /** Sunucu isteği reddetti (400, 404, 409...). */
    REJECTED,
    INVALID_RESPONSE,
}

/** Mesaj yalnızca güvenli, sabit bir metindir: adres, token veya sunucu cevabı içermez. */
class CloudException(val kind: CloudErrorKind, message: String) : Exception(message)

data class SyncInfo(val assigned: Boolean, val profileId: String = "", val revision: Long = 0)

class CloudProfile(
    val profileId: String,
    val name: String,
    val type: String,
    val url: String,
    val username: String,
    val password: String,
    val revision: Long,
) {
    override fun toString() = "CloudProfile(profileId=$profileId, type=$type, revision=$revision)"
}

data class DeviceMeta(val name: String, val platform: String, val appVersion: Int)

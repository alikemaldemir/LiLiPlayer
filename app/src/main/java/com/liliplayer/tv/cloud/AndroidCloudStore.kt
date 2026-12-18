package com.liliplayer.tv.cloud

import android.content.Context
import android.provider.Settings
import java.security.SecureRandom

/**
 * Cihaz numarası: ANDROID_ID'den türetilir (uygulama silinip kurulsa da aynı kalır; fabrika ayarında veya
 * imza anahtarı değişirse değişir). ANDROID_ID kullanılamazsa rastgele üretilip uygulama verisinde saklanır.
 * Numara diske yazılmaz (türetilir); yalnızca "bağlı" bilgisi ve gerekirse rastgele yedek numara saklanır.
 */
class AndroidCloudStore(private val context: Context) : DeviceStore {
    private val prefs = context.getSharedPreferences("liliplayer_cloud", Context.MODE_PRIVATE)

    private val androidId: String? by lazy {
        try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (e: Exception) {
            null
        }
    }

    override val stableNumber: Boolean get() = usableAndroidId(androidId)

    @Synchronized
    override fun deviceNumber(): String {
        val id = androidId
        if (usableAndroidId(id)) return deriveDeviceNumber(id!!)
        prefs.getString("fallbackNumber", null)?.takeIf(::isValidDeviceNumber)?.let { return it }
        val number = randomDeviceNumber(ByteArray(6).also { SecureRandom().nextBytes(it) })
        prefs.edit().putString("fallbackNumber", number).commit()
        return number
    }

    override fun isConnected(): Boolean = prefs.getBoolean("connected", false)

    override fun setConnected(value: Boolean) {
        prefs.edit().putBoolean("connected", value).commit()
        // Eski sürümden (0.5.0) kalan, artık kullanılmayan anahtarlar temizlenir.
        if (!value) prefs.edit().remove("token").remove("deviceId").apply()
    }
}

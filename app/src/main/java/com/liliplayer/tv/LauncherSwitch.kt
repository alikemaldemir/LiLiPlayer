package com.liliplayer.tv

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

/**
 * Cihaza göre başlatıcı girişini seçer: TV'de (Android TV, Fire TV, Mi Box) geniş afişli giriş,
 * telefon ve tabletlerde kare simgeli giriş. Aksi halde Fire TV iki girişli uygulamada kare simgeyi seçiyor.
 */
object LauncherSwitch {
    private const val PHONE = "com.liliplayer.tv.LauncherPhone"
    private const val TV = "com.liliplayer.tv.LauncherTv"

    fun isTv(context: Context): Boolean {
        val pm = context.packageManager
        val ui = context.getSystemService(UiModeManager::class.java)
        return ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            pm.hasSystemFeature("android.software.leanback") ||
            pm.hasSystemFeature("amazon.hardware.fire_tv")
    }

    fun apply(context: Context) {
        runCatching {
            if (!isTv(context)) return
            val pm = context.packageManager
            val tv = ComponentName(context, TV)
            val phone = ComponentName(context, PHONE)
            // Önce TV girişini aç, sonra telefon girişini kapat: uygulama hiçbir anda başlatıcısız kalmaz.
            if (pm.getComponentEnabledSetting(tv) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(tv, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            }
            if (pm.getComponentEnabledSetting(phone) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                pm.setComponentEnabledSetting(phone, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

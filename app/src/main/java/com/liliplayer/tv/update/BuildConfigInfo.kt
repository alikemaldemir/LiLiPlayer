package com.liliplayer.tv.update

/** Kurulu sürüm adı (BuildConfig yerine PackageManager; ek derleme ayarı gerekmesin). */
object BuildConfigInfo {
    fun versionName(context: android.content.Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }
}

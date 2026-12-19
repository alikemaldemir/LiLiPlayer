package com.liliplayer.tv.ui.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Seçili uygulama dili (Compose durumu: değişince ekran kendiliğinden yenilenir). Varsayılan Türkçe. */
object I18n {
    private const val PREFS = "liliplayer"
    private const val KEY = "lang"

    var lang by mutableStateOf(Lang.TR)
        private set

    fun load(context: Context) {
        lang = Lang.from(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
    }

    fun set(context: Context, value: Lang) {
        lang = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, value.code).apply()
    }

    /** Ekranda veya Toast/iletişim kutusunda gösterilecek metni seçili dile çevirir. */
    fun tr(text: String): String = Translations.translate(text, lang)
}

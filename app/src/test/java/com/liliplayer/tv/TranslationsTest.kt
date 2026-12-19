package com.liliplayer.tv

import com.liliplayer.tv.ui.i18n.Lang
import com.liliplayer.tv.ui.i18n.Translations
import org.junit.Assert.assertEquals
import org.junit.Test

class TranslationsTest {
    private fun en(s: String) = Translations.translate(s, Lang.EN)

    @Test
    fun turkishIsUntouched() {
        assertEquals("Son Eklenen Filmler", Translations.translate("Son Eklenen Filmler", Lang.TR))
    }

    @Test
    fun exactAndDecoratedStrings() {
        assertEquals("Recently Added Movies", en("Son Eklenen Filmler"))
        assertEquals("▶  Resume", en("▶  Devam Et"))
        assertEquals("✓  In Favorites", en("✓  Favorilerde"))
        assertEquals("+  Add to Favorites", en("+  Favorilere Ekle"))
        assertEquals("✕ HIDDEN   Action", en("✕ GİZLİ   Action"))
    }

    @Test
    fun patterns() {
        assertEquals("Season 2", en("Sezon 2"))
        assertEquals("Season 2 • Episode 5", en("Sezon 2 • Bölüm 5"))
        assertEquals("S1 E4", en("S1 B4"))
        assertEquals("▶  Resume S1 E4", en("▶  Devam Et S1 B4"))
        assertEquals("Track 3", en("Parça 3"))
        assertEquals("Downloading… 42%", en("İndiriliyor… %42"))
        assertEquals("Version 0.9.0  •  up to date", en("Sürüm 0.9.0  •  güncel"))
        assertEquals("Update available: 0.9.0  •  Update", en("Güncelleme mevcut: 0.9.0  •  Güncelle"))
        assertEquals("120 channels, 30 movies, 4 series", en("120 kanal, 30 film, 4 dizi"))
        assertEquals("Reconnecting (2/5)", en("Yeniden bağlanılıyor (2/5)"))
        assertEquals("+30 s", en("+30 sn"))
        assertEquals("-1 min 30 s", en("-1 dk 30 sn"))
        assertEquals("+2 min", en("+2 dk"))
        assertEquals("Playback speed  1.5x", en("Oynatma hızı  1.5x"))
        assertEquals("Version 0.9.0 is available. Update now?", en("Yeni sürüm 0.9.0 var. Şimdi güncellensin mi?"))
    }

    @Test
    fun multilineAndUnknown() {
        assertEquals("New version available: 0.9.0\nBug fixes", en("Yeni sürüm var: 0.9.0\nBug fixes"))
        assertEquals("Breaking Bad", en("Breaking Bad"))
        assertEquals("", en(""))
    }
}

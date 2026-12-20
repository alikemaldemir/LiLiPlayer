package com.liliplayer.tv.ui.i18n

import java.util.Locale

enum class Lang(val code: String, val label: String) {
    TR("tr", "Türkçe"),
    EN("en", "English");

    val locale: Locale get() = if (this == TR) Locale("tr", "TR") else Locale.ENGLISH

    companion object {
        fun from(code: String?) = values().firstOrNull { it.code == code } ?: TR
    }
}

/**
 * Uygulama metinleri Türkçe yazılıdır; İngilizce seçilince buradaki sözlük ve kurallarla çevrilir.
 * Sözlükte olmayan metin (içerik adları, sunucu adresleri vb.) olduğu gibi gösterilir.
 * Saf Kotlin: Android'e bağlı değildir, birim testle denetlenir.
 */
object Translations {
    fun translate(text: String, lang: Lang): String {
        if (lang == Lang.TR || text.isBlank()) return text
        return en(text)
    }

    // Satır başındaki süs karakterleri (▶ ✓ ✕ ★ + boşluk) ve sondaki boşluklar korunur, ortası çevrilir.
    private val DECOR = Regex("^([▶✓✕★+•\\s]*)(.*?)(\\s*)$", RegexOption.DOT_MATCHES_ALL)

    private fun en(text: String): String {
        EN[text]?.let { return it }
        text.lines().let { lines ->
            if (lines.size > 1) return lines.joinToString("\n") { en(it) }
        }
        val d = DECOR.matchEntire(text)
        if (d != null && (d.groupValues[1].isNotEmpty() || d.groupValues[3].isNotEmpty())) {
            val core = d.groupValues[2]
            if (core.isNotEmpty() && core != text) {
                val done = en(core)
                if (done != core) return d.groupValues[1] + done + d.groupValues[3]
            }
        }
        for ((re, build) in RULES) {
            val m = re.matchEntire(text) ?: continue
            return build(m)
        }
        return text
    }

    private val RULES: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        Regex("""(.+) S(\d+) B(\d+)""") to { m -> en(m.groupValues[1]) + " S${m.groupValues[2]} E${m.groupValues[3]}" },
        Regex("""S(\d+) B(\d+)""") to { m -> "S${m.groupValues[1]} E${m.groupValues[2]}" },
        Regex("""Sezon (\d+) • Bölüm (\d+)""") to { m -> "Season ${m.groupValues[1]} • Episode ${m.groupValues[2]}" },
        Regex("""✕ GİZLİ(\s+)(.*)""") to { m -> "✕ HIDDEN" + m.groupValues[1] + m.groupValues[2] },
        Regex("""✓ Görünür(\s+)(.*)""") to { m -> "✓ Visible" + m.groupValues[1] + m.groupValues[2] },
        Regex("""Sezon (\d+)""") to { m -> "Season ${m.groupValues[1]}" },
        Regex("""Parça (\d+)""") to { m -> "Track ${m.groupValues[1]}" },
        Regex("""Göster: (.+)""") to { m -> "Show: ${m.groupValues[1]}" },
        Regex("""(.+) listesi henüz boş\.""") to { m -> "${en(m.groupValues[1])} list is empty." },
        Regex("""Yeni sürüm (\S+) var\. Şimdi güncellensin mi\?""") to { m -> "Version ${m.groupValues[1]} is available. Update now?" },
        Regex("""Güncelleme mevcut: (\S+)\s+•\s+Güncelle""") to { m -> "Update available: ${m.groupValues[1]}  •  Update" },
        Regex("""İndiriliyor… %(\d+)""") to { m -> "Downloading… ${m.groupValues[1]}%" },
        Regex("""Sürüm (\S+)\s+•\s+güncel""") to { m -> "Version ${m.groupValues[1]}  •  up to date" },
        Regex("""Sürüm (\S+)""") to { m -> "Version ${m.groupValues[1]}" },
        Regex("""Yeni sürüm var: (.+)""", RegexOption.DOT_MATCHES_ALL) to { m -> "New version available: ${m.groupValues[1]}" },
        Regex("""Bağlı\s+•\s+son eşitleme: (.+)""") to { m -> "Connected  •  last sync: ${m.groupValues[1]}" },
        Regex("""Yeniden bağlanılıyor \((\d+)/(\d+)\)""") to { m -> "Reconnecting (${m.groupValues[1]}/${m.groupValues[2]})" },
        Regex("""Yayın açılamadı \((.+)\)\. Tekrar denemek için OK'a basın veya ekrana dokunun\.""") to { m ->
            "Could not open the stream (${m.groupValues[1]}). Press OK or tap the screen to try again."
        },
        Regex("""Oynatma hızı\s+(.+)""") to { m ->
            val v = m.groupValues[1]
            "Playback speed  " + if (v == "Normal") "Normal" else v
        },
        Regex("""(\d+) kanal, (\d+) film, (\d+) dizi""") to { m ->
            "${m.groupValues[1]} channels, ${m.groupValues[2]} movies, ${m.groupValues[3]} series"
        },
        Regex("""Telefon veya bilgisayardan (\S+) adresini açın, bu numarayı ve IPTV bilgilerinizi girin\. Liste birkaç dakika içinde buraya gelir\.""") to { m ->
            "On your phone or computer open ${m.groupValues[1]}, enter this number and your IPTV details. The list arrives here within a few minutes."
        },
        Regex("""([+-]?)(\d+) sn""") to { m -> "${m.groupValues[1]}${m.groupValues[2]} s" },
        Regex("""([+-]?)(\d+) dk (\d+) sn""") to { m -> "${m.groupValues[1]}${m.groupValues[2]} min ${m.groupValues[3]} s" },
        Regex("""([+-]?)(\d+) dk""") to { m -> "${m.groupValues[1]}${m.groupValues[2]} min" },
        Regex("""([+-])(\d+) sn""") to { m -> "${m.groupValues[1]}${m.groupValues[2]} s" },
    )

    val EN: Map<String, String> = mapOf(
        // Genel
        "Tamam" to "OK", "Vazgeç" to "Cancel", "Kapat" to "Close", "Tekrar Dene" to "Try Again",
        "Yükleniyor…" to "Loading…", "İçerik yükleniyor…" to "Loading content…", "Bağlanıyor…" to "Connecting…",
        "Çıkış" to "Exit", "Sil" to "Delete", "Kes" to "Disconnect", "Temizle" to "Clear", "Güncelle" to "Update",
        "Canlı" to "Live", "CANLI" to "LIVE",
        // Gezinti
        "Ana Sayfa" to "Home", "Canlı TV" to "Live TV", "Filmler" to "Movies", "Diziler" to "Series",
        "Favoriler" to "Favorites", "Son İzlenenler" to "Recently Watched", "Arama" to "Search", "Ayarlar" to "Settings",
        "Tümü" to "All", "Son Eklenenler" to "Recently Added",
        // Ana sayfa
        "İzlemeye Devam Et" to "Continue Watching", "Son Eklenen Filmler" to "Recently Added Movies",
        "Son Eklenen Diziler" to "Recently Added Series", "Popüler Diziler" to "Popular Series",
        "Son İzlenen Kanallar" to "Recently Watched Channels", "Favorilerim" to "My Favorites", "ÖNE ÇIKAN" to "FEATURED",
        "Favorilerde" to "In Favorites", "Favorilere Ekle" to "Add to Favorites",
        // Detay
        "Açıklama bulunmuyor." to "No description available.", "Devam Et" to "Resume", "Oynat" to "Play",
        "Bölüm yok" to "No episodes", "Baştan İzle" to "Watch from Start",
        // Göz atma
        "Bu profilde içerik yok." to "This profile has no content.",
        "Bu bölümde favori yok. Bir içeriğe uzun basarak veya detay sayfasından favori ekleyin." to
            "No favorites here. Long-press an item or use its detail page to add one.",
        "Bu bölümde henüz içerik yok." to "There is no content in this section yet.",
        "Son İzlenenleri Temizle" to "Clear Recently Watched", "Kanal, film veya dizi ara" to "Search channels, movies or series",
        "En az 2 harf yazın." to "Type at least 2 letters.", "Sonuç bulunamadı." to "No results found.",
        // Canlı TV
        "Bu profilde canlı kanal yok." to "This profile has no live channels.", "Kanal ara" to "Search channel",
        "Favorilerden çıkar" to "Remove from favorites", "Favorilere ekle" to "Add to favorites", "Kanalı gizle" to "Hide channel",
        "OK: izle  •  OK basılı tut: favori / gizle" to "OK: watch  •  Hold OK: favorite / hide",
        "Yayın akışı bilgisi yok." to "No program guide available.",
        "OK: önizleme  •  tekrar OK: tam ekran  •  OK basılı tut: favori / gizle" to
            "OK: preview  •  OK again: full screen  •  Hold OK: favorite / hide",
        "Önizleme için bir kanala OK'a basın" to "Press OK on a channel to preview it",
        "Önizleme açılamadı. Tam ekran için tekrar OK'a basın." to "Preview could not open. Press OK again for full screen.",
        // Kabuk
        "LiLiPlayer'dan çıkılsın mı?" to "Exit LiLiPlayer?", "Çıkmak için tekrar Geri'ye basın" to "Press Back again to exit",
        "İzleme geçmişi silinsin mi?" to "Clear watch history?",
        // Karşılama / Cloud
        "LiLiPlayer'a hoş geldiniz" to "Welcome to LiLiPlayer", "Cihaz numaranız" to "Your device number",
        "1. Telefon veya bilgisayarda şu adresi açın:" to "1. On your phone or computer open this address:",
        "2. Bu numarayı ve IPTV bilgilerinizi (Xtream veya M3U) girin." to "2. Enter this number and your IPTV details (Xtream or M3U).",
        "3. Liste birkaç saniye içinde buraya gelir ve ana sayfa açılır." to "3. The list arrives here within seconds and the home page opens.",
        "Uyarı: Bu cihazda numara kalıcı üretilemedi. Uygulama silinip kurulursa numara değişir." to
            "Warning: a permanent number could not be generated on this device. If the app is uninstalled and reinstalled, the number changes.",
        "Şimdi Kontrol Et" to "Check Now", "Sunucuya bağlanılamadı." to "Could not connect to the server.",
        "Bu cihazda tarayıcı yok. Adresi telefonunuzda veya bilgisayarınızda açın." to
            "There is no browser on this device. Open the address on your phone or computer.",
        "Sunucuya bağlanılamadı. Adresi ve internet bağlantısını kontrol edin." to
            "Could not connect to the server. Check the address and your internet connection.",
        "Liste bu cihazın belleği için çok büyük." to "The list is too large for this device's memory.",
        // Ayarlar
        "Dil" to "Language", "IPTV Listesi" to "IPTV List", "Listeyi Yenile" to "Refresh List",
        "Ebeveyn ve İçerik Ayarları" to "Parental and Content Settings", "Kategori / Kanal Gizle" to "Hide Categories / Channels",
        "PIN Belirle" to "Set PIN", "PIN Değiştir" to "Change PIN", "PIN Kaldır" to "Remove PIN",
        "Ebeveyn PIN'i" to "Parental PIN", "PIN yanlış" to "Wrong PIN", "Yeni 4 haneli PIN" to "New 4-digit PIN",
        "PIN 4 rakam olmalı" to "PIN must be 4 digits",
        "LiLiPlayer Cloud" to "LiLiPlayer Cloud",
        "Bağlı değil. İsteğe bağlıdır; Cloud olmadan da profil ekleyebilirsiniz." to
            "Not connected. This is optional; you can also add profiles without Cloud.",
        "Bağlı  •  eşitleniyor…" to "Connected  •  syncing…", "Bağlı  •  henüz eşitlenmedi" to "Connected  •  not synced yet",
        "Şimdi Eşitle" to "Sync Now", "Bağlantıyı Kes" to "Disconnect", "Buluta Bağlan" to "Connect to Cloud",
        "Buluttan bağlantı kesilsin mi? Sunucudaki liste silinir." to "Disconnect from the cloud? The list on the server will be deleted.",
        "Uygulama Güncellemesi" to "App Update", "Denetleniyor…" to "Checking…", "Güncellemeleri Denetle" to "Check for Updates",
        "Kurulum izni gerekli. Açılan ayarda LiLiPlayer için izni açıp geri dönün, sonra tekrar \"Güncelle\"ye basın." to
            "Install permission is required. Allow it for LiLiPlayer in the settings that open, come back, then press \"Update\" again.",
        "Kurulum ekranı açıldı. \"Kur\"a basın." to "The installer opened. Press \"Install\".",
        "Profiller" to "Profiles", "Siteden yönetilir" to "Managed from the site",
        "Bu liste siteden yönetilir. Kaldırmak için sitede \"Listeyi TV'den kaldır\"a basın veya bağlantıyı kesin." to
            "This list is managed from the site. To remove it, press \"Remove list from TV\" on the site or disconnect.",
        "Silmek için tekrar bas" to "Press again to delete",
        "Henüz liste yok. Cloud numaranızla siteden ekleyin." to "No list yet. Add one from the site using your Cloud number.",
        "Son Hata Raporunu Göster" to "Show Last Crash Report",
        "LiLiPlayer  •  Developer: Ali Kemal Demir" to "LiLiPlayer  •  Developer: Ali Kemal Demir",
        "Yalnızca erişim hakkınız olan yayınları ekleyin. LiLiPlayer içerik sağlamaz." to
            "Add only streams you have the right to access. LiLiPlayer provides no content.",
        "Canlı TV Kategorileri" to "Live TV Categories", "Film Kategorileri" to "Movie Categories", "Dizi Kategorileri" to "Series Categories",
        "OK ile gizle veya göster." to "Press OK to hide or show.", "Gizlenen Kanallar" to "Hidden Channels",
        "✕ GİZLİ" to "✕ HIDDEN", "✓ Görünür" to "✓ Visible", "GİZLİ" to "HIDDEN", "Görünür" to "Visible",
        // Oynatıcı
        "Ses Dili" to "Audio Language", "Ses Parçaları" to "Audio Tracks", "Altyazı Dili" to "Subtitle Language",
        "Bilgi" to "Info", "Oynatma Ayarları" to "Playback Settings", "Duraklat" to "Pause",
        "10 saniye geri" to "Back 10 seconds", "10 saniye ileri" to "Forward 10 seconds",
        "Sonraki Kanal" to "Next Channel", "Sonraki Bölüm" to "Next Episode", "Oynatma Hızı" to "Playback Speed",
        "Görüntü Boyutu" to "Picture Size", "Sonraki Bölüme Geç" to "Skip to Next Episode",
        "Sonraki Bölüme Geç  (OK)" to "Skip to Next Episode  (OK)",
        "Bu videoda seçenek bulunamadı." to "No options found for this video.",
        "Varsayılan ses" to "Default audio", "Altyazı kapalı" to "Subtitles off",
        "Bu parça desteklenmiyor, varsayılana dönüldü" to "This track is not supported; switched to default",
        "Bu parça desteklenmiyor" to "This track is not supported",
        // Güncelleme / Cloud hata mesajları
        "Güncelleme kurulamadı." to "The update could not be installed.",
        "İndirilen dosya geçerli bir uygulama değil." to "The downloaded file is not a valid app.",
        "İndirilen dosya bu uygulamaya ait değil." to "The downloaded file does not belong to this app.",
        "İndirilen sürüm mevcut sürümden yeni değil." to "The downloaded version is not newer than the current one.",
        "İndirilen dosya duyurulan sürümle uyuşmuyor." to "The downloaded file does not match the announced version.",
        "Yeni sürüm farklı bir imza anahtarıyla imzalı. Uygulamayı bir kez silip yeni sürümü elle kurun." to
            "The new version is signed with a different key. Uninstall the app once and install the new version manually.",
        "Bu cihazda kurulum ekranı açılamadı." to "The installer screen could not be opened on this device.",
        "Bu cihazda \"bilinmeyen kaynaklardan kurulum\" izni açılamadı. Ayarlar'dan elle izin verin." to
            "The \"install unknown apps\" permission screen could not be opened. Allow it manually in Settings.",
        "Güncelleme bilgisi geçersiz." to "The update information is invalid.",
        "İndirilen dosya doğrulanamadı." to "The downloaded file could not be verified.",
        "Güncelleme adresi geçersiz." to "The update address is invalid.",
        "Henüz yayınlanmış bir sürüm bulunamadı." to "No published release was found yet.",
        "Güncelleme sunucusu yanıt vermedi." to "The update server did not respond.",
        "Güncelleme dosyası çok büyük." to "The update file is too large.",
        "Sunucuya ulaşılamadı. İnternet bağlantısını kontrol edin." to "Could not reach the server. Check your internet connection.",
        "Sunucu şu an yanıt vermiyor. Daha sonra tekrar denenecek." to "The server is not responding. It will be retried later.",
        "Çok sık denendi. Biraz sonra tekrar deneyin." to "Too many attempts. Try again in a moment.",
        "Bu cihaz sunucuda kayıtlı değil." to "This device is not registered on the server.",
        "Sunucudan beklenmeyen bir cevap geldi." to "The server sent an unexpected response.",
        "Siteden liste kaldırıldı. Bulut profili silindi." to "The list was removed from the site. The cloud profile was deleted.",
        "Siteden gelen liste eksik veya geçersiz; kaydedilmedi." to "The list from the site is incomplete or invalid; it was not saved.",
        "Bu cihazın bulut kaydı kaldırılmış; bağlantı kesildi. Liste cihazda yerel olarak kaldı." to
            "This device's cloud record was removed; disconnected. The list stays on the device locally.",
        "Bağlantı kesildi. Liste cihazda yerel olarak kaldı." to "Disconnected. The list stays on the device locally.",
        "Bağlantı kesildi ama sunucudaki kayıt silinemedi (internet yok). Liste cihazda yerel olarak kaldı." to
            "Disconnected, but the record on the server could not be deleted (no internet). The list stays on the device locally.",
    )
}

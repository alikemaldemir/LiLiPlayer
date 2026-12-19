# Güvenlik tasarımı

Durum işaretleri: ✅ uygulandı ve yerelde test edildi · ⏳ sonraki aşamada. Testler `backend/test/open.test.mjs` içindedir (yerel Worker + D1). Canlı Cloudflare ortamında henüz bağımsız bir güvenlik incelemesi yapılmadı (Aşama 8).

## Cihaz numarası (hesapsız, herkese açık kullanım)
- ✅ Hesap yoktur. Her TV'nin tek bir numarası vardır: 48 bit, `ANDROID_ID`'den HMAC-SHA256 ile türetilir (ANDROID_ID kullanılamazsa rastgele üretilir). Numara tahmin edilemez; Android 8+ üzerinde `ANDROID_ID` imza anahtarına özeldir, başka uygulamalar aynı değeri göremez.
- ✅ Numara **bir yetki anahtarıdır**: bilen kişi o TV'nin listesini siteden değiştirebilir ve TV adına profili sunucudan okuyabilir. Bu yüzden numara yalnızca TV ekranında (Ayarlar) görünür, sunucuda düz metin saklanmaz, yönetici listesinde gösterilmez.
- ✅ Veritabanında numara değil, `SERVER_SECRET` ile alınmış HMAC özeti durur (veritabanı sızsa numaralar çıkmaz).
- ✅ Bilinmeyen numara denemeleri (site: IP başına 15 dk'da 10, TV uçları: 30) sınırlanır; dolunca geçerli numara da o IP için reddedilir. 48 bitlik uzayda çevrimiçi tahmin pratik değildir. Kayıt: IP başına saatte 60; yazma: saatte 60.
- ✅ Site profilin kullanıcı adını/şifresini hiçbir zaman geri göstermez; yalnızca ad, tip ve sunucu adı.
- ✅ Kayıtsız numaraya site yazamaz: önce TV kendini kaydeder (sunucuda rastgele kayıt açılamaz). Kayıt sayısı 20 000 ile, profil almamış 60 günlük kayıtlar temizlikle sınırlıdır.
- **Sınırlar:** (1) Numarayı gören biri (ör. ekran fotoğrafı) o TV'ye liste gönderebilir; "numarayı yenile" bilerek yoktur. (2) Cihaz sıfırlanırsa/imza anahtarı değişirse numara değişir. (3) Site sahibi `DATA_KEY` ile profilleri teknik olarak çözebilir; kullanıcıya siteden bildirilir. (4) Aynı ağdaki (CGNAT) çok kullanıcı IP sınırlarını paylaşır.

## Yönetici anahtarı ve panel oturumu
- ✅ Rastgele anahtar (en az 32 karakter zorunlu, önerilen 48 hex), yalnızca Workers Secret. Sabit zamanlı karşılaştırma.
- ✅ Yanlış girişler IP başına 15 dakikada 5 ile sınırlı. Limit doluyken doğru anahtar da o IP için geçici reddedilir.
- ✅ Doğru girişte 8 saat geçerli, imzalı oturum tokenı verilir; sahte, bozulmuş ve süresi dolmuş tokenlar reddedilir (testli). Oturum veritabanına yazılmaz.
- ✅ Gizli anahtarlar eksik/kısa ise sunucu hata verir ve çalışmaz.
- Anahtarı kaybederseniz yenisi üretilip secret güncellenir; eski oturumlar geçersiz olur.
- Anahtarı parola yöneticisinde saklayın, kimseyle ve sohbette paylaşmayın.

## Oturum tokenları
- ✅ Yalnızca yönetici oturumu vardır; 8 saatle sınırlıdır. Tümünü iptal etmek için `SERVER_SECRET` değiştirilir. (`SERVER_SECRET` değişirse cihaz numaralarının özetleri de değişir: tüm TV'ler yeniden bağlanmalıdır.)

## IPTV bilgileri
- ✅ Adres, kullanıcı adı ve şifre tek blokta **AES-256-GCM** ile şifrelenir; kayıt başına yeni rastgele 96 bit IV. Anahtar, `DATA_KEY` secret'ından HKDF-SHA256 ile türetilir.
- ✅ Şifreli veri cihazın kayıt özetine, tipine ve anahtar sürümüne **bağlanır** (AAD). Veritabanında bozulan, başka kayda kopyalanan veya tipi değiştirilen veri çözülmez (testle doğrulandı; bağlamı bilerek bozunca test düştü).
- ✅ Veritabanı dökümünde adres, kullanıcı adı veya şifre düz metin olarak bulunmaz (testli). `DATA_KEY` yalnızca Workers Secret'tır; depoda, panelde veya APK'da yoktur.
- ✅ Gizli değerler hiçbir cevapta panele dönmez: site ve yönetici listesi yalnızca ad, tip ve sunucu adı (yönetici: hiçbiri) verir; düzenlemede gizli blok bütün olarak yeniden girilir. Parola kırpılmaz/değiştirilmez.
- ✅ Gizli değerler loglara yazılmaz (yerel sunucu logu, test sırasında taranarak doğrulandı: 0 eşleşme). Hata cevapları şifreleme ayrıntısı vermez.
- ✅ Cihaz yalnızca **kendi** profilini alabilir; yönetici oturumu cihaz uç noktasında, cihaz numarası yönetici uç noktasında geçmez (testli).
- ✅ Sunucu IPTV adreslerine bağlanmaz (SSRF yüzeyi yoktur). Adresler yalnızca http/https olarak doğrulanır.
- ✅ `DATA_KEY` tanımlı değilse yalnızca profil uç noktaları hata verir; giriş ve cihaz yönetimi çalışır.
- **Sınırlar:** (1) `DATA_KEY` kaybolur veya değişirse mevcut profiller çözülemez; panelde "okunamıyor" görünür ve profiller yeniden girilmelidir. (2) Anahtar sürümü alanı vardır ama anahtar değişimi (eski+yeni anahtarla geçiş) henüz uygulanmadı. (3) Cihaz, profil bilgisini düz metin olarak alır (HTTPS üzerinden); Android uygulamasında bu bilgilerin saklanması Aşama 6'da ele alınacak.

## Güncelleme (⏳ Aşama 7)
- APK'nın SHA-256 değeri API'den gelir ve indirildikten sonra uygulama tarafında doğrulanır.
- Android, güncellemenin aynı imzayla yapılmasını zorunlu kılar.

## Depo hijyeni
- `.gitignore` gizli dosyaları dışarıda tutar (`.dev.vars`, `.env`, anahtar dosyaları).
- Hiçbir parola, token veya anahtar sohbet mesajıyla paylaşılmaz.

## Web sitesi
- ✅ Yönetici oturum tokenı yalnızca bellekte; çerez/localStorage/sessionStorage kullanılmaz (tarayıcı testiyle doğrulandı). Cihaz numarası ve şifre de saklanmaz; gönderimden sonra form temizlenir.
- ✅ Sıkı CSP derlemeyle üretilir: `default-src 'none'`, `script-src 'self'`, satır içi betik/stil yok, `connect-src` yalnızca kendi API adresi, `frame-ancestors 'none'`.
- ✅ Ek başlıklar: `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, HSTS, kamera/mikrofon/konum kapalı. Arama motorlarına kapalıdır (`noindex`).
- Sınır: yönetici oturumu 8 saat geçerlidir ve tek tek iptal edilemez.

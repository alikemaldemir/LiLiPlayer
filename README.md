# LiLiPlayer 0.4.0

Android TV ve Fire OS cihazları için IPTV oynatıcı. Xtream Codes ve M3U profilleri, Canlı TV, filmler, diziler, favoriler, geçmiş, arama ve Media3 oynatıcı içerir.

**Durum:** Veri ayrıştırıcıları (M3U, Xtream, XMLTV) derlenip test edildi. Android kodunun tamamı henüz derlenmedi ve cihazda denenmedi.

## Bilinmesi gerekenler
- Profil şifreleri cihazda şifrelenmeden saklanır.
- Çoğu IPTV sunucusu HTTP kullandığı için şifresiz trafiğe izin verilir.
- "Popüler" satırları sağlayıcının puanına göre sıralanır; M3U listelerinde puan olmadığından liste sırası kullanılır.
- Katalog her açılışta yeniden indirilir.
- APK, kişisel kurulum için debug imzalıdır. Mağazaya yüklemek için release imzası gerekir.

## Derleme
- Android Studio: klasörü aç, Gradle eşitlemesini bekle, Build > Build APK(s). JDK 17 veya üstü gerekir.
- Terminal: `./gradlew testDebugUnitTest assembleDebug`
- GitHub: klasörün içeriğini bir depoya yükle; Actions > "APK derle" çıktısından APK'yı indir.

APK yolu: `app/build/outputs/apk/debug/app-debug.apk`

## Fire TV'ye kurulum
1. Cihazda Geliştirici Seçenekleri > ADB hata ayıklamayı aç.
2. `adb connect CIHAZ_IP:5555`
3. `adb install -r app-debug.apk`

## Kumanda testi
- Açılışta odak "Oynat" butonunda olmalı.
- Sol: menü açılır ve seçili bölüme odaklanır. Sağ: içeriğe dönülür.
- Geri: içerik > menü > Ana Sayfa > çıkış.
- Menü tuşu: menü ile içerik arasında geçiş.
- Satırlar arasında dolaşınca her satır son seçili kartı hatırlamalı.

## Oynatıcı tuşları
- Canlı TV'de kontroller kapalıyken yukarı/aşağı: sonraki/önceki kanal.
- Menü: kontrolleri açar. Altyazı ve ses parçası kontrol çubuğundadır.
- Kanal listesinde OK basılı: favori ekle/çıkar.

## 0.4.0: oynatıcı
- Sol üstte içerik bilgisi (film: ad, yıl, kategori; dizi: ad, sezon/bölüm, bölüm adı). Kontroller açıkken, duraklatınca ve sararken görünür.
- Sarma: ileri/geri tuşuna art arda basışlar kısa aralıkta (0,7 sn) toplanır, tek seekTo yapılır. 1 basış 30 sn, 2: 45 sn, 3: 1 dk, 4: 80 sn, 5: 100 sn, 6 ve üstü: 2 dk. Ters yöne basınca bekleyen sarma iptal olur. Ekranda "+1 dk -> 12:34" gösterilir.
- Kontroller kapalıyken: sol/sağ sarar, OK menüyü açar, canlı yayında yukarı/aşağı kanal değiştirir. Menü tuşu kontrolleri açıp kapatır. Kumandada FF/REW tuşları da çalışır.
- Alt menü: Oynat/Duraklat, Geri/İleri Sar, Ses Dili, Altyazı Dili, Altyazıyı Kapat, Ses Parçaları, Oynatma Ayarları (hız), Sonraki Bölüm/Kanal. Yalnızca videoda bulunan ve cihazın oynatabildiği parçalar listelenir; seçimde video yeniden yüklenmez.
- Telefon: ekrana dokununca kontroller, çift dokunuşla sol/sağ yarıdan 30 sn sarma, çubuğa dokunarak konum seçme. Oynatıcı dikey ve yatay döner.
- Son İzlenenler: dizi başına tek kayıt (son izlenen bölüm). Veritabanı sürüm 2'ye geçer; eski bölüm kayıtları dizi kaydına dönüştürülür, favoriler korunur.

## 0.6.0: LiLiPlayer Cloud (isteğe bağlı, hesapsız)
- Ayarlar > LiLiPlayer Cloud > "Buluta Bağlan": TV kendini kaydeder ve **cihaz numarasını** gösterir (örn. `A4:3F:91:0C:7E:2B`). Kullanıcı siteyi açıp (`CloudConfig.PANEL_URL`) numarayı ve kendi Xtream/M3U bilgisini girer; liste 10 dk içinde (veya "Şimdi Eşitle" ile) TV'ye gelir ve otomatik açılır. Yönetici anahtarı gerekmez.
- Numara `ANDROID_ID`'den türetilir: güncellemede ve sil-kur'da değişmez. Fabrika ayarında veya imza anahtarı değişirse (Aşama 7'de debug'dan gerçek anahtara geçişte bir kez) değişir. ANDROID_ID kullanılamayan cihazda rastgele üretilir ve ayarlarda uyarı çıkar.
- Bulut kullanılmazsa uygulama eskisi gibi çalışır. Veritabanı sürüm 3 (profillere iki sütun).
- Bulut profili en fazla bir tanedir, listede `[Cloud]` ile işaretlenir, uygulamadan silinemez.
- Siteden liste kaldırılırsa cihazdaki bulut profili ve kütüphanesi silinir. Aynı numaraya yeni bilgi gönderilirse yerinde güncellenir (favoriler korunur).
- "Bağlantıyı Kes": sunucudaki kayıt ve liste silinir; profil cihazda yerel profil olarak KALIR (şifre cihazda durur, istenirse elle silinir). Yönetici kaydı silerse (401) aynı şekilde kesilir. Sonradan tekrar bağlanıp liste gönderilirse eski yerel kopya ile yeni bulut kopyası birlikte görünür.
- Numara bir yetki anahtarıdır; ekran fotoğrafını paylaşmayın. "Numarayı yenile" bilerek yoktur.
- Test: `CloudLogicTest.kt` (birim) ve `tools/cloud-e2e` (yerel Worker'a karşı uçtan uca). Android arayüzü ve Room derlemesi geliştirme ortamında derlenemedi; cihazda denenmeli.

## 0.7.0: arayüz güncellemesi
- **Kategori paneli (Filmler, Diziler, Canlı TV):** bir kategori seçilince panel kapanır ve odak içeriğe geçer. Kumandada sola gidince (veya soldaki ince şeride dokunup tıklayınca) panel yeniden açılır; seçili kategori görünür ve odaklı gelir. Boş kategoride panel açık kalır.
- **Açılış:** liste yokken "Profil ekle" yerine otomatik Cloud bağlantısı ve büyük cihaz numarası + tıklanabilir site adresi görünür. Siteden bilgi girilince (ilk 15 dakika 8 sn'de bir kontrol edilir) liste gelir ve ana sayfa açılır. Ayarlardaki elle Xtream/M3U ekleme kaldırıldı. Mevcut yerel profiller çalışmaya devam eder. Tarayıcısı olmayan TV'de adrese tıklamak "adresi telefonda açın" der.
- **Oynatıcı:** ilerleme çubuğu odaklanabilir; çubuktayken sol/sağ sarar (arka arkaya basış 30-45-60-80-100-120 sn birikir), OK duraklatır. Kontroller açılınca odak çubukta başlar. Alt paneldeki Oynat/Duraklat, Geri Sar, İleri Sar artık sembol; yanında Ses Dili, Altyazı Dili ve Sonraki Bölüm (canlıda Sonraki Kanal). Altyazıyı kapatma "Altyazı Dili" içinde. "Ses Parçaları" ve "Oynatma Ayarları" (hız) kaldırıldı.
- **Sonraki bölüm uyarısı:** yalnızca dizilerde, bölümün son 20 saniyesinde sağ altta "Sonraki Bölüme Geç" çıkar; OK veya dokunma sonraki bölüme geçirir.
- **Favoriler** kategorisi Filmler, Diziler ve Canlı TV içinde.
- Uzun kategori adları 3 satıra kadar alta kayar.
- Anasayfada "Popüler Filmler" yerine "Son Eklenen Diziler".
- Derlenmedi/cihazda denenmedi: Compose arayüzü bu ortamda derlenemedi. Saf mantık (sonraki bölüm zamanlaması) birim testlidir.

## 0.8.0: uygulama içi güncelleme (Aşama 7)
Ayarlar > Uygulama Güncellemesi. Güncellemeler GitHub Releases'tan, SHA-256 ve imza kontrolüyle iner. Yayın adımları: `docs/RELEASING.md`.

## 0.8.1
Sonraki bölüm uyarısı son 45 sn; çubukta basılı tutma/sürükleme ile sarma; menü ve kategori panelinin odakla küçülmesi; aramanın anında açılması ve yazarken sonuçların güncellenmesi; ortalanmış ayarlar ve oynatıcı kontrolleri; şeffaf altyazı zemini.

## 0.8.2
Açılışta üstte "Güncelle" düğmesi; arama kutusu sayfada ve anlık sonuç; ayarlar ortada; menüden girince kategori paneli açık kalır; ana sayfa afişi hizalandı.

## 0.8.3
Yeni oynatıcı alt paneli (daire düğmeler, ses çubuğu, hız/bilgi/ekran boyutu). Sonraki bölüm uyarısı son 1,5 dakika.

## 0.8.4
TV afişi (geniş), ana sayfa açılış kayması düzeltmesi, alt panel ses çubuğu kaldırıldı (odak takılıyordu).

## 0.8.5
Cihaza göre başlatıcı girişi: TV afişi için `LauncherTv`, telefon için `LauncherPhone` (activity-alias, LauncherSwitch).

## 0.8.6
TV girişi (LauncherTv) varsayılan açık; ilk açılışa bağımlılık kalktı.

## 0.8.7
Ana sayfada 2 sn içinde iki kez Geri = doğrudan çıkış (onay penceresi yok).

## 0.8.8
Site adresi artık `/yukle` (ana sayfa tanıtım sitesi oldu).

## 0.8.9
Site adresi `https://liliplayer.com/yukle` oldu.

## 0.9.0
- Ana sayfada "Son Eklenen Filmler/Diziler" ve "Popüler Diziler" raflarında yetişkin kategorileri (XXX, Adult, Yetişkin, +18 vb.) gösterilmez. Kategoriler listede durur.
- Ayarlar ekranının en üstünde dil seçimi: Türkçe / English. Seçim hemen uygulanır ve hatırlanır.
- Site adresi artık `https://liliplayer.com/upload` (eski `/yukle` yönlendirilir).

## 0.9.1
- Canlı TV: bir kanala OK basınca sağda küçük canlı önizleme açılır, ikinci OK tam ekran oynatıcıyı açar. Geri tuşu önce önizlemeyi kapatır. Dikey telefonda eski davranış (OK doğrudan tam ekran) korunur.

## 0.9.2
- Canlı TV: önizlemede ikinci OK tam ekrana kesintisiz geçer; aynı oynatıcı devredilir, kanal yeniden açılmaz (takılma/dönme yok).

# Mimari

## Genel akış
```text
 [Web paneli]  ---- HTTPS ---->  [Worker API]  ---- bağlama ---->  [D1 veritabanı]
 (Workers, React)   Bearer token    (TypeScript)                      (SQLite)
                                     ^   |
 [LiLiPlayer TV/Telefon] -- HTTPS ---+   +--> [GitHub Releases] (APK dosyaları)
   cihaz tokenı
```
- **Web paneli** statik dosyalardır (Cloudflare Workers statik varlıklar; ücretsiz). Veri tutmaz, her şeyi API'den ister.
- **API** (Worker) tüm yetki, doğrulama, şifreleme ve hız sınırlamasını yapar.
- **D1** yalnızca API tarafından erişilir; tarayıcıdan veya uygulamadan doğrudan ulaşılamaz.
- **APK dosyaları** GitHub Releases'te durur. API yalnızca "en güncel sürüm hangisi, SHA-256 nedir" bilgisini verir.

## Adresler (özel alan adı yok)
| Parça | Adres biçimi |
|---|---|
| Web paneli | `https://liliplayer-panel.<hesap>.workers.dev` |
| API | `https://<worker-adı>.<hesap-alt-alanı>.workers.dev` |

`liliplayer-cloud` adı doluysa Cloudflare bunu oluştururken söyler; o zaman `liliplayer-cloud-<birkaç harf>` gibi bir ad seçeriz. Web paneli ve API farklı adreslerde olduğu için API'de CORS yapılandırılır.

## Cihaz eşleştirme akışı (Aşama 3)
1. TV uygulaması `POST /api/pairing/create` çağırır. Cevap: 6 haneli **kod** (ekranda gösterilir) ve uzun, rastgele bir **yoklama anahtarı** (ekranda gösterilmez; yalnızca uygulama bilir).
2. Siz web panelinde yönetici anahtarınızla giriş yapar ve kodu girersiniz: `POST /api/pairing/verify`.
3. TV, yoklama anahtarıyla `GET /api/device/status` çağırarak durumu sorar.
4. Eşleşme tamamlanınca API cihaza **bir kez** gösterilen, uzun ömürlü **cihaz tokenı** verir. Veritabanında tokenın yalnızca SHA-256 özeti durur.
5. Cihaz silinirse token satırı da silinir; eski token hemen geçersiz olur.

Neden iki parça (kod + yoklama anahtarı)? 6 haneli kod tek başına tahmin edilebilir bir alandır; bu yüzden TV'nin durumunu sorması için kodun kendisi değil, tahmin edilemeyen ayrı bir anahtar kullanılır.

## IPTV bilgileri (Aşama 5)
- Web panelinden girilen sunucu, kullanıcı adı, şifre ve M3U adresi **sunucuda** AES-GCM (256 bit, her kayıt için rastgele IV) ile şifrelenip D1'e yazılır.
- Anahtar yalnızca Cloudflare Workers Secret olarak durur. Web paneline, APK'ya ve depoya girmez.
- Cihaz bağlantı bilgilerini HTTPS üzerinden çözülmüş olarak alır (uygulamanın oynatabilmesi için gereklidir). Bu yüzden bilgiler yalnızca o cihazın tokenıyla verilir ve hiçbir zaman loglanmaz.

## Veritabanı tabloları (Aşama 2'de ayrıntılanacak)
| Tablo | Amaç |
|---|---|
| `devices` | Eşleşmiş/eşleşmekte olan cihazlar, cihaz token özeti |
| `pairing_codes` | Tek kullanımlık, süreli eşleştirme kodları (özet olarak) |
| `iptv_profiles` | Şifreli IPTV bağlantıları |
| `device_profiles` | Hangi cihazda hangi profil etkin (cihaz başına bir tane) |
| `update_versions` | Yayınlanan APK sürümleri |
| `rate_limits` | Başarısız deneme sayaçları |

Hesap sistemi olmadığı için `users` tablosu yoktur; her şey tek bir sahibe (size) aittir.

## Ücretsiz plan limitleri ve tasarıma etkisi
Kaynaklar: Cloudflare belgeleri (Aralık 2026'da okundu).

| Kaynak | Ücretsiz limit | Tasarıma etkisi |
|---|---|---|
| Workers istekleri | günde 100.000 | Cihazlar sürekli yoklama yapmaz: açılışta ve seyrek aralıklarla (örn. 15 dk) kontrol eder. Eşleştirme yoklaması yalnızca kod ekrandayken (en çok 10 dk). |
| Workers CPU süresi | istek başına 10 ms | Parola özetleme gibi ağır işlemler yapılmaz (hesap sistemi yok). |
| Subrequest | istek başına 50 | Sorun değil. |
| D1 okuma | günde 5 milyon satır | Tüm sorgularda indeks kullanılır; tam tablo taraması yapılmaz. |
| D1 yazma | günde 100.000 satır | Her isteğe yazma yapılmaz. Sayaçlar yalnızca başarısız denemelerde yazılır. |
| D1 depolama | 5 GB | Süresi dolan kodlar düzenli silinir. |

Limit aşılırsa istekler hata verir ve ertesi gün 00:00 UTC'de sıfırlanır; otomatik olarak ücretli plana geçilmez. 1 Eylül 2026'dan itibaren D1 limitleri ücretsiz planda fiilen uygulanıyor.

## Web paneli girişi (karar verildi: hesap yok, tek sahip)
- Panel yalnızca sahibi içindir. Girişte tek bir **yönetici anahtarı** sorulur; anahtar Cloudflare Workers Secret olarak durur, kaynak kodda ve depoda bulunmaz.
- Anahtar 256 bit rastgele olduğu için yavaş parola özetlemesi gerekmez; ücretsiz plandaki 10 ms CPU sınırı sorun olmaz.
- Doğru anahtar, kısa ömürlü imzalı bir oturum tokenı döndürür (veritabanına yazılmaz, günlük yazma bütçesini harcamaz). Yanlış denemeler sınırlanır.
- Web paneli ve API farklı alan adlarında (`liliplayer-panel` ve `liliplayer-api`, ikisi de `workers.dev` altında farklı alt alan adları) olduğundan çerez yerine `Authorization: Bearer` başlığı kullanılır; panelde sıkı bir içerik güvenlik politikası (CSP) uygulanır.
- Sonuç: bu sistem tek sahiplidir. Başkasına panel erişimi vermek, anahtarı vermek ve her şeyi görmesine izin vermek demektir. Birden çok kişiye ayrı ayrı hizmet verilecekse hesap sistemi sonradan eklenmelidir.

# Dağıtım: Aşama 2 (Worker + D1), Windows 10/11

Bu adımlar API'yi ve veritabanını Cloudflare'e yükler. Hepsi ücretsiz plandadır.
Parola, token veya anahtar girmeniz gerekmez. Wrangler'ın tarayıcıdan girişi (Aşama 1'de yaptınız) yeterlidir.

## Adım 1: Yeni dosyaları proje klasörüne alın
1. Size verdiğim yeni `LiLiPlayerCloud.zip` dosyasına sağ tıklayın > **Tümünü ayıkla**.
2. Hedef olarak `C:\Projeler` klasörünü seçin (içine `LiLiPlayerCloud` klasörü açılır).
3. "Dosyalar zaten var" sorulursa **Tüm dosyaları değiştir** deyin. Gizli `.git` klasörünüz zip'te olmadığı için bozulmaz.

## Adım 2: Bağımlılıkları kurun ve veritabanını oluşturun
PowerShell'de:
```powershell
cd C:\Projeler\LiLiPlayerCloud\backend
npm install
npx wrangler d1 create liliplayer-db
```
- `npm install` birkaç dakika sürebilir. Uyarı (`warn`) yazıları normaldir; `error` olmamalı.
- Komut bir **database_id** (örn. `1a2b3c4d-....`) yazdırır. Bunu kopyalayın.
- "Would you like Wrangler to add it on your behalf?" gibi bir soru gelirse **n** yazıp Enter'a basın (ayarı biz elle yapacağız).

Şimdi `wrangler.toml` dosyasını açın:
```powershell
notepad wrangler.toml
```
`database_id = "BURAYA-VERITABANI-KIMLIGI"` satırında tırnak içindeki yazıyı kopyaladığınız kimlikle değiştirin, kaydedip kapatın. (Veritabanı kimliği gizli değildir.)

## Adım 3: Tabloları oluşturun
```powershell
npm run db:migrate:remote
```
"continue?" sorusuna **y** yazın. Sonunda `0001_init.sql` yanında ✅ görmelisiniz. Kontrol:
```powershell
npx wrangler d1 execute liliplayer-db --remote --command "SELECT name FROM sqlite_master WHERE type='table' ORDER BY name"
```
Listede `devices`, `iptv_profiles`, `pairing_codes`, `device_profiles`, `update_versions`, `rate_limits` olmalı.

## Adım 4: API'yi yayınlayın
```powershell
npm run deploy
```
İlk seferde Wrangler şunu sorabilir:
- **workers.dev subdomain**: Bir ad seçin (örn. adınız veya `alikemal`). Bu ad API adresinizin parçası olur: `https://liliplayer-api.SEÇTİĞİNİZ-AD.workers.dev`. Küçük harf, rakam ve tire kullanın.

Bittiğinde ekranda API adresi yazar. Tarayıcıda şu adresi açın (kendi adresinizle):
```
https://liliplayer-api.SEÇTİĞİNİZ-AD.workers.dev/api/health
```
Şuna benzer bir cevap görmelisiniz:
```json
{"ok":true,"service":"liliplayer-api","database":"ok","time":"..."}
```
`"database":"ok"` yazması API'nin veritabanına bağlandığını gösterir.

## Adım 5: Değişiklikleri GitHub'a gönderin
```powershell
cd C:\Projeler\LiLiPlayerCloud
git add .
git commit -m "Aşama 2: Worker ve D1 şeması"
git push
```
`git status` çıktısında `node_modules` veya `.wrangler` görünmemeli (`.gitignore` bunları dışarıda tutar).

---
## Sorun giderme
| Hata | Çözüm |
|---|---|
| `You are not authenticated` / `Authentication error` | `npx wrangler login` komutunu tekrar çalıştırın |
| `Invalid database ID` / `BURAYA-VERITABANI-KIMLIGI` | Adım 2'deki `wrangler.toml` düzenlemesini yapmadınız |
| `npm.ps1 ... scripts is disabled` | `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` yazıp `Y` deyin |
| `/api/health` 503 ve `"database":"error"` döner | Adım 3'ü (migration) çalıştırdığınızdan ve doğru `database_id` yazdığınızdan emin olun |
| `liliplayer-db` zaten var | Kimliği görmek için `npx wrangler d1 list` çalıştırın |

## Ücretsiz plan notu
Sağlık adresini sık sık otomatik çağıran bir izleme aracı bağlamayın; günlük 100.000 istek limitine sayılır.

## Aşama 2 kontrol listesi
- [ ] `npm install` hatasız bitti
- [ ] `d1 create` kimlik verdi ve `wrangler.toml`'a yazıldı
- [ ] Migration ✅, tablolar listelendi
- [ ] `npm run deploy` bitti
- [ ] `/api/health` tarayıcıda `"ok":true` gösteriyor
- [ ] Değişiklikler GitHub'a gönderildi

Bitince bana API adresinizi (gizli değil) ve health çıktısını yazın.

---
# Aşama 3: Gizli anahtarlar ve eşleştirme API'si

Bu aşamada iki gizli anahtar tanımlanır. **Anahtarları bana veya başkasına yazmayın.** Hepsi kendi ekranınızda kalır.

| Anahtar | Ne işe yarar | Siz bilmeli misiniz? |
|---|---|---|
| `ADMIN_KEY` | Web paneline giriş anahtarınız | **Evet.** Parola yöneticinize kaydedin (kaybederseniz yenisini üretirsiniz) |
| `SERVER_SECRET` | Oturumları imzalar, kodları özetler | Hayır. Üretilir, yüklenir, unutulur |

## Adım 1: Yeni dosyaları alın ve yayınlayın
1. Yeni `LiLiPlayerCloud.zip` dosyasını `C:\Projeler` içine ayıklayın (dosyaları değiştirin).
2. PowerShell:
```powershell
cd C:\Projeler\LiLiPlayerCloud\backend
npm install
npm run deploy
```
Bu komut yeni API kodunu yayınlar. Henüz anahtarlar tanımlı değilken eşleştirme uç noktaları `500 server_misconfigured` döner; bu beklenen davranıştır.

## Adım 2: Yönetici anahtarını üretin ve yükleyin
Aşağıdaki bloğu PowerShell'e yapıştırın:
```powershell
$b = New-Object byte[] 24
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
$adminKey = ($b | ForEach-Object { $_.ToString("x2") }) -join ""
Set-Clipboard $adminKey
Write-Host "YÖNETİCİ ANAHTARINIZ: $adminKey"
```
1. Ekranda görünen 48 karakterlik anahtarı **hemen parola yöneticinize (veya güvenli bir yere) kaydedin.** Panele bununla gireceksiniz. Anahtar aynı zamanda panonuza (clipboard) kopyalandı.
2. Sonra:
```powershell
npx wrangler secret put ADMIN_KEY
```
3. "Enter a secret value" yazınca **sağ tıklayıp yapıştırın** (görünmez, normaldir) ve Enter'a basın. `Success` yazısını görmelisiniz.

## Adım 3: Sunucu sırrını üretin ve yükleyin
```powershell
$b = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
Set-Clipboard (($b | ForEach-Object { $_.ToString("x2") }) -join "")
npx wrangler secret put SERVER_SECRET
```
Yine sağ tıklayıp yapıştırın ve Enter'a basın. Bu değeri kaydetmenize gerek yok. Hemen ardından panonuzu başka bir şey kopyalayarak temizleyin.

## Adım 4: Canlı kontrol (Windows'ta denenmedi)
Kendi adresinizi yazarak çalıştırın. Bu, bir TV'yi taklit edip tüm akışı dener:
```powershell
$api = "https://liliplayer-api.SEÇTİĞİNİZ-AD.workers.dev"

# 1) Panel girişi (anahtarı yapıştırın)
$key = Read-Host "Yönetici anahtarı"
$login = Invoke-RestMethod -Method Post -Uri "$api/api/admin/login" -ContentType "application/json" -Body (@{ key = $key } | ConvertTo-Json)
$h = @{ Authorization = "Bearer $($login.token)" }

# 2) Sanal TV kod alır
$pair = Invoke-RestMethod -Method Post -Uri "$api/api/pairing/create" -ContentType "application/json" -Body (@{ deviceId = "deneme-cihaz-0001"; deviceName = "Deneme TV"; platform = "test" } | ConvertTo-Json)
$pair.code

# 3) Panel kodu onaylar
Invoke-RestMethod -Method Post -Uri "$api/api/pairing/verify" -Headers $h -ContentType "application/json" -Body (@{ code = $pair.code } | ConvertTo-Json)

# 4) Sanal TV durumu sorar: "paired" ve bir deviceToken gelmeli
$s = Invoke-RestMethod -Uri "$api/api/device/status" -Headers @{ "X-Pairing-Key" = $pair.pollKey }
$s.status

# 5) Listele, sonra deneme cihazını sil
Invoke-RestMethod -Uri "$api/api/devices" -Headers $h
Invoke-RestMethod -Method Delete -Uri "$api/api/devices/deneme-cihaz-0001" -Headers $h
```
Beklenen: adım 1'de hata yok, adım 2'de 6 haneli kod, adım 3'te `device` bilgisi, adım 4'te `paired`, adım 5'te cihaz listede görünür ve silme `ok` döner.

Yanlış anahtarla 5'ten fazla denerseniz 15 dakika boyunca engellenirsiniz; bu bir güvenlik özelliğidir, bekleyip tekrar deneyin.

## Adım 5: GitHub'a gönderin
```powershell
cd C:\Projeler\LiLiPlayerCloud
git add .
git commit -m "Aşama 3: yönetici girişi ve cihaz eşleştirme API'si"
git push
```
`git status` çıktısında `.dev.vars` görünmemeli.

## Aşama 3 sorun giderme
| Belirti | Çözüm |
|---|---|
| Her şey `500 server_misconfigured` | Adım 2 ve 3'teki iki anahtarı yüklediğinizden emin olun, ardından `npm run deploy` |
| Girişte hep `401` | Anahtarı başında/sonunda boşluk olmadan yapıştırdığınızdan emin olun. Emin değilseniz Adım 2'yi tekrarlayıp yeni anahtar üretin |
| `429` | Çok fazla yanlış deneme; `Retry-After` süresi kadar (en çok 15 dk) bekleyin |
| `npx wrangler secret put` giriş ister | `npx wrangler login` çalıştırın |

---
# Aşama 4: Web paneli

Panel, backend ile aynı `wrangler` aracıyla yayınlanır (Cloudflare Workers statik varlıklar, ücretsiz). Ek hesap, GitHub bağlantısı veya alan adı gerekmez. Bu aşamada yeni gizli anahtar yoktur.

Bu zip'te `backend/wrangler.toml` içinde **senin veritabanı kimliğin** ve panelin adresi hazır geliyor; zip'i ayıklayınca ayarın bozulmaz. Panel adresi: `https://liliplayer-panel.alikemaldemir0.workers.dev`.

## Adım 1: Yeni dosyaları alın
`LiLiPlayerCloud.zip` dosyasını `C:\Projeler` içine ayıklayıp dosyaları değiştirin.

## Adım 2: API'yi yeniden yayınlayın (panele CORS izni için)
```powershell
cd C:\Projeler\LiLiPlayerCloud\backend
npm run deploy
```
`Deployed liliplayer-api` yazmalı. Bu, paneli API'ye bağlanmaya yetkili yapar.

## Adım 3: Paneli yayınlayın
```powershell
cd C:\Projeler\LiLiPlayerCloud\web
npm install
npm run deploy
```
Birkaç dakika sürebilir. Sonunda şuna benzer bir adres yazar: `https://liliplayer-panel.alikemaldemir0.workers.dev`. Wrangler bir şey sorarsa varsayılan cevabı verin.

**Adres farklı çıkarsa** (ör. hesap adı farklıysa): o adresi `backend\wrangler.toml` içindeki `ALLOWED_ORIGINS` değerine virgülle ekleyip Adım 2'yi tekrarlayın.

## Adım 4: Panelde deneyin
1. Adresi tarayıcıda açın. **Giriş** ekranı görünmeli.
2. Yönetici anahtarınızı girin (Not Defteri'ndeki 48 karakter). Yanlış girerseniz "Anahtar yanlış." yazar; 5 hatadan sonra 15 dakika kilitlenirsiniz.
3. Panel açılınca "Yeni cihaz eşleştir" ve "Cihazlar" bölümlerini görmelisiniz.

TV uygulaması henüz bağlanmadığı için sanal bir TV ile deneyin. PowerShell'de (anahtar gerekmez):
```powershell
$api = "https://liliplayer-api.alikemaldemir0.workers.dev"
$pair = Invoke-RestMethod -Method Post -Uri "$api/api/pairing/create" -ContentType "application/json" -Body (@{ deviceId = "deneme-cihaz-0002"; deviceName = "Deneme TV"; platform = "test" } | ConvertTo-Json)
$pair.code
```
Çıkan 6 haneli kodu panele girip **Eşleştir**'e basın. "TV'nin bağlanması bekleniyor…" yazar. Sonra PowerShell'de sanal TV'nin yoklamasını yapın:
```powershell
(Invoke-RestMethod -Uri "$api/api/device/status" -Headers @{ "X-Pairing-Key" = $pair.pollKey }).status
```
`paired` yazmalı ve birkaç saniye içinde panelde "Deneme TV bağlandı." çıkıp cihaz listede görünmeli. Sonra panelden **Adı değiştir** ve **Sil** düğmelerini deneyin.

Gerçek TV uygulaması eşleştirmeyi Aşama 6'da yapacak; orada bu yoklamayı uygulama kendisi yapar.

## Adım 5: GitHub'a gönderin
```powershell
cd C:\Projeler\LiLiPlayerCloud
git add .
git status
```
Listede `.dev.vars`, `node_modules` ve `dist` **görünmemeli**. Temizse:
```powershell
git commit -m "Aşama 4: web paneli"
git push
```

## Aşama 4 sorun giderme
| Belirti | Çözüm |
|---|---|
| Girişte "Sunucuya ulaşılamadı" | Panelin adresi `ALLOWED_ORIGINS` içinde değil ya da API'yi yeniden yayınlamadınız. Adres bire bir aynı olmalı (sonunda `/` olmadan, `https://` ile) ve Adım 2 yapılmalı |
| Giriş ekranı açılıyor ama giriş "Anahtar yanlış" | Anahtarı başında/sonunda boşluk olmadan yapıştırın. Hatalı deneme hakkınız 15 dakikada 5 |
| `npm run deploy` "VITE_API_URL geçerli bir adres olmalı" diyor | `web\.env.production` dosyası eksik. İçinde `VITE_API_URL=https://liliplayer-api.alikemaldemir0.workers.dev` satırı olmalı |
| Sayfa boş/beyaz | Tarayıcıda F12 > Konsol'u açıp hata metnini yazın |
| Cihaz onaydan sonra listede görünmüyor | Normal: cihaz, TV bağlandıktan sonra listelenir. Panel 30 saniye bekler, sonra "Yenile" ile kontrol edin |

---
# Aşama 5: IPTV profilleri (şifreli saklama)

Bu aşamada **üçüncü bir gizli anahtar** tanımlanır: `DATA_KEY`. IPTV adreslerini, kullanıcı adlarını ve şifrelerini sunucuda şifreleyen anahtardır. **Anahtarı bana veya başkasına yazmayın.**

> **ÖNEMLİ:** `DATA_KEY`'i kaybeder veya değiştirirseniz kayıtlı profiller **bir daha çözülemez** (panelde "Okunamıyor" görünür) ve yeniden girilmesi gerekir. Anahtarı üretince hemen parola yöneticinize yedekleyin.

## Adım 1: Yeni dosyaları alın
`LiLiPlayerCloud.zip` dosyasını `C:\Projeler` içine ayıklayıp dosyaları değiştirin. (`backend\wrangler.toml` içinde veritabanı kimliğiniz hazır gelir.)

## Adım 2: DATA_KEY'i üretin
`backend` klasöründe, **sadece bu bloğu** yapıştırın:
```powershell
cd C:\Projeler\LiLiPlayerCloud\backend
$b = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
$dataKey = ($b | ForEach-Object { $_.ToString("x2") }) -join ""
Write-Host "DATA_KEY: $dataKey"
```
Ekrandaki 64 karakteri **hemen** parola yöneticinize (veya masaüstünde, projenin dışında bir Not Defteri dosyasına) kaydedin. Bunu yapmadan sonraki adıma geçmeyin.

## Adım 3: Anahtarı Cloudflare'e yükleyin
```powershell
npx wrangler secret put DATA_KEY
```
"Enter a secret value" yazınca **kaydettiğiniz yerden kopyalayıp** sağ tıkla yapıştırın (görünmez, normal) ve Enter'a basın. `Success` yazmalı. Doğrulama:
```powershell
npx wrangler secret list
```
Listede `ADMIN_KEY`, `SERVER_SECRET` ve `DATA_KEY` olmalı.

## Adım 4: API'yi ve paneli yayınlayın
```powershell
npm run deploy
cd ..\web
npm run deploy
```
İkisi de `Deployed` demeli. (Panelde yeni paket yüklenmedi, `npm install` gerekmez. Hata alırsanız `npm install` çalıştırıp tekrar deneyin.)

## Adım 5: Panelde deneyin (sahte verilerle)
Önce **gerçek bilgilerinizi girmeyin**, sahte verilerle deneyin:
1. Panelde giriş yapın, **Profiller** sekmesini açın.
2. Ekleyin: ad `Deneme`, tür **Xtream Codes**, adres `http://deneme.example.com:8080`, kullanıcı `deneme`, şifre `deneme123`. **Kaydet**.
3. Listede `Deneme · Xtream · deneme.example.com:8080 · 0 cihaz` görünmeli. Şifre ve kullanıcı adı hiçbir yerde görünmemeli.
4. Sanal TV eşleştirin (PowerShell):
```powershell
$api = "https://liliplayer-api.alikemaldemir0.workers.dev"
$pair = Invoke-RestMethod -Method Post -Uri "$api/api/pairing/create" -ContentType "application/json" -Body (@{ deviceId = "deneme-cihaz-0003"; deviceName = "Deneme TV"; platform = "test" } | ConvertTo-Json)
$pair.code
```
5. Kodu panelde **Cihazlar** sekmesine girip **Eşleştir**'e basın, ardından:
```powershell
$s = Invoke-RestMethod -Uri "$api/api/device/status" -Headers @{ "X-Pairing-Key" = $pair.pollKey }
$s.status
```
`paired` yazmalı, birkaç saniye içinde panelde cihaz görünmeli.
6. Panelde cihazın yanındaki **Profil:** listesinden `Deneme`'yi seçin.
7. Sanal TV profili çeksin:
```powershell
$h = @{ Authorization = "Bearer $($s.deviceToken)" }
Invoke-RestMethod -Uri "$api/api/device/sync" -Headers $h
Invoke-RestMethod -Uri "$api/api/device/profile" -Headers $h | ConvertTo-Json -Depth 4
```
İlki `assigned: True` ve `revision: 1`; ikincisi adres, `deneme` kullanıcısı ve `deneme123` şifresiyle profili göstermeli. (Yalnızca bu sahte veriyi ekranda gösterin; gerçek şifreleri bu şekilde yazdırmayın.)
8. Temizlik: panelde `Deneme` profilini ve `Deneme TV` cihazını **Sil**.

Sonra gerçek IPTV bilgilerinizi **Profiller** sekmesinden ekleyebilirsiniz. Bilgiler sunucuda şifreli durur ve panelde bir daha gösterilmez; değiştirmek için "Bilgileri değiştir" ile yeniden girersiniz.

## Adım 6: GitHub'a gönderin
```powershell
cd C:\Projeler\LiLiPlayerCloud
git add .
git status
```
`.dev.vars`, `node_modules` ve `dist` **görünmemeli**. Temizse:
```powershell
git commit -m "Aşama 5: IPTV profilleri (şifreli)"
git push
```

## Aşama 5 sorun giderme
| Belirti | Çözüm |
|---|---|
| Panelde "Sunucuda DATA_KEY tanımlı değil" | Adım 2-3'ü yapın, sonra Adım 4'teki `npm run deploy` (backend). `secret list`'te `DATA_KEY` görünmeli |
| Profil satırında "Okunamıyor" | `DATA_KEY` değişmiş ya da kayıt bozulmuş. Doğru anahtarı yeniden yüklemek çözer; anahtar kayıpsa profili silip yeniden ekleyin |
| "En fazla 50 profil saklanabilir" | Kullanmadığınız profilleri silin |
| Cihaz için profil listesi boş | Önce **Profiller** sekmesinde profil ekleyin; sayfayı yenileyin |
| Adres kaydedilmiyor ("geçerli bir adres") | Adres `http://` veya `https://` ile başlamalı ve boşluk içermemeli |

---
# Aşama 6B: Hesapsız, herkese açık site (cihaz numarası)

> Yukarıdaki Aşama 3-5 bölümleri eşleştirme kodu ve panelden profil atama içindi; **6B bunların yerini aldı**. Eski komutlar (eşleştirme, `profiles`, `devices`) artık çalışmaz. Gizli anahtarlar (`ADMIN_KEY`, `SERVER_SECRET`, `DATA_KEY`) aynı kalır, yeniden yüklemeniz gerekmez.

## Adım 1: Dosyaları alın
Zip'i çıkarıp `backend` ve `web` klasörlerinin içeriğini proje klasörünüze (`C:\Projeler\LiLiPlayerCloud`) kopyalayın. Değiştirilsin sorusuna **evet** deyin. `backend\.dev.vars` ve `wrangler.toml` dosyaları zip'te zaten doğru değerlerle gelir (database_id dahil).

## Adım 2: Veritabanını güncelleyin (UZAKTAKİ)
`backend` klasöründe:
```powershell
npm run db:migrate:remote
```
Onay sorarsa `y` yazın. Bu komut `0002_open_devices.sql` dosyasını uygular: eski eşleştirme/profil tabloları **silinir** (içlerinde yalnızca deneme verisi vardı) ve yeni `tv_devices` tablosu açılır.

## Adım 3: API'yi ve siteyi yayınlayın
```powershell
npm run deploy
cd ..\web
npm install
npm run deploy
```
(`backend` içinde `npm run deploy`, sonra `web` içinde.) Site adresi aynı kalır: `https://liliplayer-panel.alikemaldemir0.workers.dev`

## Adım 4: Deneyin
1. Siteyi açın: "TV'ni bağla" sayfası gelmeli (giriş istemez).
2. TV'de uygulamada Ayarlar > LiLiPlayer Cloud > **Buluta Bağlan** deyin, numarayı görün.
3. Numarayı siteye yazın, **Devam**, sonra deneme bilgisi girip gönderin.
4. TV'de **Şimdi Eşitle**: liste gelmeli.
5. Sayfanın altındaki **Yönetici** düğmesiyle yönetici anahtarınızla girip cihaz sayısını görün.

## Sorun giderme (6B)
- Site "Sunucuya ulaşılamadı" derse API'yi yeniden yayınladığınızdan ve `ALLOWED_ORIGINS` değerinde site adresinin olduğundan emin olun.
- "Bu numara bulunamadı": TV'de önce **Buluta Bağlan**'a basılmış olmalı.
- Çok denemeden sonra "Çok fazla deneme": yaklaşık 15 dakika bekleyin.

## Vitrin sitesi (ana sayfa)
Site artık üç sayfadan oluşur: `/` tanıtım (vitrin), `/yukle` liste yükleme (cihaz numarası ile), `/yonetici` yönetici girişi.
Dağıtım değişmedi: `web` klasöründe `npm run deploy`. Ek servis, hesap veya ücret gerekmez.
İndirme düğmesi GitHub'daki `alikemaldemir/LiLiPlayer` Sürümler sayfasına gider. Sayfa `noindex` olarak bırakıldı (arama motorlarına açmak için `web/index.html` içindeki `robots` satırını silin).

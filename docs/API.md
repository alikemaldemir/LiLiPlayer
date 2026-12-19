# API

Tüm uç noktalar JSON konuşur ve HTTPS gerektirir. Hata biçimi: `{"error":{"code":"...","message":"..."}}`.
Üç tür yetki vardır:
- **Cihaz numarası (TV):** `Authorization: Bearer <12 haneli numara>`. Numara, TV'de gösterilen 48 bit rastgele değerdir (örn. `A4:3F:91:0C:7E:2B`; iki nokta/tire/boşluk atılır, büyük/küçük harf fark etmez).
- **Cihaz numarası (site):** aynı numara, JSON gövdesinde `deviceNumber`. Giriş/hesap yoktur; yetki numarayı bilmektir.
- **Yönetici oturumu:** `Authorization: Bearer <oturum tokenı>` (`/api/admin/login` ile alınır, 8 saat geçerli). Yalnızca site sahibi.

| Uç nokta | Yetki | Açıklama |
|---|---|---|
| `GET /api/health` | yok | durum |
| `POST /api/device/register` | TV numarası | TV kendini kaydeder |
| `GET /api/device/sync` | TV numarası | profil var mı, revizyon (gizli veri yok) |
| `GET /api/device/profile` | TV numarası | bu TV'nin profili (çözülmüş) |
| `DELETE /api/device` | TV numarası | bağlantıyı keser, kayıt ve profil silinir |
| `POST /api/link/lookup` | site (numara) | cihaz adı + kayıtlı profilin adı/sunucusu |
| `POST /api/link/set` | site (numara) | TV'nin profilini değiştirir |
| `POST /api/link/clear` | site (numara) | TV'nin profilini kaldırır |
| `POST /api/admin/login` | yok (hız sınırlı) | yönetici girişi |
| `GET /api/admin/devices` | yönetici | toplu durum, son 200 cihaz (numara/şifre/adres yok) |
| `DELETE /api/admin/devices/:id` | yönetici | cihaz kaydını siler (`id` = listedeki 16 onaltılık kod) |
| `GET /api/app/version` | yok | ⏳ Aşama 7 |

Profil okuma/yazma `DATA_KEY` gizli anahtarı olmadan `500 server_misconfigured` döner.

## POST /api/device/register
Gövde: `{"deviceName"?: ≤64, "platform"?: ≤32, "appVersion"?: tamsayı}`. Cevap `{"ok":true}`.
IP başına saatte 60 kayıt. Sunucu 20 000 cihaza ulaşırsa `503 capacity_reached`. Numara biçimi hatalıysa `400 invalid_number`.
Var olan kaydı yeniden çağırmak profile dokunmaz. Hiç profil almamış ve 60 gündür görülmeyen kayıtlar temizlenir.

## GET /api/device/sync · GET /api/device/profile
- Kayıtlı olmayan numara: `401`. Bilinmeyen numara denemeleri IP başına 15 dakikada 30 ile sınırlıdır (`429`).
- `sync`: `{"assigned":false}` veya `{"assigned":true,"profileId":"prf_…","revision":N,"updatedAt":ms}`. `profileId` cihaza özel sabittir; site her yeni profil gönderişinde `revision` artar.
- `profile`: `{"assigned":false}` veya `{"assigned":true,"profile":{"profileId","name","type","url","username","password","revision","updatedAt"}}`.
- Kayıt bozulmuşsa/anahtar yanlışsa `500 profile_unreadable` (ayrıntı verilmez).

## POST /api/link/lookup
`{"deviceNumber":"A4:3F:91:0C:7E:2B"}` → `{"deviceName":"…","profile":null | {"name","type","host"}}`. Kullanıcı adı, şifre ve tam adres **dönmez**.
Bilinmeyen numara: `404 device_not_found`. Bilinmeyen numara denemeleri IP başına 15 dakikada 10 ile sınırlıdır; dolunca geçerli numara da o IP için `429` alır.

## POST /api/link/set
`{"deviceNumber", "name"?: ≤64 (varsayılan "Profilim"), "type":"xtream"|"m3u", "url":"http(s)://…", "username"? , "password"?}`
Xtream için kullanıcı adı ve şifre şart; M3U'da yok sayılır. Gizli blok bütün olarak, yeni IV ile yeniden şifrelenir. IP başına saatte 60 yazma. Cevap `{"ok":true}`.

## POST /api/link/clear
`{"deviceNumber"}` → profil silinir, cihaz kaydı kalır, `revision` artar.

## POST /api/admin/login
Gövde: `{"key":"…"}`. Cevap 200: `{"token":"...","expiresAt":1760000000000}`. Yanlış giriş IP başına 15 dakikada 5 ile sınırlıdır.

## GET /api/admin/devices
`{"total":N,"withProfile":N,"devices":[{"id","name","platform","appVersion","createdAt","lastSeenAt","hasProfile","profileUpdatedAt"}]}`

## Genel hata kodları
`400 invalid_request` / `invalid_number` · `401 unauthorized` · `404 not_found` / `device_not_found` · `405 method_not_allowed` · `413 payload_too_large` · `415 unsupported_media_type` · `429 rate_limited` · `500 internal_error` / `server_misconfigured` / `profile_unreadable` · `503 capacity_reached`

> Aşama 3-5'teki eşleştirme kodu, cihaz tokenı ve panel profil/atama uç noktaları Aşama 6B'de kaldırıldı (migration `0002_open_devices.sql`).

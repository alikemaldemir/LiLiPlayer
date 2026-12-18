# Yeni sürüm yayınlama (Aşama 7)

Uygulama güncellemeleri GitHub Releases üzerinden gelir. Uygulama şu dosyayı okur:
`https://github.com/alikemaldemir/LiLiPlayer/releases/latest/download/update.json`

## Güvenlik
- İndirme yalnızca https ve yalnızca github.com / *.githubusercontent.com üzerinden yapılır.
- `update.json` içindeki SHA-256 ve boyut, indirilen dosyayla birebir eşleşmezse dosya silinir.
- Uygulama kurmadan önce paket adını, sürüm numarasını ve imza sertifikasını kontrol eder.
- Android, farklı imzalı bir APK'yı zaten kurmaz.
- İmza anahtarı (.jks) ve şifreleri **asla** depoya yazılmaz; yalnızca GitHub Secrets'ta durur.

## Bir kerelik kurulum
1. GitHub'da herkese açık `alikemaldemir/LiLiPlayer` deposu oluşturun, projeyi gönderin.
2. Kendi bilgisayarınızda imza anahtarı üretin (şifreyi keytool kendi sorar, kimseye yazmayın):
   `keytool -genkeypair -v -keystore lili-release.jks -alias lili -keyalg RSA -keysize 2048 -validity 10000`
3. Base64'e çevirip panoya alın (PowerShell):
   `[Convert]::ToBase64String([IO.File]::ReadAllBytes("lili-release.jks")) | Set-Clipboard`
4. Depo > Settings > Secrets and variables > Actions > New repository secret ile 4 secret ekleyin:
   `LILI_KEYSTORE_BASE64` (panodaki), `LILI_KEYSTORE_PASSWORD`, `LILI_KEY_ALIAS`, `LILI_KEY_PASSWORD`.
5. `.jks` dosyasını ve şifreleri yedekleyin. Kaybederseniz mevcut kullanıcılara bir daha güncelleme kurdurulamaz.

## Her sürümde
1. `app/build.gradle.kts` içinde `versionCode` (her seferinde artar) ve `versionName` değerlerini yükseltin.
2. İsterseniz `RELEASE_NOTES.md` dosyasına notları yazın (ilk 1000 karakter kullanılır).
3. Commit + push, sonra etiket: `git tag v0.8.1` ve `git push origin v0.8.1`
   (etiket tam olarak `v<versionName>` olmalı, yoksa iş durur).
4. GitHub > Actions'ta "Release" işi biter; Releases sayfasında APK, `.sha256` ve `update.json` görünür.

## Kullanıcı tarafı
Uygulama açılışta (6 saatte bir) denetler; yeni sürüm varsa sorar. Ayarlar > Uygulama Güncellemesi'nden elle de denetlenir.
Android sessiz kuruluma izin vermez: kullanıcı bir kez "Kur"a basar, ilk seferde "bilinmeyen kaynaklardan kur" iznini açar.

## Eski debug imzalı kurulum
Gerçek anahtarla imzalı ilk APK, debug imzalı sürümün üstüne kurulmaz. Bir kez eski uygulamayı silip yenisini kurun.
Sonraki tüm güncellemeler otomatik olur.

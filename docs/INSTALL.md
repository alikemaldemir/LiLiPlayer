# Kurulum rehberi: Aşama 1 (Windows 10/11)

Bu adımlar yalnızca hesapları ve araçları hazırlar. Hiçbir adım ücretli değildir. **Kredi kartı girmeniz istenirse durun ve bana yazın.**

**Önemli kural:** Parolalarınızı, tokenlarınızı ve anahtarlarınızı bana veya başka birine yazmayın. Bu rehber bunları sizden hiçbir noktada istemez.

---
## 1. Cloudflare hesabı
1. Tarayıcıda https://dash.cloudflare.com/sign-up adresine gidin.
2. E-posta adresinizi ve güçlü bir parola girin, **Sign up** düğmesine basın.
3. E-postanıza gelen doğrulama bağlantısına tıklayın.
4. Giriş yaptığınızda **alan adı eklemeniz istenirse** atlayın (Skip / "Add a site" ekranını geçin). Alan adı almayacağız.
5. Bir plan seçmeniz istenirse **Free** seçin.
6. Güvenlik: sağ üstteki profil simgesi > **My Profile** > **Authentication** > **Two-factor authentication** ile iki adımlı doğrulamayı açın.

Kontrol: sol menüde **Workers & Pages** ve **Storage & Databases** (D1 burada) seçeneklerini görmelisiniz.

## 2. GitHub hesabı
1. Hesabınız varsa https://github.com adresinden giriş yapın. Yoksa **Sign up** ile ücretsiz hesap açın.
2. **Settings > Password and authentication** bölümünden iki adımlı doğrulamayı açın.
3. Sağ üstte **+ > New repository** deyin:
   - Repository name: `LiLiPlayerCloud`
   - **Private** seçin
   - "Add a README" işaretlemeyin
   - **Create repository**

## 3. Node.js kurulumu
Wrangler (Cloudflare aracı) **Node.js 22.19 veya üstünü** ister.
1. https://nodejs.org adresine gidin, **LTS** yazan sürümün Windows Installer (.msi) dosyasını indirin.
2. Çalıştırın, tüm ekranlarda **Next** diyerek bitirin (varsayılan ayarlar yeterli).
3. **Başlat** menüsüne `PowerShell` yazıp açın ve şunu çalıştırın:
```powershell
node -v
npm -v
```
`node -v` çıktısı `v22.19` veya daha büyük bir sayı olmalı (örn. `v24.x.x`).

**"npm.ps1 çalıştırılamıyor / scripts disabled" hatası alırsanız:**
```powershell
Set-ExecutionPolicy -Scope CurrentUser RemoteSigned
```
Sorulursa `Y` yazıp Enter'a basın, sonra komutu tekrar deneyin.

## 4. Git kurulumu
1. https://git-scm.com/download/win adresinden Git'i indirip kurun (hepsinde **Next**).
2. PowerShell'i kapatıp yeniden açın ve çalıştırın:
```powershell
git --version
```
3. Adınızı tanıtın (kendi adınız ve GitHub e-postanızla değiştirin):
```powershell
git config --global user.name "Adınız Soyadınız"
git config --global user.email "github-eposta@ornek.com"
```

## 5. Proje klasörünü hazırlama
1. Size verdiğim `LiLiPlayerCloud.zip` dosyasına sağ tıklayıp **Tümünü ayıkla** deyin ve `C:\Projeler` gibi bir klasöre çıkarın. Sonuç: `C:\Projeler\LiLiPlayerCloud`.
2. PowerShell'de klasöre girin:
```powershell
cd C:\Projeler\LiLiPlayerCloud
```
3. Depoya yükleyin (`KULLANICI_ADINIZ` yerine GitHub kullanıcı adınızı yazın):
```powershell
git init -b main
git add .
git commit -m "Aşama 1: iskelet"
git remote add origin https://github.com/KULLANICI_ADINIZ/LiLiPlayerCloud.git
git push -u origin main
```
İlk `push` sırasında bir pencere açılıp GitHub girişi isteyebilir; **tarayıcıda giriş yapın**, parolayı terminale yazmayın.

Kontrol: GitHub'da depo sayfasını yenileyin; `backend`, `web`, `docs` klasörlerini görmelisiniz.

## 6. Wrangler ve Cloudflare girişi
Wrangler'ı genel kurmak yerine proje içinde kullanacağız (Aşama 2'de kurulur). Şimdilik yalnızca erişimi deneyin:
```powershell
npx wrangler@latest --version
```
İlk çalıştırmada kurmak için onay isteyebilir; `y` yazın. Bir sürüm numarası (örn. `4.x.x`) görürseniz tamam.

Cloudflare hesabınıza bağlanın:
```powershell
npx wrangler@latest login
```
Tarayıcı açılır; Cloudflare'e giriş yapıp **Allow** deyin. Sonra kontrol edin:
```powershell
npx wrangler@latest whoami
```
Hesap adınızı ve **Account ID** değerini listeleyen bir tablo görmelisiniz. (Account ID gizli değildir ama paylaşmanıza gerek yok.)

---
## Aşama 1 tamamlandı mı? Kontrol listesi
- [ ] Cloudflare hesabı açık, 2 adımlı doğrulama etkin, alan adı eklenmedi
- [ ] GitHub hesabı hazır, `LiLiPlayerCloud` özel deposu oluşturuldu
- [ ] `node -v` 22.19 veya üstü
- [ ] `git --version` çalışıyor
- [ ] Proje GitHub'a yüklendi
- [ ] `npx wrangler@latest whoami` hesabınızı gösteriyor

Hepsi tamamsa bana "Aşama 1 tamam" yazın ve aşağıdaki **açık kararı** bildirin. Takıldığınız adım olursa hata mesajını yazın (parola veya token yazmayın).

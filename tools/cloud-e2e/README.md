# Bulut istemcisi canlı testi

`CloudApi` ve `CloudManager` sınıflarını (Android gerektirmez) gerçek bir yerel Worker'a karşı uçtan uca sınar:
bağlanma (numara), siteden profil gönderme, revizyon, değişiklik, kaldırma, 401, bağlantıyı kesme, ağ hataları, yönlendirme/bozuk/büyük cevaplar.

Gerekenler: kotlinc (JVM) + kotlinx-coroutines-core-jvm jar'ı, çalışan `wrangler dev` (port 8799), yerel test anahtarı.

```
# 1) LiLiPlayerCloud/backend içinde: npm run db:migrate:local ; .dev.vars hazırlayın ; npm run dev -- --port 8799
# 2) derle
kotlinc app/src/main/java/com/liliplayer/tv/cloud/{Json,CloudModels,CloudApi,CloudLogic,CloudConfig,CloudManager}.kt \
        tools/cloud-e2e/CloudLiveTest.kt -cp kotlinx-coroutines-core-jvm.jar -include-runtime -d live.jar
# 3) çalıştır (API adresi, YEREL test yönetici anahtarı, backend klasörü)
java -cp live.jar:kotlinx-coroutines-core-jvm.jar CloudLiveTestKt http://127.0.0.1:8799 <yerel ADMIN_KEY> <LiLiPlayerCloud/backend>
```
Yalnızca yerel sunucuya karşı çalıştırın: test verileri siler (`DELETE FROM tv_devices ...`). Canlı (gerçek) sunucuya karşı çalıştırmayın.

# GıdAnaliz

Android için paketli gıda içerik ve besin analizi uygulaması.

## Mevcut sürüm: 0.4.0
- CameraX ve ML Kit ile barkod tarama.
- Open Food Facts API v3 üzerinden doğrulanmış barkod sorgusu.
- Yalnızca gıda olduğu doğrulanmış ürünler gösterilir; gıda dışı veya türü belirsiz kayıtların ürün detayları listelenmez.
- Room ile cihaz içi ürün önbelleği, tarama geçmişi ve favoriler. Hesap gerekmez; çevrimdışı önbellek kullanımı arayüzde belirtilir.
- Yerel geçmiş ve favoriler yalnızca doğrulanmış gıda ürünlerini içerir.

## Teknoloji
- Kotlin, Jetpack Compose, Material 3
- CameraX, ML Kit
- Room, Retrofit, OkHttp, Kotlin Coroutines
- Open Food Facts (kaynak ve lisans atfı korunur)

## Sonraki aşamalar
- GıdAnaliz'e ait ayrı Supabase projesiyle Türkiye ürün arşivi (henüz entegre değil).
- Besin, katkı maddesi, alerjen ve NOVA analiz motoru.
- WorkManager tabanlı arka plan eşitleme.

## Derleme
GitHub Actions, `main` dalına yapılan push ve Actions sekmesinden manuel çalıştırma ile debug APK üretir. APK, başarılı iş akışının `GidAnaliz-debug-apk` artifact'i olarak sunulur.

## İlk sürüm ilkeleri
- Hesap/oturum açma, reklam veya zorunlu yapay zekâ yok.
- Eksik besin verisi sıfır; eksik alerjen verisi "alerjen yok" olarak yorumlanmaz.
- Ürün kaynağı ve önbellek durumu arayüzde belirtilir.
- Yanlış barkod eşleşmesi yapılmaz; tür belirsizse gıda analizi başlatılmaz.
- Open Food Facts verileri ve GıdAnaliz'e ait veriler ayrı kaynaklar olarak tutulur.
- Yerel geçmiş ve favoriler cihazda saklanır; hesap veya Supabase'e yüklenmez.

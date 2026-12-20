# GıdAnaliz

Android için paketli gıda içerik ve besin analizi uygulaması.

## Teknoloji
- Kotlin, Jetpack Compose, Material 3
- CameraX ve ML Kit (barkod tarama sonraki geliştirme adımında)
- Room, Retrofit, WorkManager
- Open Food Facts ve Supabase ürün arşivi

## Derleme
GitHub Actions, `main` dalına yapılan push ve Actions sekmesinden manuel çalıştırma ile debug APK üretir. APK, başarılı iş akışının `GidAnaliz-debug-apk` artifact'i olarak sunulur.

## İlk sürüm ilkeleri
- Hesap/oturum açma yok.
- Temel analiz yapay zekâya bağlı değildir.
- Eksik veri, sıfır veya alerjen yokluğu olarak yorumlanmaz.
- Ürün kaynağı ve veri güvenilirliği arayüzde belirtilir.
- Open Food Facts verileri lisans ve atıf koşulları gözetilerek ayrı kaynak olarak işlenir.

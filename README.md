# GıdAnaliz

Paketli gıda etiketlerini ve besin değerlerini anlaşılır göstermeyi amaçlayan bir uygulama. Şu anki teslim aşaması GitHub Pages üzerinde kullanılacak statik web önizlemesidir; son sürüm aşamasına kadar APK üretilmeyecektir.

## Web uygulaması

Site dosyaları `docs/` içindedir ve `.github/workflows/pages.yml` ile GitHub Pages'e dağıtılır. İş akışı bu dal ve `main` dalındaki güncellemelerde çalışır. İlk dağıtım denemesi, depoda henüz GitHub Pages sitesi bulunmadığı için durdu. Bir depo yöneticisi bir kez **Settings → Pages → Build and deployment → Source: GitHub Actions** seçmeli; ardından `GitHub Pages web app` iş akışı yeniden çalıştırılmalıdır. Bu oturumun GitHub bağlantısı Pages ayarını oluşturma yetkisi vermediğinden bunu kod üzerinden açamadım.

- Barkod sorgusu Open Food Facts API v3'e gider. Yalnızca istenen barkodla **tam kod eşleşmesi** gösterilir; benzer ürün aranmaz. Ürün türü gıda olarak doğrulanmamışsa ayrıntı gösterilmez ve bu çevrimiçi kayıt manuel kayıtla değiştirilemez.
- Open Food Facts'te Türkçe içindekiler alanı varsa önce o kullanılır. Yoksa yabancı dildeki liste MyMemory üzerinden makine çevirisiyle Türkçe gösterilir. Yalnızca içerik listesi çeviri servisine gönderilir; barkod ve ürün adı gönderilmez. Çevrilen metnin yanında kaynak metin açılabilir; makine çevirisi ambalajı kontrol etmenin yerini tutmaz. Servise erişilemezse sınırlı çevrimdışı sözlük denenir ve çevirinin kısmi olabileceği belirtilir.
- Manuel ürünler yalnızca çevrimiçi tam eşleşme bulunamadıktan sonra eklenebilir. Aynı barkod, boş olmayan ürün adı ve kullanıcının açık gıda onayı zorunludur. Kayıt yalnızca o tarayıcının `localStorage` alanında tutulur, **doğrulanmamış** olarak etiketlenir ve ortak kataloğa gönderilmez. Eşleşen çevrimiçi gıda, gıda dışı veya türü belirsiz kayıt manuel ürünle ezilmez.
- Kavanoz görünümünde yalnızca etikette açıkça bildirilen yüzdeler kullanılır. Yüzdeli katmanlar alttan üste küçükten büyüğe sıralanır ve bildirilen oranlarla orantılıdır. Yüzdesi bilinmeyenlere sayı atanmaz; eşit yükseklikleri sadece temsili görünüm olarak açıklanır. Hiç yüzde yoksa içerik tüm kavanoz boyunca gösterilir; bu miktar tahmini değildir. Doku ve renkler içerik türüne göre değişir.
- Bildirilen besin değerleri 100 g veya 100 ml başına gösterilir ve AB 1169/2011 Ek XIII Bölüm B yetişkin referans alımlarıyla yaklaşık karşılaştırılır. Bu kişisel hedef, sağlık puanı veya öneri değildir. Eksik değerler sıfır sayılmaz; belirtilmeyen alerjen bilgisi “alerjen yok” anlamına gelmez.
- PWA manifesti, Android/iOS ana ekranına ekleme yönergeleri ve servis çalışanı vardır. Arayüz ve kavanoz görseli ilk çevrimiçi açılıştan sonra çevrimdışı önbellekten açılabilir; barkod sorgusu ve makine çevirisi internet ister. Manuel kayıtlar yerel depolamada kalır.
- Uyumlu tarayıcılarda barkod kamerası açılır; desteklenmeyen tarayıcılarda barkod elle girilebilir.

## Android kaynak kodu

Android uygulamasının mevcut kaynak sürümü 0.6.2'dir. Kotlin, Jetpack Compose, CameraX, ML Kit, Room ve Retrofit kullanır. Android'e ait otomatik iş akışı artık yalnızca birim testlerini çalıştırır; APK oluşturma ve yükleme adımları kaldırılmıştır. Son sürüm istendiğinde APK üretimi ayrıca etkinleştirilecektir.

## Testler

Web uygulamasının parser, çeviri yedeği, manuel kayıt kuralları ve kavanoz yerleşimi testleri Node.js ile çalıştırılır:

```sh
node --test web-tests/*.test.cjs
```

Android birim testleri GitHub Actions'ta `:app:testDebugUnitTest` ile çalışır. Bu iş akışında APK derleme görevi yoktur.

## Veri ilkeleri

- Hesap, reklam veya zorunlu oturum açma yoktur.
- Ürün barkodu Open Food Facts'e, yabancı içindekiler metni Türkçe çeviri gerektiğinde MyMemory'e gönderilir.
- Manuel ürün bilgileri yalnızca kullanıcının tarayıcısında saklanır; sunucuya veya Supabase'e yüklenmez.
- Kaynağı doğrulanmamış ürün, otomatik olarak “gıda” sayılmaz.
- Open Food Facts verisi kaynak adıyla gösterilir; ürün etiketinde kullanıcı tarafından girilmiş hatalı bilgi bulunabileceği için ambalaj esas alınmalıdır.

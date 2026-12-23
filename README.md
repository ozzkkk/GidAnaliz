# GıdAnaliz

Paketli gıda etiketlerini ve besin değerlerini anlaşılır göstermeyi amaçlayan bir uygulama. Şu anki teslim aşaması GitHub Pages üzerinde kullanılacak statik web önizlemesidir; son sürüm aşamasına kadar APK üretilmeyecektir.

## Web uygulaması

Site dosyaları `docs/` içindedir. GitHub Pages şu anda bu dalın (`arena/f5f6f46c-gidanaliz`) `/docs` klasöründen yayın yapacak şekilde ayarlanmıştır; dala yapılan push'lar otomatik dağıtılır. Bu dal `main` ile birleştirildikten sonra kalıcı yayın için **Settings → Pages → Build and deployment → Deploy from a branch** altında `main` ve `/docs` seçilmelidir.

- Barkod sorgusu Open Food Facts API v3'e gider. Yalnızca istenen barkodla **tam kod eşleşmesi** gösterilir; benzer ürün aranmaz. Ürün türü gıda olarak doğrulanmamışsa ayrıntı gösterilmez ve bu çevrimiçi kayıt manuel kayıtla değiştirilemez.
- Open Food Facts'te Türkçe içindekiler alanı varsa önce o kullanılır. Yoksa yabancı dildeki liste MyMemory üzerinden makine çevirisiyle Türkçe gösterilir. Yalnızca içerik listesi çeviri servisine gönderilir; barkod ve ürün adı gönderilmez. Çevrilen metnin yanında kaynak metin açılabilir; makine çevirisi ambalajı kontrol etmenin yerini tutmaz. Servise erişilemezse sınırlı çevrimdışı sözlük denenir ve çevirinin kısmi olabileceği belirtilir.
- Manuel ürünler yalnızca çevrimiçi tam eşleşme bulunamadıktan sonra eklenebilir. Aynı barkod, boş olmayan ürün adı ve kullanıcının açık gıda onayı zorunludur. Kayıt yalnızca o tarayıcının `localStorage` alanında tutulur, **doğrulanmamış** olarak etiketlenir ve ortak kataloğa gönderilmez. Eşleşen çevrimiçi gıda, gıda dışı veya türü belirsiz kayıt manuel ürünle ezilmez.
- Ürün sonuçları metin tabanlıdır: içerik yüzdeleri her satırda kaynağıyla (metinde beyan edilen, Open Food Facts tahmini veya belirtilmemiş) gösterilir. Açıkça beyan edilen yüzdeler önceliklidir; Open Food Facts `percent_estimate` değerleri yaklaşık tahmin olarak işaretlenir ve üretici reçetesi sayılmaz. Eksik oranlar eşit dağıtılmaz; tutarsız toplamlar olduğu gibi gösterilir ve %100'e normalize edilmez. Besin tablosundan tekil içerik miktarı çıkarılmaz; bildirilmeyen kalan pay belirli bir içerik veya katkı maddesi varsayılmaz.
- Açıkça beyan edilen içerik yüzdeleri net kütle ile aynı boyutta olduğunda paket gramına çevrilebilir. Hacimden kütleye yoğunluk varsayımı yapılmaz ve Open Food Facts tahminleri bu gram hesabına eklenmez. Besin tablosundaki paket toplamları ayrı tutulur; şeker/karbonhidrat ve doymuş yağ/yağ örtüşmesi, tuz bilgisinin tek başına eklenmiş tuz gramajını kanıtlamadığı açıklanır.
- Bildirilen besin değerleri 100 g veya 100 ml başına metin olarak gösterilir ve AB 1169/2011 Ek XIII Bölüm B yetişkin referans alımlarıyla yaklaşık karşılaştırılır. Bu kişisel hedef, sağlık puanı veya öneri değildir. Eksik değerler sıfır sayılmaz; belirtilmeyen alerjen bilgisi “alerjen yok” anlamına gelmez.
- PWA manifesti, Android/iOS ana ekrana ekleme yönergeleri ve servis çalışanı vardır. Metin tabanlı arayüz ilk çevrimiçi açılıştan sonra çevrimdışı önbellekten açılabilir; barkod sorgusu ve makine çevirisi internet ister. Manuel kayıtlar yerel depolamada kalır.
- Uyumlu tarayıcılarda barkod kamerası açılır; desteklenmeyen tarayıcılarda barkod elle girilebilir.

## Android kaynak kodu

Android uygulamasının mevcut kaynak sürümü 0.6.2'dir. Kotlin, Jetpack Compose, CameraX, ML Kit, Room ve Retrofit kullanır. Android'e ait otomatik iş akışı artık yalnızca birim testlerini çalıştırır; APK oluşturma ve yükleme adımları kaldırılmıştır. Son sürüm istendiğinde APK üretimi ayrıca etkinleştirilecektir.

## Testler

Web uygulamasının parser, çeviri yedeği, manuel kayıt kuralları, metin tabanlı içerik yüzdeleri ve paket miktarı özetleri Node.js ile çalıştırılır:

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

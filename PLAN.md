# Exit Plan: proje ve kod planı

**Yayın ve başvuru** — [exyt v1.2.4 final demo videosu ve Superteam başvuru planı](docs/FINAL_DEMO_PLAN.md) · 13 Aralık 2026

Son güncelleme: 10 Aralık 2026

Superteam "Long Tail: Seeker Mobile Apps with CoinGecko Data" track'i için. Teslim 15 Aralık 23:59 UTC (Türkiye saatiyle 16 Aralık 02:59). Sonuçlar 22 Aralık.

İlgili sayfalar:
- Fikir karşılaştırması ve demo akışı: https://claude.ai/artifact/T1Xtw3iGVbWPmyj8yGBeHA
- Ekran tasarımları: https://claude.ai/artifact/CWydAQmc7Tv77VH4n1uayh
- Bu planın canlı belgesi: https://claude.ai/artifact/F72tm2fq1NbCVhmuGQ5JN2

## Ürün tek cümlede

Elindeki memecoin için satış planı kuruyorsun. Uygulama CoinGecko onchain verisiyle likiditeyi ve "hepsini satarsan kaybın"ı izliyor. Eşik aşılınca bildirim geliyor, dokununca satış hazır açılıyor ve Seeker cüzdanında tek imzayla satıyorsun.

## Teknoloji kararları

- **Uygulama:** Native Kotlin ve Jetpack Compose. Resmi `kotlin-compose-minimal` şablonundan kuruluyor:
  `npx solana-mobile@latest create exit-plan --template kotlin-compose-minimal`
- **Cüzdan:** Seeker Connect / MWA (`mobile-wallet-adapter-clientlib-ktx`), ayrıca `web3-solana` ve `rpc-core`. Jupiter imzasız işlemi base64 verdiği için uygulamada işlem kurmuyoruz; MWA ile imzalatıp backend'e geri yolluyoruz.
- **Backend:** Cloudflare Workers + Hono + TypeScript. Planlar, cihaz kayıtları, uyarılar ve maliyet geçmişi SQLite tabanlı Durable Object'te tutulur. CoinGecko anahtarı Worker secret olarak kalır.
- **Bildirim:** Firebase Cloud Messaging (HTTP v1), backend'den gönderiliyor.
- **Ağ ve arayüz kütüphaneleri:** Retrofit veya Ktor + kotlinx.serialization, Coil, Navigation Compose.
- **Yayın:** Cloudflare Workers üzerinden HTTPS. Android release derlemesinin API adresi Worker URL'sine ayarlanır.

## Eski projeden alınacaklar

| Eski dosya | Yeni projeye | Not |
| --- | --- | --- |
| `server/ladder.mjs` + testi | TypeScript’e taşınır | `server/src/domain/ladder.ts`, `server/test/ladder.test.ts` |
| `server/index.mjs` içindeki CoinGecko ve Jupiter `swap/v2` order/execute fonksiyonları | Ayrı TypeScript servislerine taşınır | `server/src/services/coingecko.ts`, `server/src/services/jupiter.ts` |
| Satış onayı akışı (order → imza → execute) | Mantık Kotlin'e çevrilir | `SellViewModel` |
| Token logoları | Kopyalanır | `res/drawable` altına |
| React Native ekranları, widget, Expo ayarları | Alınmaz | |

Tasarım Compose'da çiziliyor. Referanstaki renkler bir `ExitPlanTheme` içinde tutuluyor, Material 3 bileşenleri bu temayı kullanıyor. Paket adı örneğin `app.exitplan.mobile`. Zaman kalırsa Compose Glance ile bir Android widget'ı ekleniyor (bonus).

Yeni proje ilk günden public GitHub reposuna bağlanır. Bu, teslim için zorunlu.

## Mimari

1. **Uygulama** cüzdanı MWA ile bağlar ve adresi backend'e verir. `/positions` ile cüzdandaki tokenları ve her birinin çıkış maliyetini alır. Bakiye okumayı backend RPC ile yapar.
2. **Plan** kaydedilince uygulama `/plans` ile backend'e gönderir. FCM cihaz token'ı ve cüzdan adresi de birlikte gider.
3. **Bekçi** Cloudflare Cron Trigger ile 5 dakikada bir çalışır. Her aktif plan için CoinGecko verisini ve Jupiter teklifini çeker, kuralları kontrol eder.
4. **Kural tetiklenirse** backend FCM ile bildirim gönderir. Bildirim `exitplan://sell?mint=...&pct=25` derin bağlantısını taşır.
5. **Bildirime dokununca** Sell ekranı açılır ve backend taze bir Jupiter emri verir. Uygulama MWA `signTransactions` ile imzalatır, backend de `execute` akışıyla gönderir.

### CoinGecko verisi neyi besliyor

| Veri | Uç nokta | Kullanıldığı yer |
| --- | --- | --- |
| Token fiyatı ve havuz rezervi | `/onchain/networks/solana/tokens/{mint}?include=top_pools` | Referans değer, kâr al tetikleri |
| Token'ın havuzları: likidite, 5 dk ile 24 sa arası alım/satım sayıları | `/onchain/networks/solana/tokens/{mint}/pools` | Likidite düşüşü uyarısı, "son saatte satışlar" |
| Top holders (Solana'da en fazla 40) | `/onchain/networks/solana/tokens/{mint}/top_holders` (Analyst) | Balina uyarısı, "Top 10 holders" satırı |
| Mint/freeze yetkisi, holder dağılımı, honeypot | `/onchain/networks/solana/pools/{pool}/info` | "Riskli" etiketi, güvenlik satırı |
| USDC fiyatı | mevcut çağrı | Jupiter teklifini USD'ye çevirme |

Çıkış maliyeti grafiği (son 24 saat) için backend her bekçi turunda %100 dilimin maliyetini kaydeder. Bu geçmiş bizim kendi verimiz, CoinGecko'dan gelmiyor. README'de de böyle yazılmalı.

6 saatlik likidite kuralı, aynı ana havuzun bekçi turlarında kaydedilen USD rezervlerini karşılaştırır. Altı saat öncesine yakın bir rezerv kaydı yoksa likidite değişimi bilinmiyor kabul edilir.

CoinGecko verisi gösterilen her ekranda "Data by CoinGecko API" atfı olmalı (yarışma kuralı).

## Dosya planı

Uygulama tek modülden oluşuyor: `ui/` ekranlar, `data/` ağ ve depolama, `wallet/` MWA.

| Dosya | İçerik |
| --- | --- |
| `ui/theme/ExitPlanTheme.kt` | Referans renkler, tipografi, `PillButton`, `RowItem`, `SectionLabel` |
| `ui/holdings/HoldingsScreen.kt` + ViewModel | Bakiye, Sell/Plan butonları, token tablosu, son uyarı, alt sekme çubuğu |
| `ui/token/TokenScreen.kt` + ViewModel | Çıkış fiyatı, 24 saatlik grafik (Compose Canvas), likidite satırları, plan özeti |
| `ui/plan/PlanScreen.kt` + ViewModel | Kâr al basamakları, koruma uyarıları, tetik modu |
| `ui/sell/SellScreen.kt` + `SellViewModel` | Bildirimden açılan satış: order → MWA imza → execute |
| `ui/alerts/AlertsScreen.kt` | Geçmiş uyarılar (sekme) |
| `wallet/WalletManager.kt` | Şablondaki Seeker Connect/MWA: bağlanma, imza, Seeker Genesis Token kontrolü |
| `data/Api.kt` | Backend uç noktaları ve modeller |
| `push/ExitPlanMessagingService.kt` | FCM token kaydı, bildirimi derin bağlantıyla gösterme |
| `server/src/app.ts` + `server/src/routes/` | Hono API rotaları |
| `server/src/index.ts` + `server/wrangler.jsonc` | Workers giriş noktası, Durable Object bağlaması ve Cron Trigger |
| `server/src/services/coingecko.ts` | CoinGecko pools, top_holders ve pool info çağrıları, önbellek |
| `server/src/storage/` | Plan, cihaz, uyarı ve geçmiş için Durable Object ve depolama kuralları |
| `server/src/domain/watcher.ts` | 5 dakikalık döngü, kural değerlendirme, FCM gönderimi |
| `server/src/domain/rules.ts` + `server/test/rules.test.ts` | Kural tetikleme ve 1 saatlik tekrar engeli |

### Backend uç noktaları

| Uç nokta | Ne döner |
| --- | --- |
| `GET /positions?owner=` | Cüzdandaki tokenlar; her biri için %100 çıkış maliyeti, değer ve plan durumu |
| `GET /token/:mint?owner=` | Dilim merdiveni, havuz likiditesi ve değişimi, alım/satım oranı, top 10 payı, güvenlik, 24 saatlik maliyet geçmişi |
| `PUT /plans/:mint` | Planı kaydeder (owner, push token, basamaklar, eşikler, mod) |
| `GET /alerts?owner=` | Son tetiklenen uyarılar |
| `POST /order`, `POST /execute` | Mevcut satış akışı, değişmeden |

Plan kaydı, plan silme ve cihaz kaydı için Sign-In With Solana oturumu gerekir. Uygulama ilk yazma işleminde cüzdan imzası ister. Backend tek kullanımlık nonce'u doğrular ve 30 dakikalık oturum verir.

## Gün gün görevler

Her günün sonunda emülatörde çalışan bir sürüm olmalı.

### 11 Aralık: temel ve Holdings

- [ ] `npx solana-mobile@latest create exit-plan --template kotlin-compose-minimal` ile projeyi kur, Android Studio'da derle, emülatörde Fake Wallet ile bağlan
- [ ] **İlk iş:** 1 dolarlık bir Jupiter satışını MWA ile uçtan uca imzalat, ekranlara geçmeden önce
- [ ] Public GitHub reposunu aç (uygulama ve `server/` aynı repoda), `.env` dosyalarını `.gitignore`'a ekle
- [ ] Eski projedeki çıkış merdiveni, CoinGecko ve Jupiter kodunu `server/src/` altındaki TypeScript modüllerine taşı, testleri çalıştır
- [ ] CoinGecko Analyst anahtarını `server/.env`'e koy (form 12 Aralık 23:59 UTC'de kapanıyor)
- [ ] `ExitPlanTheme` ve ortak parçaları yaz, şablonun demo ekranlarını kaldır
- [ ] `GET /positions` ve Holdings ekranını gerçek cüzdan verisiyle bitir

### 12 Aralık: Token detayı ve plan

- [ ] `server/src/services/coingecko.ts` ile pools, top_holders ve pool info çağrıları, 60 saniyelik önbellek
- [ ] `GET /token/:mint` ve Token detayı ekranı (grafik henüz boş kalabilir)
- [ ] `server/src/storage/plans.ts` ve `PUT /plans/:mint`
- [ ] Plan düzenleyici ekranı

### 13 Aralık: bekçi, push ve satış (en riskli gün)

- [x] Firebase projesi, `google-services.json` ve `firebase-messaging`; yerel Worker’dan Android emülatörüne gerçek FCM test bildirimi ve satış derin bağlantısı doğrulandı
- [ ] `server/src/domain/rules.ts` ve testlerinde eşik, likidite düşüşü, balina, fiyat basamağı ve 1 saatlik tekrar engeli
- [ ] `server/src/domain/watcher.ts` ile 5 dakikalık döngü, maliyet geçmişi kaydı ve FCM gönderimi
- [ ] Derin bağlantı ve Sell ekranı; mainnet'te küçük bir gerçek satış
- [ ] Worker’ı HTTPS ile yayınla, secret’ları tanımla ve release APK’yı Worker adresine bağla

### 14 Aralık: cila ve APK

- [ ] SGT rozeti ve sınırsız plan, "riskli" etiketi, Alerts sekmesi
- [ ] Boş cüzdan, veri gelmedi ve teklif yok durumları; CoinGecko atıfları
- [ ] Zaman kalırsa Glance widget'ı
- [ ] Release APK ve GitHub release; temiz emülatörde Fake Wallet ile baştan sona deneme

### 15 Aralık: teslim

- [ ] Demo için eşiği düşük bir plan kur, gerçek bildirimi kaydet
- [ ] 3 dakikalık video
- [ ] README: kurulum, `.env.example`, "How CoinGecko API is used", "How Solana Mobile is used", 2-4 ekran görüntüsü, 1 Aralık'tan beri yapılanlar
- [ ] Superteam'e teslim

## 3 dakikalık demo akışı

1. **0:00-0:20 Sorun:** "Elimde SAMO var. Ekran 1.270 dolar diyor, ama hepsini satarsam kaç alırım? Likidite gece eridiğinde haberim olmuyor."
2. **0:20-0:50 Bağlan:** Seeker'da cüzdanı bağla. Tokenlar, satış maliyetleriyle birlikte tabloda listelenir.
3. **0:50-1:30 Plan kur:** Token detayında CoinGecko değeri ile gerçek çıkış fiyatı yan yana görünür. Plan kurulur: maliyet %10'u geçerse uyar, 2× olunca %25 sat.
4. **1:30-2:20 Tetiklenme:** Telefon kilitliyken bildirim gelir. Dokununca satış hazır açılır, Seeker cüzdanında imzalanır ve işlem Solscan'de görünür.
5. **2:20-3:00 Kapanış:** Hangi CoinGecko verisinin hangi kararı verdiği, SGT bonusu, dApp Store'a hazır olması.

## Riskler ve yedekler

| Risk | Etki | Yedek plan |
| --- | --- | --- |
| Kod bende, derleme senin Mac'inde | Gradle hataları gidip gelir | Remote Control ile derlemeyi ve emülatörü Mac'inde ben çalıştırırım, sen sadece onaylarsın |
| MWA ile Jupiter işlemini imzalama | Satış çalışmaz | 11 Aralık'ta ekranlardan önce 1 dolarlık işlemle uçtan uca dene |
| FCM kurulumu takılır | Demonun en güçlü anı gider | 13 Aralık öğlene kadar çalışmazsa WorkManager ile 15 dakikada bir telefonda kontrol ve yerel bildirim |
| Backend için HTTPS adres yok | Jüri APK'yı kurunca veri gelmez, elenme | Worker HTTPS adresini release APK ile doğrula |
| CoinGecko kotası dolar veya hata verir | Ekranlar boş kalır | 60 saniyelik önbellek, son iyi veriyi "stale" etiketiyle göster |
| Kalıcı plan kaydı çalışmaz | Bildirim gelmez | Durable Object depolamasını yeniden başlatma testiyle doğrula |

## Tasarım dili (referans)

- Zemin koyu lacivert-siyah `#15161b`, kartlar `#1f2129`, ayraçlar `#2a2d37`.
- Ana renk periwinkle `#6c7bff`; açık tonlu buton `#232843` üzerine `#8f9bff`.
- Metin `#f2f3f7`, ikincil metin `#8b8f9c`. Kırmızı `#f0605d`, turuncu `#f5a04a`, yeşil `#3ccf8e`.
- Büyük, sola hizalı bakiye; kuruş kısmı gri.
- Küçük hap butonlar, sütun başlıklı token tablosu, çizgiyle ayrılmış satırlar.
- Tam genişlikte, büyük harfli ana buton ve alt sekme çubuğu. Yazılar 11-13px, sade.
- Uygulama metinleri İngilizce.

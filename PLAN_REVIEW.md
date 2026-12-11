# Exit Plan: Plan İncelemesi ve Teknik Düzeltmeler

Tarih: 10 Aralık 2026  
Referans: [PLAN.md](./PLAN.md)

Bu dosya [PLAN.md](./PLAN.md) üzerindeki değişiklik yapmadan teknik inceleme bulgularını, mevcut repo durumuyla uyumsuzlukları ve 5 günlük takvimde risk azaltıcı aksiyonları ayrı bir kontrol listesi olarak toplar.

---

## 1. Kritik teknik düzeltmeler (1. günde netleştirilecekler)

- [ ] **Android cüzdan bağımlılıklarını sadeleştir:** Mevcut şablon (`gradle/libs.versions.toml` ve `MainViewModel.kt`) zaten `com.solanamobile:seeker-connect:0.2.0` kullanıyor (`mobile-wallet-adapter-clientlib-ktx` bunun içinde geliyor). RPC okumaları backend'de, işlem oluşturma Jupiter'de olduğu için Android'e ayrıca `mobile-wallet-adapter-clientlib-ktx`, `web3-solana` veya `rpc-core` ekleme. İmzalamada doğrudan `seekerConnect.signTransactions(activity, listOf(txBytes))` kullan.
- [x] **Mainnet ve gerçek `DappIdentity` geçişini yap:** `MainViewModel.kt` `chain = "solana:mainnet"`, `DappIdentity("Exit Plan", "https://exitplan.app", "favicon.ico")`, `isRestored` durumu ve `signTransactionBase64(...)` ile güncellendi (canlı alan adı kesinleşince `uri`'yi eşle).
- [x] **`applicationId` değişimini Firebase'den önce bitir:** `namespace`, `applicationId` ve tüm Kotlin paketleri `app.exitplan.mobile`'a taşındı (`versionName = "1.0.0"`, `BuildConfig.API_BASE_URL`, `Theme.ExitPlan`).
- [ ] **`signTransactions` + Jupiter `/execute` uyumunu gerçek cüzdanda doğrula:** MWA 2.0'da `signTransactions` opsiyonel/deprecated; buna karşın Jupiter Swap v2 (`/order` → `/execute`, özellikle RFQ/JupiterZ rotaları) işlemi yayınlamadan sadece imzalamayı gerektirir. 1. günkü `$1` testini yalnızca Fake Wallet'ta değil, gerçek bir mainnet cüzdanında (Seeker / Phantom / Solflare) uçtan uca dene.
  - `SellViewModel` içinde kısa ömürlü teklif (`expireAt`) için taze teklif yenileme akışı ekle.
  - `/execute` yanıtı HTTP `200` dönse bile gövdedeki `state` (`confirmed` / `accepted` / `rejected` / `failed`) alanını kontrol et.
- [ ] **Release APK R8/ProGuard ve imzalama hazırlığı:** `app/build.gradle.kts` release'de `isMinifyEnabled = true` açık, ancak `app/proguard-rules.pro` şu an boş.
  - `com.solanamobile.**`, `com.solana.mobilewalletadapter.**`, `kotlinx.serialization` ve seçilen HTTP istemcisi için `-keep` kurallarını ekle.
  - Keystore'u **repo dışında** oluştur (`~/.keystores/...`), Gradle `signingConfigs` bloğunu ortam değişkeni / `~/.gradle/gradle.properties` ile bağla ve release APK'yı `apksigner verify --print-certs` ile doğrula (`CN=Android Debug` olmamalı).

---

## 2. Mimari ve güvenlik iyileştirmeleri

- [ ] **SGT kontrolünü Android'den backend'e taşı:** Token-2022 uzantılarını (`TokenGroupMember`, `MetadataPointer`, sıfır bakiye atlama, frozen hesapları reddetmeme) Kotlin'de elle yazmak yerine backend'de resmi `@solana-mobile/skr-genesis-token` paketini kullan. `GET /positions?owner=` yanıtına `hasSgt` alanını ekle.
  - `WalletScreen.kt` içindeki sabit `"Genesis holder: unlimited plans"` rozetini gerçek `hasSgt` durumuna bağla (ücretsiz planda örn. 2 plan limiti, SGT sahiplerine sınırsız).
- [ ] **SIWS (`seekerConnect.signIn`) ile hafif oturum / koruma:** `SeekerConnect` tek pencerede hem bağlanma hem imza sağlayan `signIn(activity, payload)` metoduna sahip. Backend'de kısa ömürlü tek kullanımlık nonce + `@solana/wallet-standard-util` (`verifySignIn`) ile imza doğrulamak hem SGT sahteciliğini hem de herkese açık `PUT /plans/:mint` üzerinden kota yakma/spam riskini kapatır. (SIWS ertelenirse en azından cüzdan ve sunucu bazlı plan sayısı limiti + rate limit + base58 doğrulaması ekle.)
- [ ] **FCM arka plan davranışı ve Android 13+ bildirim izinleri:**
  - `AndroidManifest.xml` içine `INTERNET`, `POST_NOTIFICATIONS` izinlerini ve `exitplan://` deep link `intent-filter`'ını ekle.
  - Android 13+ cihazlarda çalışma zamanı bildirim izni iste ve kilit ekran görünürlüğü için `IMPORTANCE_HIGH` `NotificationChannel` oluştur.
  - Uygulama arka planda/kapalıyken `notification` + `data` FCM mesajları `onMessageReceived()` metodunu tetiklemez. Ya **data-only** (`android.priority: "high"`) mesaj gönderip bildirimi her zaman `ExitPlanMessagingService` içinde `PendingIntent(exitplan://sell?...)` ile üret, ya da `MainActivity`'de (`launchMode="singleTop"`, `onCreate` + `onNewIntent`) hem deep link URI'ını hem FCM `intent.extras`'ı karşıla.
- [ ] **Cold start cüzdan geri yükleme yarışı (race condition):** Kilit ekrandan bildirime dokununca `SellScreen` doğrudan açıldığında `seekerConnect.restore()` henüz tamamlanmamış olabilir. `SellViewModel`, `restore()` bitmeden `/order` çağrısı yapmamalı.
- [ ] **Eksik backend uç noktaları ve güvenli dosya yazımı:**
  - `DELETE /plans/:mint` (plan silme/duraklatma) ve `POST /devices` (`onNewToken` ile FCM token güncellendiğinde backend'i haberdar etme) uç noktalarını ekle.
  - `data/plans.json` yazımlarını atomik yap (geçici dosyaya yaz → `rename`).
  - Workers sürümünde planlar SQLite tabanlı Durable Object'te saklanır. `data/plans.json` ve `DATA_DIR` yalnızca Node geliştirme sürümünde kullanılır.
- [ ] **Bekçi (watcher) ve CoinGecko kota optimizasyonu:**
  - CoinGecko isteklerini kullanıcı bazlı değil **mint bazlı tekilleştir**.
  - Güvenlik bilgisi (`mint_authority`, `freeze_authority`, `is_honeypot`, `gt_score`) sık değişmediği için 30–60 dakika önbellekle; `/onchain/networks/solana/tokens/{mint}/info` uç noktasının ekstra havuz çözümlemesi olmadan aynı alanları verip vermediğini canlı Analyst dokümanından doğrula.
  - 5 dakikalık bekçi turunda 4'lü merdiven (`10/25/50/100`) yerine yalnızca kuralın/grafiğin gerektirdiği tek Jupiter teklifini (%100) çek; 4'lü merdiveni `GET /token/:mint` açıldığında hesapla.

---

## 3. Jüri deneyimi ve demo akışı eklemeleri

- [ ] **Boş cüzdan / Fake Wallet için "Try demo wallet (read-only)" modu:** Jüri APK'yı boş cüzdan veya Fake Wallet ile açtığında memecoin görmeyecek. Boş durumda tek dokunuşla gerçek bir memecoin cüzdanının canlı CoinGecko + Jupiter verilerini gösteren salt-okunur demo modu ekle (satış aksiyonunda "Connect Seeker wallet to sell" yönlendirmesiyle).
- [ ] **Demo kaydı için manuel tetikleme:** Video çekiminde 5 dakikalık cron'u veya piyasa hareketini beklemek yerine sunucuda korumalı bir tetikleyici (örn. `POST /admin/tick` veya düşük eşikle anında değerlendirme) ekle.
- [ ] **CoinGecko atfı tutarlılığı:** Koyu tema uyumlu CoinGecko logosu `app/src/main/res/drawable/coingecko_logo.png` olarak eklendi ve `WalletScreen.kt` içinde `CoinGeckoAttribution` bileşenine bağlandı. Canlı veriye geçince `isSampleData = false` yapıp aynı bileşeni Token ve Sell ekranlarında da kullan.
- [ ] **Opsiyonel Seeker detayı:** Zaman kalırsa bağlı cüzdanın `.skr` alan adını (`seeker-domains`) çözümleyip adres yanında göster.

---

## 4. Takvim ve doküman tutarlılığı güncellemeleri

- [ ] **CoinGecko Analyst formunu hemen doldur:** Form 12 Aralık 23:59 UTC'de kapanıyor. Anahtar gecikmesine karşı `top_holders` gibi Analyst-özel uç noktalarda 401/403 durumunda ekranı kırmayan zarif düşüş (graceful fallback) ekle.
- [ ] **Workers HTTPS deploy'u 3. günden 2. gün akşamına çek:** 3. gün zaten FCM + bekçi + deep link + mainnet satış ile en yoğun gün. Backend'i 2. gün akşamı iskelet haliyle bile HTTPS'e çıkarırsan Android cleartext HTTP ve ortam sorunlarını erken çözersin.
- [ ] **Ağ kütüphanesini sabitle:** "Retrofit veya Ktor" yerine şimdiden tek seçim yap. 6–7 küçük JSON uç noktası için `Ktor Client (OkHttp engine) + kotlinx.serialization` (veya doğrudan `OkHttp + kotlinx.serialization`) R8 tarafında daha sorunsuz ve hafif olur.
- [ ] **Dosya planı ve şablon durumunu eşitle:**
  - `PLAN.md`'deki `server/coingecko.mjs` + `server/jupiter.mjs` + `server/ladder.mjs` listesi ile dosya tablosundaki `server/market.mjs` yapısını tek isimlendirmede birleştir.
  - Repo zaten `kotlin-compose-minimal` ile kurulmuş ve `WalletScreen.kt` içinde Holdings arayüz prototipi hazır; 1. gün adımlarını sıfırdan kurulum yerine mevcut projeyi `app.exitplan.mobile`'a uyarlama şeklinde takip et.
  - `PLAN.md` renk kodları (`#15161b`, `#6c7bff`, `#f0605d`, `#3ccf8e`) ile `WalletScreen.kt` renk kodları (`#16171C`, `#6C76FF`, `#FF6167`, `#34D399`) arasındaki ufak farkları `ExitPlanTheme.kt` içinde tek kaynağa topla.
  - Compose Glance widget'ını kesin olarak "imzalı release APK + demo video tamamlandıktan sonra zaman kalırsa" kapsamına al.

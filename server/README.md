# exyt API

API, Cloudflare Workers üzerinde TypeScript ve Hono ile çalışır. Planlar SQLite tabanlı bir Durable Object’te saklanır. Cron Trigger, planları beş dakikada bir değerlendirir.

- `src/index.ts` Worker’ın HTTP ve Cron giriş noktasıdır.
- `src/app.ts` Hono uygulamasını kurar. `src/routes/` portföy, cüzdan, takas ve yönetim rotalarını içerir.
- `src/services/` dış servisleri ve cüzdan doğrulamasını, `src/domain/` plan değerlendirmesini ve çıkış hesaplarını içerir.
- `src/storage/` plan işlemlerini ve Durable Object’i, `test/` ise testleri içerir.

## Yerel geliştirme

Node.js 22.19 veya üzeriyle `server/` dizininde:

```sh
npm ci
npm run typecheck
npm test
npm run dev
```

Wrangler yerelde 3000 portunu ve simüle edilen Durable Object depolamasını kullanır. Android uygulaması varsayılan olarak canlı Worker’a bağlanır. Yerel emülatör için `-PapiBaseUrl=http://10.0.2.2:3000` kullan. Ayarlar için `.env.example` dosyasını örnek al. Yerel `.env` veya `.dev.vars` dosyasına anahtar eklenebilir.

Cron tetikleyicisini yerelde denemek için `npm run dev -- --test-scheduled` çalıştır ve `http://localhost:3000/__scheduled` adresini aç.

Likidite değişimi, takip edilen tokenın ana havuzunda kaydedilen USD rezervlerini karşılaştırır. Yaklaşık altı saat öncesine ait ölçüm bulunana kadar `liquidityChange6hPct` alanı `null` döner. Bayat veri veya alınamayan Jupiter teklifi üzerinden yeni fiyat ve çıkış maliyeti uyarısı üretilmez.

Önceki Node sürümünde oluşturulmuş `data/plans.json` dosyaları ayrı bir depodur. Worker, mevcut Durable Object verilerini kullanır.

## Yayın

Worker ayarları `wrangler.jsonc` içindedir. `COINGECKO_API_KEY`, `JUPITER_API_KEY` ve varsa `FIREBASE_SERVICE_ACCOUNT_JSON` gibi hassas değerleri Wrangler secret olarak tanımla. `ADMIN_TOKEN` tanımlandığında `/admin/*` uçları mevcut `x-admin-token` başlığıyla çalışır. Release APK için gerçek HTTPS adresini `-PreleaseApiBaseUrl=...` ile ver.

## Firebase bildirimleri

Profildeki **Test push delivery** düğmesi `POST /preview/push` üzerinden yalnızca sabit bir demo uyarısı gönderir. `PREVIEW_LIMIT` cihaz ve IP başına dakikada iki isteğe izin verir. Test, kullanıcı planlarını ve kayıtlı cihaz listesini değiştirmez. Firebase’in isteği kabul etmesi tek başına telefonda gösterildiğini doğrulamaz.

Android uygulaması Firebase'deki `exyt-mobile` projesine `app.exitplan.mobile` paket adıyla kayıtlıdır. Android SDK yapılandırmasını repo kökünde `firebase apps:sdkconfig android --project exyt-mobile --out app/google-services.json` ile indirebilirsin. Bu dosya yerelde tutulur. Bildirim gönderme anahtarı Worker'ın `FIREBASE_SERVICE_ACCOUNT_JSON` secret'ıdır.

Bildirim izni verildiğinde uygulama cihaz token'ını aktif planla birlikte kaydeder. Mevcut bir plan için Profil'deki **Enable push alerts** seçeneğiyle de bu cihazı kaydedebilirsin.

Kişisel plan ve alarm okumaları ile plan ve cihaz yazma uçları SIWS oturumu gerektirir. Yerelde `.env` veya `.dev.vars` içine, yayında Worker secret olarak en az 32 baytlık rastgele `AUTH_SECRET` tanımla. Örneğin `openssl rand -hex 32` ile üret. Android, plan kaydederken veya silerken cüzdan imzasını ister ve kısa ömürlü oturumu bellekte saklar.

Çok tokenlı portföyler ve kalabalık cron turları için [Workers alt istek limitlerini](https://developers.cloudflare.com/workers/platform/limits/#subrequests) test et.

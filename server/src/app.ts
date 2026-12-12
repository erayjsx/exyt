import { Hono } from 'hono';
import { bodyLimit } from 'hono/body-limit';
import { config } from './config.ts';
import { withFetchContext } from './lib/http.ts';
import { InvalidRequest } from './lib/request-validation.ts';
import { adminRoutes } from './routes/admin.ts';
import type { ApiEnv } from './routes/context.ts';
import { portfolioRoutes } from './routes/portfolio.ts';
import { swapRoutes } from './routes/swaps.ts';
import { previewRoutes } from './routes/preview.ts';
import { walletRoutes } from './routes/wallet.ts';
import { isFcmConfigured } from './services/fcm.ts';

export const app = new Hono<ApiEnv>();

app.use('*', async (c, next) => {
  c.header('Cache-Control', 'no-store');
  await withFetchContext(next);
});
app.use('*', bodyLimit({
  maxSize: 256 * 1024,
  onError: (c) => c.json({ error: 'Request body too large' }, 413),
}));

app.onError((error, c) => {
  if (error instanceof InvalidRequest) return c.json({ error: error.message }, 400);
  return c.json({ error: error.message || 'Internal server error' }, 500);
});
app.notFound((c) => c.json({ error: 'Not found' }, 404));

const api = new Hono<ApiEnv>();
api.get('/health', async (c) => c.json({
  ok: true,
  coingeckoPlan: config.coingeckoPlan,
  fcmConfigured: isFcmConfigured(),
  armedPlans: (await c.env.store.listArmedPlans()).length,
}));

api.route('/', portfolioRoutes);
api.route('/', walletRoutes);
api.route('/', swapRoutes);
api.route('/', adminRoutes);
api.route('/', previewRoutes);

// Older APKs call the same endpoints without the /api prefix.
app.route('/api', api);
app.route('/', api);

import { timingSafeEqual } from 'node:crypto';
import { Hono } from 'hono';
import { config } from '../config.ts';
import { DEMO_TOKENS } from '../domain/demo.ts';
import { runWatcherTick } from '../domain/watcher.ts';
import { sendFcmAlert } from '../services/fcm.ts';
import { readJson, type ApiEnv } from './context.ts';

export const adminRoutes = new Hono<ApiEnv>();

adminRoutes.use('/admin/*', async (c, next) => {
  if (!config.adminToken) return c.json({ error: 'Not found' }, 404);
  const configured = Buffer.from(config.adminToken);
  const presented = Buffer.from(c.req.header('x-admin-token') || '');
  if (presented.length !== configured.length || !timingSafeEqual(presented, configured)) {
    return c.json({ error: 'Unauthorized' }, 401);
  }
  await next();
});

adminRoutes.post('/admin/tick', async (c) => {
  const summary = await runWatcherTick(c.env.store, { sendPushFn: sendFcmAlert });
  return c.json(summary);
});

adminRoutes.post('/admin/test-push', async (c) => {
  const body = await readJson(c);
  const { fcmToken: directToken, owner } = body;
  const fcmToken = typeof directToken === 'string' && directToken ? directToken
    : typeof owner === 'string' && owner ? await c.env.store.getDeviceToken(owner)
    : null;
  if (!fcmToken) return c.json({ error: 'fcmToken or registered owner is required' }, 400);

  const mint = typeof body.mint === 'string' && body.mint ? body.mint : DEMO_TOKENS[0].mint;
  const symbol = typeof body.symbol === 'string' && body.symbol ? body.symbol : 'SAMO';
  const pct = Number(body.pct || 25);
  const alert = {
    mint,
    symbol,
    suggestedSellPct: pct,
    severity: 'Critical',
    title: typeof body.title === 'string' && body.title ? body.title : `${symbol} liquidity fell 31% in 6h`,
    detail: typeof body.detail === 'string' && body.detail ? body.detail : `Exit cost reached 12.4% · Tap to sell ${pct}% with Seeker`,
  };
  const deepLink = `exyt://sell?mint=${mint}&pct=${pct}&reason=${encodeURIComponent(alert.title)}`;
  const pushResult = await sendFcmAlert({ fcmToken, alert, deepLink, preview: true });
  return c.json({ alert, deepLink, pushResult });
});

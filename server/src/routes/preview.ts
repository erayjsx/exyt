import { createHash } from 'node:crypto';
import { Hono } from 'hono';
import { DEMO_TOKENS } from '../domain/demo.ts';
import { sendFcmAlert } from '../services/fcm.ts';
import { readJson, type ApiEnv } from './context.ts';

export const previewRoutes = new Hono<ApiEnv>();

// Fixed demo only. Never resolve a wallet, store a token or accept custom content.
previewRoutes.post('/preview/push', async c => {
  const { fcmToken } = await readJson(c);
  if (typeof fcmToken !== 'string' || !/^[\w:-]{64,4096}$/.test(fcmToken)) {
    return c.json({ error: 'Invalid device token' }, 400);
  }
  const limiter = c.env.previewLimit;
  if (!limiter) return c.json({ error: 'Preview disabled' }, 503);
  const device = createHash('sha256').update(fcmToken).digest('hex');
  for (const key of ['ip:' + (c.req.header('CF-Connecting-IP') ?? 'local'), 'device:' + device]) {
    if (!(await limiter.limit({ key })).success) {
      return c.json({ error: 'Try again in one minute' }, 429);
    }
  }
  const { mint, fallbackSymbol: symbol } = DEMO_TOKENS[0];
  try {
    const result = await sendFcmAlert({
      fcmToken, preview: true, openSell: true,
      deepLink: 'exyt://sell?mint=' + mint + '&pct=25',
      alert: {
        title: 'Push test received', detail: 'Review a simulated 25% sale. No funds move.',
        suggestedSellPct: 25, mint, symbol, severity: 'Info',
      },
    });
    if (result.sent) return c.json({ accepted: true });
  } catch {
    // Do not pass provider errors or device identifiers back to callers.
  }
  return c.json({ error: 'Could not deliver test notification' }, 503);
});

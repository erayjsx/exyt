import { Hono, type Context } from 'hono';
import { normalizeDeviceToken, normalizePlanInput } from '../lib/request-validation.ts';
import { checkHasSgt, isValidSolanaAddress } from '../services/solana.ts';
import { createWalletChallenge, getAuthenticatedWallet, isWalletAuthConfigured, verifyWalletChallenge } from '../services/wallet-auth.ts';
import { readJson, type ApiEnv } from './context.ts';

export const walletRoutes = new Hono<ApiEnv>();

walletRoutes.use('/auth/*', async (c, next) => {
  if (!isWalletAuthConfigured()) return c.json({ error: 'Wallet verification is unavailable' }, 503);
  await next();
});

walletRoutes.post('/auth/challenge', async (c) => {
  const { owner } = await readJson(c);
  const challenge = createWalletChallenge(owner);
  if (!challenge) return c.json({ error: 'Valid wallet address is required' }, 400);
  return c.json(challenge);
});

walletRoutes.post('/auth/verify', async (c) => {
  const session = await verifyWalletChallenge(c.env.store, await readJson(c));
  if (!session) return c.json({ error: 'Wallet signature is invalid, expired, or already used' }, 401);
  return c.json(session);
});

function requireWallet(c: Context<ApiEnv>, owner: string) {
  if (!isWalletAuthConfigured()) return c.json({ error: 'Wallet verification is unavailable' }, 503);
  const wallet = getAuthenticatedWallet(c.req.header('Authorization'));
  if (!wallet) return c.json({ error: 'Verify your wallet to continue' }, 401);
  if (wallet !== owner) return c.json({ error: 'Wallet does not match the verified account' }, 403);
}

walletRoutes.put('/plans/:mint', async (c) => {
  const mint = c.req.param('mint');
  const body = await readJson(c);
  if (!isValidSolanaAddress(body.owner) || !isValidSolanaAddress(mint)) {
    return c.json({ error: 'Valid owner and mint are required' }, 400);
  }
  const authError = requireWallet(c, body.owner);
  if (authError) return authError;
  const plan = normalizePlanInput(body);
  const hasSgt = await checkHasSgt(body.owner);
  const saved = await c.env.store.upsertPlan({ owner: body.owner, mint, hasSgt, plan });
  return c.json({ plan: saved });
});

walletRoutes.delete('/plans/:mint', async (c) => {
  const mint = c.req.param('mint');
  const owner = c.req.query('owner') || '';
  if (!isValidSolanaAddress(owner) || !isValidSolanaAddress(mint)) {
    return c.json({ error: 'Valid owner and mint are required' }, 400);
  }
  const authError = requireWallet(c, owner);
  if (authError) return authError;
  const deleted = await c.env.store.deletePlan(owner, mint);
  return c.json({ deleted });
});

walletRoutes.post('/devices', async (c) => {
  const body = await readJson(c);
  if (!isValidSolanaAddress(body.owner)) {
    return c.json({ error: 'Valid owner is required' }, 400);
  }
  const authError = requireWallet(c, body.owner);
  if (authError) return authError;
  await c.env.store.registerDevice(body.owner, normalizeDeviceToken(body.fcmToken));
  return c.json({ registered: true });
});

walletRoutes.get('/alerts', async (c) => {
  const owner = c.req.query('owner') || '';
  if (!isValidSolanaAddress(owner)) {
    return c.json({ error: 'Valid ?owner= is required' }, 400);
  }
  return c.json({ alerts: await c.env.store.getAlerts(owner) });
});

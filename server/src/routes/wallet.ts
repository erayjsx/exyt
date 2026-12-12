import { Hono, type Context } from 'hono';
import { InvalidRequest, normalizeDeviceToken, normalizePlanInput } from '../lib/request-validation.ts';
import {
  checkHasSgt,
  getSkrBalance,
  hasUnlimitedPlanAccess,
  isValidSolanaAddress,
  parseSkrDomainLabel,
  resolveAddressForSkrDomain,
  resolveSkrDomainStrict,
} from '../services/solana.ts';
import { createWalletChallenge, getAuthenticatedWallet, isWalletAuthConfigured, verifyWalletChallenge, walletDomain } from '../services/wallet-auth.ts';
import { readJson, type ApiEnv } from './context.ts';

function deviceKey(value: unknown) {
  if (value === undefined) return undefined; // v1.2.2 clients
  if (typeof value !== 'string' || !/^[a-f0-9]{64}$/.test(value)) throw new InvalidRequest('Invalid device key');
  return value;
}

export const walletRoutes = new Hono<ApiEnv>();

walletRoutes.use('/auth/*', async (c, next) => {
  if (!isWalletAuthConfigured()) return c.json({ error: 'Wallet verification is unavailable' }, 503);
  await next();
});

walletRoutes.post('/auth/challenge', async (c) => {
  const { owner } = await readJson(c);
  const domain = walletDomain(c.req.url);
  if (!domain) return c.json({ error: 'Unsupported wallet domain' }, 400);
  const challenge = createWalletChallenge(owner, Date.now(), domain);
  if (!challenge) return c.json({ error: 'Valid wallet address is required' }, 400);
  return c.json(challenge);
});

walletRoutes.post('/auth/verify', async (c) => {
  const domain = walletDomain(c.req.url);
  if (!domain) return c.json({ error: 'Unsupported wallet domain' }, 400);
  const session = await verifyWalletChallenge(c.env.store, await readJson(c), Date.now(), domain);
  if (!session) return c.json({ error: 'Wallet signature is invalid, expired, or already used' }, 401);
  return c.json(session);
});

function requireWallet(c: Context<ApiEnv>, owner: string) {
  if (!isWalletAuthConfigured()) return c.json({ error: 'Wallet verification is unavailable' }, 503);
  const wallet = getAuthenticatedWallet(c.req.header('Authorization'), c.req.url);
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
  const [hasSgt, skrBalance] = await Promise.all([
    checkHasSgt(body.owner),
    getSkrBalance(body.owner),
  ]);
  const hasUnlimitedPlans = hasUnlimitedPlanAccess(hasSgt, skrBalance);
  const saved = await c.env.store.upsertPlan({
    owner: body.owner,
    mint,
    hasSgt,
    hasUnlimitedPlans,
    deviceKey: deviceKey(body.deviceKey),
    plan,
  });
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
  await c.env.store.registerDevice(body.owner, normalizeDeviceToken(body.fcmToken), deviceKey(body.deviceKey));
  return c.json({ registered: true });
});

walletRoutes.post('/devices/revoke', async c => {
  const body = await readJson(c);
  const key = deviceKey(body.deviceKey);
  if (!isValidSolanaAddress(body.owner) || !key) throw new InvalidRequest('Owner and device key required');
  await c.env.store.revokeDevice(body.owner, key);
  return c.json({ ok: true });
});

walletRoutes.get('/alerts', async (c) => {
  const owner = c.req.query('owner') || '';
  if (!isValidSolanaAddress(owner)) {
    return c.json({ error: 'Valid ?owner= is required' }, 400);
  }
  const authError = requireWallet(c, owner);
  if (authError) return authError;
  return c.json({ alerts: await c.env.store.getAlerts(owner) });
});

walletRoutes.post('/skr/resolve-domain', async (c) => {
  const body = await readJson(c);
  if (typeof body.domain !== 'string' || !body.domain.trim()) {
    return c.json({ error: 'Domain name is required' }, 400);
  }
  const label = parseSkrDomainLabel(body.domain);
  if (!label) {
    return c.json({ error: 'Not a valid .skr domain' }, 400);
  }
  try {
    const resolvedOwner = await resolveAddressForSkrDomain(label);
    if (!resolvedOwner) {
      return c.json({ error: 'Domain not found' }, 404);
    }
    return c.json({ domain: `${label}.skr`, address: resolvedOwner });
  } catch {
    return c.json({ error: 'Resolution temporarily unavailable' }, 503);
  }
});

walletRoutes.post('/skr/resolve-address', async (c) => {
  const body = await readJson(c);
  if (!isValidSolanaAddress(body.address)) {
    return c.json({ error: 'Invalid wallet address' }, 400);
  }
  try {
    const domain = await resolveSkrDomainStrict(body.address);
    if (!domain) {
      return c.json({ error: 'No .skr domain found for this address' }, 404);
    }
    return c.json({ domain, address: body.address });
  } catch {
    return c.json({ error: 'Resolution temporarily unavailable' }, 503);
  }
});

import assert from 'node:assert/strict';
import { generateKeyPairSync, sign } from 'node:crypto';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { getAddressDecoder } from '@solana/kit';
import { createSignInMessage } from '@solana/wallet-standard-util';
import { app } from '../src/app.ts';
import { config } from '../src/config.ts';
import { FilePlanStorage } from './support/file-plan-storage.ts';
import { PlansStore } from '../src/storage/plans.ts';
import { createWalletChallenge, verifyWalletChallenge } from '../src/services/wallet-auth.ts';

function testWallet() {
  const keys = generateKeyPairSync('ed25519');
  const raw = keys.publicKey.export({ format: 'der', type: 'spki' }).subarray(-32);
  return { owner: getAddressDecoder().decode(raw), privateKey: keys.privateKey };
}

type Challenge = NonNullable<ReturnType<typeof createWalletChallenge>>;

function makeProof(wallet: ReturnType<typeof testWallet>, { challenge, payload }: Challenge) {
  const signedMessage = createSignInMessage(payload);
  const signature = sign(null, signedMessage, wallet.privateKey);
  return {
    challenge,
    signedMessage: Buffer.from(signedMessage).toString('base64'),
    signature: signature.toString('base64'),
  };
}

test('SIWS proves wallet ownership once and protects plan and device writes', async (t) => {
  config.authSecret = 'fixture-auth-secret-for-wallet-verification';
  const directory = mkdtempSync(join(tmpdir(), 'exyt-auth-'));
  t.after(() => rmSync(directory, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(directory));
  const wallet = testWallet();
  const otherWallet = testWallet();
  config.sgtAllowlist.add(wallet.owner);

  function request(path: string, method: string, body?: unknown, token?: string) {
    return app.request(path, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    }, { store });
  }

  assert.equal((await request('/devices', 'POST', { owner: wallet.owner, fcmToken: 'test' })).status, 401);
  const issued = await request('/auth/challenge', 'POST', { owner: wallet.owner });
  assert.equal(issued.status, 200);
  const challenge = await issued.json<Challenge>();
  assert.equal(challenge.payload.uri, 'https://exyt.erayjs.com');
  assert.equal(challenge.payload.domain, 'exyt.erayjs.com');
  const wrongProof = makeProof(otherWallet, challenge);
  assert.equal((await request('/auth/verify', 'POST', wrongProof)).status, 401);

  const proof = makeProof(wallet, challenge);
  const outcomes = await Promise.all([
    request('/auth/verify', 'POST', proof),
    request('/auth/verify', 'POST', proof),
  ]);
  assert.deepEqual(outcomes.map((response) => response.status).sort(), [200, 401]);
  const verified = outcomes.find((response) => response.ok);
  assert.ok(verified);
  const { token } = await verified.json<{ token: string }>();
  assert.equal((await request('/devices', 'POST', { owner: otherWallet.owner, fcmToken: 'test' }, token)).status, 403);
  assert.equal((await request('/devices', 'POST', { owner: wallet.owner, fcmToken: 'test' }, token)).status, 200);
  assert.equal(store.getDeviceToken(wallet.owner), 'test');
  const deviceKey = 'a'.repeat(64);
  const registration = { owner: wallet.owner, fcmToken: 'device-2', deviceKey };
  assert.equal((await request('/devices', 'POST', registration, token)).status, 200);
  assert.equal((await request('/devices/revoke', 'POST', { owner: wallet.owner })).status, 400);
  await request('/devices/revoke', 'POST', { owner: wallet.owner, deviceKey: 'b'.repeat(64) });
  assert.equal(store.getDeviceToken(wallet.owner), 'device-2');
  assert.equal((await request('/devices/revoke', 'POST', { owner: wallet.owner, deviceKey })).status, 200);
  assert.equal(store.getDeviceToken(wallet.owner), null);

  assert.equal((await request(`/alerts?owner=${wallet.owner}`, 'GET')).status, 401);
  assert.equal((await request(`/alerts?owner=${otherWallet.owner}`, 'GET', undefined, token)).status, 403);
  assert.equal((await request(`/alerts?owner=${wallet.owner}`, 'GET', undefined, token)).status, 200);
  const planPath = `/plans/${otherWallet.owner}`;
  assert.equal((await request(planPath, 'PUT', { owner: otherWallet.owner }, token)).status, 403);
  for (const invalid of [
    { armed: 'false' },
    { maxExitCostPct: 101 },
    { defaultSellPct: 0 },
    { triggerMode: 'unknown' },
    { takeProfitSteps: [null] },
  ]) {
    assert.equal((await request(planPath, 'PUT', { owner: wallet.owner, ...invalid }, token)).status, 400);
  }
  assert.equal(store.getPlan(wallet.owner, otherWallet.owner), null);
  assert.equal((await request(planPath, 'PUT', { owner: wallet.owner }, token)).status, 200);
  assert.equal((await request(`${planPath}?owner=${wallet.owner}`, 'DELETE')).status, 401);
  assert.equal((await request(`${planPath}?owner=${wallet.owner}`, 'DELETE', undefined, token)).status, 200);

  const now = Date.now();
  const expiredChallenge = createWalletChallenge(wallet.owner, now - 5 * 60_000);
  assert.ok(expiredChallenge);
  const expired = makeProof(wallet, expiredChallenge);
  assert.equal(await verifyWalletChallenge(store, expired, now), null);
});

test('signed plan, watcher, alert inbox, cooldown and device revocation work together', async t => {
  const { runWatcherTick } = await import('../src/domain/watcher.ts');
  const { createHash } = await import('node:crypto');
  const dir = mkdtempSync(join(tmpdir(), 'exyt-alert-flow-'));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(dir));
  const wallet = testWallet();
  const { owner } = wallet;
  const mint = '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU';
  const deviceKey = 'd'.repeat(64);
  config.authSecret = 'fixture-auth-secret-for-wallet-verification';
  config.sgtAllowlist.add(owner);
  t.after(() => { config.sgtAllowlist.delete(owner); });
  t.mock.method(globalThis, 'fetch', async (input: string, init?: RequestInit) => {
    const url = new URL(input);
    if (url.href === new URL(config.solanaRpcUrl).href) {
      const { params } = JSON.parse(init?.body as string);
      const value = params[1].programId?.startsWith('Tokenkeg') ? [
        { account: { data: { parsed: { info: { mint, tokenAmount: { decimals: 6, amount: '100000000' } } } } } },
      ] : [];
      return Response.json({ result: { value } });
    }
    if (url.href.startsWith(config.jupiterBaseUrl)) return Response.json({ outAmount: '88000000' });
    if (url.pathname.endsWith('/simple/price')) return Response.json({ 'usd-coin': { usd: 1 } });
    if (url.pathname.endsWith('/tokens/' + mint)) return Response.json({ data: { attributes: { symbol: 'SAMO', price_usd: '1' } } });
    return Response.json({ data: [] });
  });
  const challenge = createWalletChallenge(owner)!;
  const session = await verifyWalletChallenge(store, makeProof(wallet, challenge));
  assert.ok(session);
  const headers = { Authorization: 'Bearer ' + session.token, 'Content-Type': 'application/json' };
  const result = await app.request('/plans/' + mint, {
    method: 'PUT', headers,
    body: JSON.stringify({ owner, maxExitCostPct: 10, fcmToken: 'fixture-phone', deviceKey }),
  }, { store });
  assert.equal(result.status, 200);
  const nowMs = Date.now();
  const messages: import('../src/services/fcm.ts').PushMessage[] = [];
  const sendPushFn = async (m: import('../src/services/fcm.ts').PushMessage) => { messages.push(m); };
  assert.equal((await runWatcherTick(store, { nowMs, sendPushFn })).triggered, 1);
  assert.equal(messages.length, 1);
  assert.equal(messages[0].walletTag, createHash('sha256').update(owner).digest('hex'));
  assert.ok(messages[0].deepLink.startsWith('exyt://sell?mint=' + mint + '&pct=25'));
  const inbox = await app.request('/alerts?owner=' + owner, { headers }, { store });
  assert.equal((await inbox.json<{ alerts: unknown[] }>()).alerts.length, 1);
  assert.equal((await runWatcherTick(store, { nowMs: nowMs + 300000, sendPushFn })).triggered, 0);
  await app.request('/devices/revoke', { method: 'POST', body: JSON.stringify({ owner, deviceKey }) }, { store });
  assert.equal((await runWatcherTick(store, { nowMs: nowMs + 3600001, sendPushFn })).triggered, 1);
  assert.equal(messages.length, 1);
});

test('legacy and v1.2.6 use separate SIWS origins with the same wallet store', async t => {
  config.authSecret = 'fixture-auth-secret-for-wallet-verification';
  const directory = mkdtempSync(join(tmpdir(), 'exyt-domains-'));
  t.after(() => rmSync(directory, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(directory));
  const wallet = testWallet();
  const legacy = 'https://exyt-api.erayjs.workers.dev';
  const current = 'https://exyt.erayjs.com/api';
  const post = (url: string, data: unknown) => app.request(url, {
    method: 'POST', body: JSON.stringify(data), headers: { 'Content-Type': 'application/json' },
  }, { store });
  const owner = wallet.owner;
  assert.equal((await post('https://other.example/api/auth/challenge', { owner })).status, 400);
  for (const [base, other] of [[current, legacy], [legacy, current]]) {
    const response = await post(base + '/auth/challenge', { owner });
    assert.equal(response.status, 200);
    const challenge = await response.json<Challenge>();
    assert.equal(challenge.payload.uri, new URL(base).origin);
    assert.equal(challenge.payload.domain, new URL(base).hostname);
    const proof = makeProof(wallet, challenge);
    assert.equal((await post(other + '/auth/verify', proof)).status, 401);
    const session = await post(base + '/auth/verify', proof);
    assert.equal(session.status, 200);
    const { token } = await session.json<{ token: string }>();
    const inbox = (url: string) => app.request(url + '/alerts?owner=' + owner,
      { headers: { Authorization: 'Bearer ' + token } }, { store });
    assert.equal((await inbox(base)).status, 200);
    assert.equal((await inbox(other)).status, 401);
  }
});

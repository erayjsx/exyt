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
  assert.equal(challenge.payload.uri, 'https://exyt-api.erayjs.workers.dev');
  assert.equal(challenge.payload.domain, 'exyt-api.erayjs.workers.dev');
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

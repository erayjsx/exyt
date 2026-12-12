import assert from 'node:assert/strict';
import test from 'node:test';
import { app } from '../src/app.ts';
import { executeJupiterOrder, getJupiterOrder } from '../src/services/jupiter.ts';

const address = '11111111111111111111111111111111';

test('invalid order and transaction shapes are rejected before Jupiter is called', async () => {
  async function post(path: string, body: unknown) {
    return app.request(path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
  }

  const validFields = { inputMint: address, taker: address };
  for (const amount of ['-1', '42.2', '18446744073709551616', 9007199254740992, 0, {}]) {
    const result = await post('/order', { ...validFields, amount });
    assert.equal(result.status, 400);
    const { error } = await result.json<{ error: string }>();
    assert.match(error, /positive raw token amount/);
  }
  assert.equal((await post('/order', { ...validFields, amount: '1', outputMint: [] })).status, 400);
  assert.equal((await post('/execute', { requestId: [], signedTransaction: 'AAAA' })).status, 400);
  assert.equal((await post('/execute', { requestId: 'req', signedTransaction: 'not base64' })).status, 400);
  assert.equal((await post('/execute', { requestId: 'req', signedTransaction: 'AAAA', lastValidBlockHeight: '0' })).status, 400);
});

test('Jupiter orders exclude RFQ and execution keeps the original block height', async () => {
  const quoteFetch: typeof fetch = async (input) => {
    const url = new URL(String(input));
    assert.equal(url.searchParams.get('excludeRouters'), 'jupiterz');
    assert.equal(url.searchParams.get('maxSupportedTransactionVersion'), '0');
    return Response.json({ outAmount: '5000000' });
  };
  await getJupiterOrder({ inputMint: address, amount: '100', fetchImpl: quoteFetch });
  await getJupiterOrder({ inputMint: address, amount: '100', taker: address, fetchImpl: quoteFetch });

  const submitFetch: typeof fetch = async (_input, init) => {
    assert.deepEqual(JSON.parse(String(init?.body)), {
      requestId: 'fixture-order', signedTransaction: 'AAAA', lastValidBlockHeight: '12345',
    });
    return Response.json({ status: 'Success' });
  };
  await executeJupiterOrder({
    requestId: 'fixture-order', signedTransaction: 'AAAA', lastValidBlockHeight: '12345', fetchImpl: submitFetch,
  });
});

test('invalid .skr domain and address resolution inputs return 400 before RPC', async () => {
  async function post(path: string, body: unknown) {
    return app.request(path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
  }

  for (const domain of ['', '   ', 'sub.alice.skr', 'alice.sol', '.skr']) {
    const res = await post('/skr/resolve-domain', { domain });
    assert.equal(res.status, 400, `expected 400 for domain "${domain}"`);
  }

  for (const badAddress of ['', 'not-a-solana-address', 123, null]) {
    const res = await post('/skr/resolve-address', { address: badAddress });
    assert.equal(res.status, 400, `expected 400 for address "${String(badAddress)}"`);
  }
});

test('missing or unrelated pool metadata never proves revoked authorities', async () => {
  const { getTokenSecurity } = await import('../src/services/coingecko.ts');
  const missing = await getTokenSecurity('missing', null, async () => new Response('', { status: 403 }));
  assert.equal(missing.mintAuthorityActive, null);
  assert.equal(missing.gtScore, null);
  const info = async () => Response.json({ data: [{ attributes: { address: 'Exact', mint_authority: 'no', freeze_authority: 'yes' } }] });
  assert.equal((await getTokenSecurity('exact', 'pool', info)).freezeAuthorityActive, null);
  const match = await getTokenSecurity('Exact', 'pool', info);
  assert.equal(match.mintAuthorityActive, false);
  assert.equal(match.freezeAuthorityActive, true);
});

test('preview rejects invalid destinations and stops before FCM on quota exhaustion', async () => {
  const post = (fcmToken: string) => app.request('/preview/push', {
    method: 'POST', body: JSON.stringify({ fcmToken }),
  }, { previewLimit: { limit: async () => ({ success: false }) } });
  assert.equal((await post('/topics/all')).status, 400);
  assert.equal((await post('a'.repeat(150))).status, 429);
});

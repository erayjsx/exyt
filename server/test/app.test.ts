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

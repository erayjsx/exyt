import test from 'node:test';
import assert from 'node:assert/strict';
import { mapWithConcurrency, resilientFetch } from '../src/lib/http.ts';

test('resilientFetch retries on 429/5xx and succeeds', async () => {
  let attempts = 0;
  const fakeFetch = async () => {
    attempts += 1;
    if (attempts < 3) {
      return new Response('rate limited', { status: 429, headers: { 'retry-after': '0' } });
    }
    return new Response(JSON.stringify({ ok: true }), { status: 200 });
  };
  const res = await resilientFetch('https://example.test/api', {}, { retries: 2, fetchImpl: fakeFetch });
  assert.equal(res.status, 200);
  assert.equal(attempts, 3);
});

test('mapWithConcurrency bounds parallel workers and preserves order', async () => {
  let active = 0;
  let maxActive = 0;
  const out = await mapWithConcurrency([1, 2, 3, 4, 5, 6], 2, async (n) => {
    active += 1;
    maxActive = Math.max(maxActive, active);
    await new Promise((r) => setTimeout(r, 10));
    active -= 1;
    return n * 10;
  });
  assert.deepEqual(out, [10, 20, 30, 40, 50, 60]);
  assert.ok(maxActive <= 2, `expected <= 2 concurrent workers, got ${maxActive}`);
});

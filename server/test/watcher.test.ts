import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { config } from '../src/config.ts';
import { FilePlanStorage } from './support/file-plan-storage.ts';
import { PlansStore } from '../src/storage/plans.ts';
import { normalizePlanInput } from '../src/lib/request-validation.ts';
import { runWatcherTick } from '../src/domain/watcher.ts';
import type { PushMessage } from '../src/services/fcm.ts';

test('watcher uses measured reserve decline and records the alert once', async (t) => {
  const directory = mkdtempSync(join(tmpdir(), 'exyt-watcher-'));
  t.after(() => rmSync(directory, { recursive: true, force: true }));

  const store = new PlansStore(new FilePlanStorage(directory));
  const owner = '11111111111111111111111111111111';
  const mint = '7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU';
  const poolAddress = 'pool-fixture';
  const nowMs = Date.now();
  store.upsertPlan({
    owner, mint, plan: normalizePlanInput({
      maxExitCostPct: 100, liquidityDropPct: 25, whaleAlertEnabled: false, triggerMode: 'AlertOnly',
    }),
  });
  store.registerDevice(owner, 'fixture-device');
  store.recordLiquidity(poolAddress, 1000, nowMs - 6 * 3_600_000 - 60_000);

  t.mock.method(globalThis, 'fetch', async (input: string, options?: RequestInit) => {
    const url = new URL(input);
    if (url.href === new URL(config.solanaRpcUrl).href) {
      assert.equal(typeof options?.body, 'string');
      const { params } = JSON.parse(options?.body as string);
      const balances = params[1].programId.startsWith('Tokenkeg')
        ? [{ account: { data: { parsed: { info: { mint, tokenAmount: { amount: '100000000', decimals: 6 } } } } } }]
        : [];
      return Response.json({ result: { value: balances } });
    }
    if (url.href.startsWith(config.jupiterBaseUrl)) return Response.json({ outAmount: '65000000' });
    if (url.pathname.endsWith('/simple/price')) return Response.json({ 'usd-coin': { usd: 1 } });
    if (url.pathname.endsWith('/top_holders')) return Response.json({ data: [] });
    if (url.pathname.endsWith('/pools')) return Response.json({
      data: [{ attributes: { address: poolAddress, reserve_in_usd: '600', price_change_percentage: { h6: '-80' } } }],
    });
    if (url.pathname.endsWith('/tokens/' + mint)) return Response.json({
      data: { attributes: { symbol: 'SAMO', price_usd: '1' } },
    });
    assert.fail('Unexpected provider request: ' + url.href);
  });

  const pushes: PushMessage[] = [];
  const sendPushFn = async (message: PushMessage) => { pushes.push(message); };
  assert.deepEqual(await runWatcherTick(store, { nowMs, sendPushFn }), { checked: 1, triggered: 1 });
  assert.match(store.getAlerts(owner)[0].title, /liquidity fell 40%/);
  assert.deepEqual(await runWatcherTick(store, { nowMs, sendPushFn }), { checked: 1, triggered: 0 });
  assert.equal(store.getAlerts(owner).length, 1);
  assert.equal(pushes.length, 1);
  assert.equal(pushes[0].deepLink, 'exyt://alerts');
  assert.equal(pushes[0].openSell, false);
});

test('delivery retry survives restart and is independent of rule cooldown', t => {
  const dir = mkdtempSync(join(tmpdir(), 'exyt-push-'));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(dir));
  const plan = store.upsertPlan({ owner: 'a', mint: 'm', plan: normalizePlanInput({ maxExitCostPct: 5 }) });
  store.registerDevice('a', 'device');
  const now = Date.now();
  store.recordObservation('a', 'm', plan.updatedAt, { exitCost100Pct: 12 }, now);
  const [first] = store.claimDeliveries(now);
  const resumed = new PlansStore(new FilePlanStorage(dir));
  assert.deepEqual(resumed.claimDeliveries(now + 1), []);
  assert.equal(resumed.claimDeliveries(now + 300000)[0].key, first.key);
  resumed.acknowledgeDelivery(first.key);
  assert.deepEqual(resumed.claimDeliveries(now + 600000), []);
  assert.equal(resumed.getAlerts('a').length, 1);
});

test('demo history stores one measured point per five minutes', t => {
  const dir = mkdtempSync(join(tmpdir(), 'exyt-history-'));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(dir));
  store.recordDemoCost('m', 300000, 7);
  store.recordDemoCost('m', 300002, 6);
  store.recordDemoCost('m', 600000, NaN);
  assert.deepEqual(store.getCostHistory('demo','m'), [{ ts: 300000, costPct: 7 }]);
});

import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { emptyPlanState, FilePlanStorage } from './support/file-plan-storage.ts';
import { PlansStore } from '../src/storage/plans.ts';

test('existing Node plans survive the adapter migration and observation writes are idempotent', (t) => {
  const directory = mkdtempSync(join(tmpdir(), 'exyt-plans-'));
  t.after(() => rmSync(directory, { recursive: true, force: true }));

  const owner = 'owner';
  const mint = 'mint';
  const now = Date.now();
  const legacyPlan = {
    owner, mint, armed: true, maxExitCostPct: 10, defaultSellPct: 25, updatedAt: now - 1,
  };
  const state = {
    ...emptyPlanState(),
    plans: { [`${owner}:${mint}`]: legacyPlan },
    devices: { [owner]: 'test-fcm-token' },
  };
  writeFileSync(join(directory, 'plans.json'), JSON.stringify(state));

  const store = new PlansStore(new FilePlanStorage(directory));
  const metrics = { symbol: 'TOKEN', exitCost100Pct: 15 };
  const { alerts, fcmToken } = store.recordObservation(owner, mint, now - 1, metrics, now);
  assert.equal(alerts.length, 1);
  assert.equal(fcmToken, 'test-fcm-token');

  const reopened = new PlansStore(new FilePlanStorage(directory));
  assert.deepEqual(reopened.recordObservation(owner, mint, now - 1, metrics, now).alerts, []);
  assert.deepEqual(reopened.getAlerts(owner), alerts);
  assert.deepEqual(reopened.getCostHistory(owner, mint), [{ ts: now, costPct: 15 }]);
  assert.equal(reopened.deletePlan(owner, mint), true);
  assert.deepEqual(reopened.recordObservation(owner, mint, now - 1, metrics, now + 1).alerts, []);
});

test('liquidity compares the same pool against a recent six-hour baseline', (t) => {
  const directory = mkdtempSync(join(tmpdir(), 'exyt-liquidity-'));
  t.after(() => rmSync(directory, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(directory));
  const now = 1_800_000_000_000;
  const hours = (count: number) => count * 3_600_000;

  assert.equal(store.recordLiquidity('pool-a', 1000, now - hours(7)), null);
  assert.equal(store.getLiquidityChange('pool-a', 650, now), null);
  assert.equal(store.recordLiquidity('pool-a', 1000, now - hours(6)), null);
  assert.equal(store.recordLiquidity('pool-b', 650, now), null);
  assert.equal(store.recordLiquidity('pool-a', 650, now), -35);
  assert.equal(store.recordLiquidity('pool-a', 630, now + 60_000), -37);

  const reopened = new PlansStore(new FilePlanStorage(directory));
  assert.equal(reopened.getLiquidityChange('pool-a', 0, now), -100);
  assert.equal(reopened.getLiquidityChange('pool-b', 650, now), null);
  assert.equal(reopened.getLiquidityChange('pool-a', 325, now + hours(6)), -50);
  assert.equal(reopened.recordLiquidity('pool-a', null, now + 1), null);
});

import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import test from 'node:test';
import { emptyPlanState, FilePlanStorage } from './support/file-plan-storage.ts';
import { normalizePlanInput } from '../src/lib/request-validation.ts';
import { hasUnlimitedPlanAccess } from '../src/services/solana.ts';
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

test('Seeker Genesis Token or $SKR balance unlocks unlimited armed plans', (t) => {
  const directory = mkdtempSync(join(tmpdir(), 'exyt-skr-tier-'));
  t.after(() => rmSync(directory, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(directory));
  const owner = 'owner-wallet';
  const plan = normalizePlanInput({ armed: true, maxExitCostPct: 10, defaultSellPct: 25 });

  assert.equal(hasUnlimitedPlanAccess(false, 0), false);
  assert.equal(hasUnlimitedPlanAccess(false, 99), false);
  assert.equal(hasUnlimitedPlanAccess(false, 100), true);
  assert.equal(hasUnlimitedPlanAccess(true, 0), true);

  // Free tier allows 2 armed plans by default
  store.upsertPlan({ owner, mint: 'mint-1', hasUnlimitedPlans: false, plan });
  store.upsertPlan({ owner, mint: 'mint-2', hasUnlimitedPlans: false, plan });
  assert.throws(
    () => store.upsertPlan({ owner, mint: 'mint-3', hasUnlimitedPlans: false, plan }),
    /Free tier supports up to 2 armed plans.*SKR/,
  );

  // Unlocking via $SKR balance (without SGT) allows the 3rd armed plan
  const saved = store.upsertPlan({ owner, mint: 'mint-3', hasSgt: false, hasUnlimitedPlans: true, plan });
  assert.equal(saved.mint, 'mint-3');
  assert.equal(saved.armed, true);
});

test('switching wallets isolates alerts and stale revocations cannot remove a new registration', t => {
  const dir = mkdtempSync(join(tmpdir(), 'exyt-devices-'));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const store = new PlansStore(new FilePlanStorage(dir));
  const plan = store.upsertPlan({
    owner: 'a', mint: 'm', deviceKey: 'a'.repeat(64), plan: normalizePlanInput({ fcmToken: 'phone' }),
  });
  store.recordObservation('a', 'm', plan.updatedAt, { exitCost100Pct: 20 }, Date.now());
  store.registerDevice('b', 'phone', 'b'.repeat(64));
  assert.equal(store.getDeviceToken('a'), null);
  assert.deepEqual(store.claimDeliveries(Date.now()), []);
  store.revokeDevice('b', 'a'.repeat(64));
  assert.equal(store.getDeviceToken('b'), 'phone');
  store.revokeDevice('b', 'b'.repeat(64));
  assert.equal(store.getDeviceToken('b'), null);
  assert.ok(store.getPlan('a', 'm')?.armed);
});

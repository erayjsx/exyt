import { DurableObject } from 'cloudflare:workers';
import type { RuleMetrics } from '../domain/rules.ts';
import { PlansStore, type PlanStore, type PlanUpdate, type StorageBuckets } from './plans.ts';

export class PlanStorage extends DurableObject<Env> implements PlanStore {
  private readonly store: PlansStore;

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    const { kv } = ctx.storage;
    this.store = new PlansStore({
      get: <K extends keyof StorageBuckets>(bucket: K, key: string) =>
        kv.get<StorageBuckets[K]>(`${bucket}:${key}`),
      put: (bucket, key, value) => kv.put(`${bucket}:${key}`, value),
      list: <K extends keyof StorageBuckets>(bucket: K, prefix = '') =>
        Array.from(kv.list<StorageBuckets[K]>({ prefix: `${bucket}:${prefix}` }), ([, value]) => value),
      delete: (bucket, key) => kv.delete(`${bucket}:${key}`),
      transaction: (callback) => ctx.storage.transactionSync(callback),
    });
  }

  getPlansForOwner(owner: string) { return this.store.getPlansForOwner(owner); }
  getPlan(owner: string, mint: string) { return this.store.getPlan(owner, mint); }
  listArmedPlans() { return this.store.listArmedPlans(); }
  upsertPlan(input: PlanUpdate) { return this.store.upsertPlan(input); }
  deletePlan(owner: string, mint: string) { return this.store.deletePlan(owner, mint); }
  registerDevice(owner: string, fcmToken: string, key?: string) { this.store.registerDevice(owner, fcmToken, key); }
  revokeDevice(owner: string, key: string) { this.store.revokeDevice(owner, key); }
  getDeviceToken(owner: string) { return this.store.getDeviceToken(owner); }
  recordDemoCost(mint: string, ts: number, cost: number) { this.store.recordDemoCost(mint, ts, cost); }
  claimDeliveries(now: number) { return this.store.claimDeliveries(now); }
  acknowledgeDelivery(key: string) { this.store.acknowledgeDelivery(key); }
  getCostHistory(owner: string, mint: string) { return this.store.getCostHistory(owner, mint); }

  getLiquidityChange(poolAddress: string | null, reserveUsd: number | null, nowMs?: number) {
    return this.store.getLiquidityChange(poolAddress, reserveUsd, nowMs);
  }

  recordLiquidity(poolAddress: string | null, reserveUsd: number | null, nowMs: number) {
    return this.store.recordLiquidity(poolAddress, reserveUsd, nowMs);
  }

  getAlerts(owner: string) { return this.store.getAlerts(owner); }

  consumeAuthNonce(nonce: string, expiresAt: number, nowMs: number) {
    return this.store.consumeAuthNonce(nonce, expiresAt, nowMs);
  }

  recordObservation(owner: string, mint: string, updatedAt: number, metrics: RuleMetrics, nowMs: number) {
    return this.store.recordObservation(owner, mint, updatedAt, metrics, nowMs);
  }
}

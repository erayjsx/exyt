import { createHash } from 'node:crypto';
import { config } from '../config.ts';
import { evaluateRules, type RuleAlert, type RuleMetrics } from '../domain/rules.ts';
import type { normalizePlanInput } from '../lib/request-validation.ts';

const MAX_HISTORY_POINTS = 288;
const MAX_ALERTS_PER_OWNER = 50;
const FIVE_MINUTES_MS = 5 * 60_000;
const SIX_HOURS_MS = 6 * 60 * 60_000;
const LIQUIDITY_BASELINE_TOLERANCE_MS = 30 * 60_000;

type PlanInput = ReturnType<typeof normalizePlanInput>;

export type StoredPlan = Omit<PlanInput, 'fcmToken'> & { owner: string; mint: string; updatedAt: number };

export interface PlanUpdate {
  owner: string;
  mint: string;
  hasSgt?: boolean;
  hasUnlimitedPlans?: boolean;
  plan: PlanInput;
  deviceKey?: string;
}

export interface StorageBuckets {
  plans: StoredPlan;
  devices: string;
  deviceOwners: string;
  deviceKeys: string;
  history: { ts: number; costPct: number }[];
  liquidity: { ts: number; reserveUsd: number }[];
  alerts: (RuleAlert & { id: string })[];
  pending: { owner: string; updatedAt: number; alert: RuleAlert & { id: string }; attempts: number; nextAt: number };
  cooldowns: number;
  authNonces: { nonce: string; expiresAt: number };
}

// The storage adapter supplies synchronous operations within a local transaction.
export interface PlanStorageAdapter {
  get<K extends keyof StorageBuckets>(bucket: K, key: string): StorageBuckets[K] | undefined;
  list<K extends keyof StorageBuckets>(bucket: K, prefix?: string): StorageBuckets[K][];
  put<K extends keyof StorageBuckets>(bucket: K, key: string, value: StorageBuckets[K]): void;
  delete(bucket: keyof StorageBuckets, key: string): boolean;
  transaction<T>(callback: () => T): T;
}

// Hono calls the same store methods in tests and through Durable Object RPC.
export type PlanStore = {
  [K in keyof PlansStore]: (...args: Parameters<PlansStore[K]>) =>
    ReturnType<PlansStore[K]> | Promise<ReturnType<PlansStore[K]>>;
};

function digest(value: string) {
  return createHash('sha256').update(value).digest('hex');
}

function validReserve(reserveUsd: number | null): reserveUsd is number {
  return typeof reserveUsd === 'number' && Number.isFinite(reserveUsd) && reserveUsd >= 0;
}

export class PlansStore {
  private readonly storage: PlanStorageAdapter;

  constructor(storage: PlanStorageAdapter) {
    this.storage = storage;
  }

  getPlansForOwner(owner: string) {
    return this.storage.list('plans', `${owner}:`);
  }

  getPlan(owner: string, mint: string) {
    return this.storage.get('plans', `${owner}:${mint}`) ?? null;
  }

  listArmedPlans() {
    return this.storage.list('plans').filter((plan) => plan.armed);
  }

  upsertPlan({ owner, mint, hasSgt = false, hasUnlimitedPlans = false, plan, deviceKey }: PlanUpdate) {
    return this.storage.transaction(() => {
      const key = `${owner}:${mint}`;
      const previous = this.getPlan(owner, mint);
      if (!previous && this.storage.list('plans').length >= config.maxPlansGlobal) {
        throw new Error('Server plan capacity reached');
      }
      const { fcmToken, ...settings } = plan;
      const { armed } = settings;
      const unlimited = hasUnlimitedPlans || hasSgt;
      if (armed && !previous?.armed && !unlimited) {
        const count = this.getPlansForOwner(owner).filter((candidate) => candidate.armed).length;
        if (count >= config.maxPlansFree) {
          throw new Error(
            `Free tier supports up to ${config.maxPlansFree} armed plans (Seeker Genesis or ${config.minSkrForPro}+ SKR holders get unlimited)`,
          );
        }
      }

      const record = {
        ...settings,
        owner,
        mint,
        entryPriceUsd: settings.entryPriceUsd || previous?.entryPriceUsd || 0,
        updatedAt: Date.now(),
      };
      this.storage.put('plans', key, record);
      if (fcmToken) this.bindDevice(owner, fcmToken, deviceKey);
      return record;
    });
  }

  deletePlan(owner: string, mint: string) {
    return this.storage.transaction(() => this.storage.delete('plans', `${owner}:${mint}`));
  }

  private removeDevice(owner: string) {
    const token = this.storage.get('devices', owner);
    if (token) {
      const id = digest(token);
      if (this.storage.get('deviceOwners', id) === owner) this.storage.delete('deviceOwners', id);
    }
    this.storage.delete('devices', owner);
    this.storage.delete('deviceKeys', owner);
    for (const item of this.storage.list('pending', owner + ':')) {
      this.storage.delete('pending', owner + ':' + item.alert.id);
    }
  }

  private bindDevice(owner: string, token: string, key?: string) {
    const id = digest(token);
    const previous = this.storage.get('deviceOwners', id);
    if (previous && previous !== owner) this.removeDevice(previous);
    const current = this.storage.get('devices', owner);
    if (current && current !== token) this.removeDevice(owner);
    this.storage.put('devices', owner, token);
    this.storage.put('deviceOwners', id, owner);
    if (key) this.storage.put('deviceKeys', owner, digest(key));
  }

  registerDevice(owner: string, fcmToken: string, key?: string) {
    this.storage.transaction(() => this.bindDevice(owner, fcmToken, key));
  }

  // A per-registration secret can only revoke its own binding after SIWS has expired.
  revokeDevice(owner: string, key: string) {
    this.storage.transaction(() => {
      if (this.storage.get('deviceKeys', owner) === digest(key)) this.removeDevice(owner);
    });
  }

  getDeviceToken(owner: string) {
    const token = this.storage.get('devices', owner);
    if (!token) return null;
    const bound = this.storage.get('deviceOwners', digest(token));
    return bound && bound !== owner ? null : token;
  }

  recordDemoCost(mint: string, ts: number, costPct: number) {
    if (!Number.isFinite(costPct)) return;
    this.storage.transaction(() => {
      const points = [...this.getCostHistory('demo', mint)];
      if (points.some(p => Math.floor(p.ts / FIVE_MINUTES_MS) === Math.floor(ts / FIVE_MINUTES_MS))) return;
      points.push({ ts, costPct });
      this.storage.put('history', `demo:${mint}`, points.sort((a,b) => a.ts - b.ts).slice(-MAX_HISTORY_POINTS));
    });
  }

  claimDeliveries(now: number) {
    return this.storage.transaction(() => this.storage.list('pending').flatMap(item => {
      const { owner, alert, updatedAt, attempts, nextAt } = item;
      const key = `${owner}:${alert.id}`;
      const plan = this.getPlan(owner, alert.mint);
      const fcmToken = this.getDeviceToken(owner);
      if (!plan?.armed || plan.updatedAt !== updatedAt || !fcmToken || now - alert.ts >= 900000) {
        this.storage.delete('pending', key);
        return [];
      }
      if (nextAt > now) return [];
      if (attempts >= 3) {
        this.storage.delete('pending', key);
        return [];
      }
      this.storage.put('pending', key, { ...item, attempts: attempts + 1, nextAt: now + FIVE_MINUTES_MS });
      return [{ key, alert, fcmToken, walletTag: digest(owner), openSell: plan.triggerMode === 'AlertAndSell' }];
    }));
  }

  acknowledgeDelivery(key: string) {
    this.storage.delete('pending', key);
  }

  getCostHistory(owner: string, mint: string) {
    return this.storage.get('history', `${owner}:${mint}`) ?? [];
  }

  getLiquidityChange(poolAddress: string | null, reserveUsd: number | null, nowMs = Date.now()) {
    if (typeof poolAddress !== 'string' || !poolAddress || !validReserve(reserveUsd)) return null;
    const history = this.storage.get('liquidity', poolAddress) ?? [];
    const cutoff = nowMs - SIX_HOURS_MS;
    const baseline = history.findLast((point) => point.ts <= cutoff);
    if (!baseline || baseline.ts < cutoff - LIQUIDITY_BASELINE_TOLERANCE_MS || baseline.reserveUsd <= 0) return null;
    return Math.round(((reserveUsd / baseline.reserveUsd) - 1) * 1000) / 10;
  }

  recordLiquidity(poolAddress: string | null, reserveUsd: number | null, nowMs: number) {
    if (typeof poolAddress !== 'string' || !poolAddress || !validReserve(reserveUsd)) return null;

    return this.storage.transaction(() => {
      const history = this.storage.get('liquidity', poolAddress) ?? [];
      const bucket = Math.floor(nowMs / FIVE_MINUTES_MS);
      if (!history.some((point) => Math.floor(point.ts / FIVE_MINUTES_MS) === bucket)) {
        const updated = [...history, { ts: nowMs, reserveUsd }].sort((a, b) => a.ts - b.ts);
        this.storage.put('liquidity', poolAddress, updated.slice(-MAX_HISTORY_POINTS));
      }
      return this.getLiquidityChange(poolAddress, reserveUsd, nowMs);
    });
  }

  getAlerts(owner: string) {
    return this.storage.get('alerts', owner) ?? [];
  }

  consumeAuthNonce(nonce: string, expiresAt: number, nowMs: number) {
    return this.storage.transaction(() => {
      if (expiresAt <= nowMs || this.storage.get('authNonces', nonce)) return false;
      for (const entry of this.storage.list('authNonces')) {
        if (entry.expiresAt <= nowMs) this.storage.delete('authNonces', entry.nonce);
      }
      this.storage.put('authNonces', nonce, { nonce, expiresAt });
      return true;
    });
  }

  recordObservation(owner: string, mint: string, expectedUpdatedAt: number, metrics: RuleMetrics, nowMs: number) {
    return this.storage.transaction(() => {
      const plan = this.getPlan(owner, mint);
      if (!plan?.armed || plan.updatedAt !== expectedUpdatedAt) return { alerts: [], fcmToken: null };

      const key = `${owner}:${mint}`;
      if (typeof metrics.exitCost100Pct === 'number' && Number.isFinite(metrics.exitCost100Pct)) {
        const history = this.getCostHistory(owner, mint);
        if (!history.some((point) => point.ts === nowMs)) {
          const updated = [...history, { ts: nowMs, costPct: metrics.exitCost100Pct }];
          updated.sort((a, b) => a.ts - b.ts);
          this.storage.put('history', key, updated.slice(-MAX_HISTORY_POINTS));
        }
      }

      const alerts = evaluateRules({
        plan,
        metrics,
        nowMs,
        getLastTriggeredMs: (ruleKey) => this.storage.get('cooldowns', `${key}:${ruleKey}`) ?? 0,
      }).map((alert) => ({ id: `${mint}-${alert.ruleKey}-${nowMs}`, ...alert }));

      for (const alert of alerts) {
        if (this.getDeviceToken(owner)) {
          this.storage.put('pending', `${owner}:${alert.id}`, {
            owner, updatedAt: plan.updatedAt, alert, attempts: 0, nextAt: nowMs,
          });
        }
        this.storage.put('cooldowns', `${key}:${alert.ruleKey}`, nowMs);
      }
      if (alerts.length) {
        const history = [...alerts].reverse().concat(this.getAlerts(owner));
        this.storage.put('alerts', owner, history.slice(0, MAX_ALERTS_PER_OWNER));
      }
      return { alerts, fcmToken: alerts.length ? this.getDeviceToken(owner) : null };
    });
  }
}

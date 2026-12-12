import fs from 'node:fs';
import path from 'node:path';
import type { PlanStorageAdapter, StorageBuckets } from '../../src/storage/plans.ts';

type PlanState = { [K in keyof StorageBuckets]: Record<string, StorageBuckets[K]> };

export function emptyPlanState(): PlanState {
  return { pending: {}, plans: {}, devices: {}, deviceKeys: {}, deviceOwners: {}, history: {}, liquidity: {}, alerts: {}, cooldowns: {}, authNonces: {} };
}

export class FilePlanStorage implements PlanStorageAdapter {
  private readonly dataDir: string;
  private readonly filePath: string;
  private state = emptyPlanState();

  constructor(dataDir: string) {
    this.dataDir = dataDir;
    this.filePath = path.join(dataDir, 'plans.json');
    if (fs.existsSync(this.filePath)) {
      this.state = { ...this.state, ...JSON.parse(fs.readFileSync(this.filePath, 'utf8')) };
    }
  }

  get<K extends keyof StorageBuckets>(bucket: K, key: string): StorageBuckets[K] | undefined {
    return this.state[bucket][key];
  }

  list<K extends keyof StorageBuckets>(bucket: K, prefix = ''): StorageBuckets[K][] {
    return Object.entries(this.state[bucket])
      .filter(([key]) => key.startsWith(prefix))
      .map(([, value]) => value);
  }

  put<K extends keyof StorageBuckets>(bucket: K, key: string, value: StorageBuckets[K]) {
    this.state[bucket] = { ...this.state[bucket], [key]: value };
  }

  delete<K extends keyof StorageBuckets>(bucket: K, key: string) {
    const entries = this.state[bucket];
    if (!Object.hasOwn(entries, key)) return false;
    const copy = { ...entries };
    delete copy[key];
    this.state[bucket] = copy;
    return true;
  }

  transaction<T>(callback: () => T): T {
    const previous = this.state;
    this.state = { ...previous };
    try {
      const result = callback();
      const buckets = Object.keys(previous) as (keyof StorageBuckets)[];
      if (buckets.some((bucket) => previous[bucket] !== this.state[bucket])) {
        fs.mkdirSync(this.dataDir, { recursive: true });
        const temp = `${this.filePath}.${process.pid}.tmp`;
        fs.writeFileSync(temp, JSON.stringify(this.state, null, 2), 'utf8');
        fs.renameSync(temp, this.filePath);
      }
      return result;
    } catch (error) {
      this.state = previous;
      throw error;
    }
  }
}

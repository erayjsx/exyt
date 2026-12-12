import type { Context } from 'hono';
import { InvalidRequest } from '../lib/request-validation.ts';
import type { PlanStore } from '../storage/plans.ts';

export type ApiEnv = { Bindings: { store: PlanStore; previewLimit?: { limit(input: {key: string}): Promise<{success: boolean}> } } };

export async function readJson(c: Context<ApiEnv>): Promise<Record<string, unknown>> {
  const body = await c.req.text();
  if (!body.trim()) return {};
  let parsed: unknown;
  try {
    parsed = JSON.parse(body);
  } catch {
    throw new InvalidRequest('Invalid JSON body');
  }
  if (parsed === null || typeof parsed !== 'object' || Array.isArray(parsed)) {
    throw new InvalidRequest('Expected a JSON object');
  }
  return parsed as Record<string, unknown>;
}

export class InvalidRequest extends Error {}

function numberInRange(value: unknown, label: string, min: number, max = Infinity) {
  if (typeof value !== 'number' || !Number.isFinite(value) || value < min || value > max) {
    throw new InvalidRequest(`Invalid ${label}`);
  }
  return value;
}

function boolean(value: unknown, label: string) {
  if (typeof value !== 'boolean') throw new InvalidRequest(`Invalid ${label}`);
  return value;
}

function sellPercent(value: unknown) {
  if (!Number.isInteger(value)) throw new InvalidRequest('Sell percentage must be an integer');
  return numberInRange(value, 'sell percentage', 1, 100);
}

export function normalizeDeviceToken(value: unknown) {
  if (typeof value !== 'string' || value.length > 4096 || !/^\S+$/.test(value)) {
    throw new InvalidRequest('Valid fcmToken is required');
  }
  return value;
}

export function normalizePlanInput(plan: Record<string, unknown>) {
  const steps = plan.takeProfitSteps ?? [];
  if (!Array.isArray(steps) || steps.length > 10) {
    throw new InvalidRequest('Expected up to 10 take-profit steps');
  }

  const takeProfitSteps = steps.map((step: unknown) => {
    if (!step || typeof step !== 'object' || Array.isArray(step)) {
      throw new InvalidRequest('Invalid take-profit step');
    }
    const { multiplier: rawMultiplier, sellPct, enabled } = step as Record<string, unknown>;
    const multiplier = numberInRange(rawMultiplier, 'take-profit multiplier', 1);
    if (multiplier <= 1) throw new InvalidRequest('Take-profit multiplier must be greater than 1');
    return {
      multiplier,
      sellPct: sellPercent(sellPct),
      enabled: boolean(enabled ?? true, 'take-profit enabled flag'),
    };
  });
  if (new Set(takeProfitSteps.map((step) => step.multiplier)).size !== takeProfitSteps.length) {
    throw new InvalidRequest('Take-profit multipliers must be unique');
  }

  const triggerMode = plan.triggerMode ?? 'AlertAndSell';
  if (triggerMode !== 'AlertOnly' && triggerMode !== 'AlertAndSell') {
    throw new InvalidRequest('Invalid trigger mode');
  }

  return {
    armed: boolean(plan.armed ?? true, 'armed flag'),
    maxExitCostPct: numberInRange(plan.maxExitCostPct ?? 10, 'exit cost threshold', 0, 100),
    liquidityDropPct: numberInRange(plan.liquidityDropPct ?? 25, 'liquidity drop threshold', 0, 100),
    whaleAlertEnabled: boolean(plan.whaleAlertEnabled ?? true, 'whale alert flag'),
    takeProfitSteps,
    defaultSellPct: sellPercent(plan.defaultSellPct ?? 25),
    triggerMode,
    entryPriceUsd: numberInRange(plan.entryPriceUsd ?? 0, 'entry price', 0),
    fcmToken: plan.fcmToken == null ? undefined : normalizeDeviceToken(plan.fcmToken),
  };
}

export function normalizeRawAmount(value: unknown) {
  const amount = typeof value === 'number' && Number.isSafeInteger(value) ? String(value) : value;
  if (typeof amount !== 'string' || !/^[1-9]\d{0,19}$/.test(amount) ||
      BigInt(amount) > 18_446_744_073_709_551_615n) {
    throw new InvalidRequest('Amount must be a positive raw token amount');
  }
  return amount;
}

export function validateExecution({ requestId, signedTransaction, lastValidBlockHeight }: Record<string, unknown>) {
  if (typeof requestId !== 'string' || requestId.length > 128 || !/^\S+$/.test(requestId)) {
    throw new InvalidRequest('A valid requestId is required');
  }
  if (typeof signedTransaction !== 'string' || signedTransaction.length > 4096 ||
      !/^[A-Za-z0-9+/]+={0,2}$/.test(signedTransaction) ||
      Buffer.from(signedTransaction, 'base64').toString('base64') !== signedTransaction) {
    throw new InvalidRequest('signedTransaction must be a base64-encoded transaction');
  }
  const blockHeight = lastValidBlockHeight == null ? undefined : normalizeRawAmount(lastValidBlockHeight);
  return { requestId, signedTransaction, lastValidBlockHeight: blockHeight };
}

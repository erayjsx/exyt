import { Hono } from 'hono';
import { normalizeRawAmount, validateExecution } from '../lib/request-validation.ts';
import { executeJupiterOrder, getJupiterOrder } from '../services/jupiter.ts';
import { isValidSolanaAddress } from '../services/solana.ts';
import { readJson, type ApiEnv } from './context.ts';

export const swapRoutes = new Hono<ApiEnv>();

swapRoutes.post('/order', async (c) => {
  const body = await readJson(c);
  if (!isValidSolanaAddress(body.inputMint) || !isValidSolanaAddress(body.taker) ||
      (body.outputMint !== undefined && !isValidSolanaAddress(body.outputMint))) {
    return c.json({ error: 'Valid inputMint, taker, and optional outputMint are required' }, 400);
  }
  const order = await getJupiterOrder({
    inputMint: body.inputMint,
    outputMint: body.outputMint,
    amount: normalizeRawAmount(body.amount),
    taker: body.taker,
  });
  return c.json(order);
});

swapRoutes.post('/execute', async (c) => {
  const result = await executeJupiterOrder(validateExecution(await readJson(c)));
  return c.json(result);
});

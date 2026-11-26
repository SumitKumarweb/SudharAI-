import type { NextRequest } from "next/server";
import { Errors, clientIp } from "./http";

/**
 * Sliding-window limiter kept in process memory. Fine for a single Render instance;
 * swap the Map for Redis/Upstash if you scale to multiple instances.
 */
export const TIERS = {
  auth: { limit: 15, windowMs: 60_000 },
  ai: { limit: 8, windowMs: 60_000 },
  read: { limit: 60, windowMs: 60_000 },
  write: { limit: 30, windowMs: 60_000 },
  payment: { limit: 3, windowMs: 60_000 },
  adminLogin: { limit: 10, windowMs: 60_000 },
} as const;
export type Tier = keyof typeof TIERS;

const g = globalThis as unknown as { _rl?: Map<string, number[]> };
const hits: Map<string, number[]> = (g._rl ??= new Map<string, number[]>());

export function checkRate(key: string, tier: Tier, now = Date.now()) {
  const { limit, windowMs } = TIERS[tier];
  const k = `${tier}:${key}`;
  const arr = (hits.get(k) ?? []).filter((t: number) => now - t < windowMs);
  if (arr.length >= limit) {
    const retryAfterSec = Math.max(1, Math.ceil((windowMs - (now - arr[0])) / 1000));
    hits.set(k, arr);
    throw Errors.rateLimited(retryAfterSec);
  }
  arr.push(now);
  hits.set(k, arr);
  if (hits.size > 50_000) for (const key of hits.keys()) { hits.delete(key); if (hits.size < 40_000) break; }
}

/** Limits by IP, and additionally by user when known. */
export function rateLimit(req: NextRequest, tier: Tier, userId?: string) {
  checkRate(`ip:${clientIp(req)}`, tier);
  if (userId) checkRate(`u:${userId}`, tier);
}

import { GoogleGenAI } from "@google/genai";
import type { ZodType } from "zod";
import { env } from "../env";
import { C } from "../db";
import { istDateKey } from "../util";
import type { AiUsageLog } from "../types";

export type ModelTier = "PRIMARY" | "ESCALATION";
export type Feature = AiUsageLog["feature"];

export class AiError extends Error {
  constructor(public kind: "TIMEOUT" | "INVALID_OUTPUT" | "PROVIDER", message: string) { super(message); }
}

let client: GoogleGenAI | null = null;
function ai() {
  if (!client) client = new GoogleGenAI({ apiKey: env.geminiKey });
  return client;
}

export interface CallOpts<T> {
  tier: ModelTier;
  feature: Feature;
  userId?: string | null;
  system: string;
  prompt: string;
  image?: { mimeType: string; base64: string } | null;
  schema: ZodType<T>;
  maxOutputTokens: number;
  timeoutMs?: number;
  /** Used only when AI_MOCK is on (local dev without a key). */
  mock: () => T;
}

/**
 * One JSON-mode Gemini call: strict output cap, hard timeout, Zod validation, and a row in
 * ai_usage_logs (tokens, latency, USD) for the admin cost dashboard. No conversation history
 * is ever replayed — callers pass only the current question / step.
 */
export async function callJson<T>(o: CallOpts<T>): Promise<T> {
  const started = Date.now();
  const modelName = o.tier === "PRIMARY" ? env.primaryModel : env.escalationModel;
  let inTok = 0, outTok = 0, success = false;
  try {
    if (env.aiMock) {
      await new Promise((r) => setTimeout(r, 300));
      const out = o.schema.parse(o.mock());
      inTok = Math.ceil((o.system.length + o.prompt.length) / 4) + (o.image ? 258 : 0);
      outTok = Math.ceil(JSON.stringify(out).length / 4);
      success = true;
      return out;
    }
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), o.timeoutMs ?? 14_000);
    const parts: { text?: string; inlineData?: { mimeType: string; data: string } }[] = [];
    if (o.image) parts.push({ inlineData: { mimeType: o.image.mimeType, data: o.image.base64 } });
    parts.push({ text: o.prompt });
    let res;
    try {
      res = await ai().models.generateContent({
        model: modelName,
        contents: [{ role: "user", parts }],
        config: {
          systemInstruction: o.system,
          responseMimeType: "application/json",
          maxOutputTokens: o.maxOutputTokens,
          temperature: 0.2,
          abortSignal: controller.signal,
        },
      });
    } catch (e) {
      if (controller.signal.aborted) throw new AiError("TIMEOUT", "AI timed out");
      throw new AiError("PROVIDER", (e as Error).message);
    } finally {
      clearTimeout(timer);
    }
    inTok = res.usageMetadata?.promptTokenCount ?? 0;
    outTok = res.usageMetadata?.candidatesTokenCount ?? 0;
    const text = (res.text ?? "").trim().replace(/^```(?:json)?\s*|\s*```$/g, "");
    let parsed: unknown;
    try { parsed = JSON.parse(text); } catch { throw new AiError("INVALID_OUTPUT", "Non-JSON output"); }
    const out = o.schema.safeParse(parsed);
    if (!out.success) throw new AiError("INVALID_OUTPUT", out.error.message.slice(0, 300));
    success = true;
    return out.data;
  } finally {
    const p = env.price(o.tier);
    const cost = (inTok * p.inPerM + outTok * p.outPerM) / 1_000_000;
    logUsage({
      dateKey: istDateKey(), userId: o.userId ?? null, feature: o.feature,
      modelUsed: o.tier === "PRIMARY" ? "PRIMARY_AI_MODEL" : "ESCALATION_AI_MODEL", modelName,
      cacheHit: false, success, inputTokens: inTok, outputTokens: outTok,
      estimatedCostUsd: Number(cost.toFixed(7)), latencyMs: Date.now() - started, createdAt: new Date(),
    });
  }
}

/** Primary first; on invalid output escalate once to the stronger model (PRD §3 Step 5). */
export async function callWithEscalation<T>(o: Omit<CallOpts<T>, "tier">, escalationMaxTokens?: number): Promise<{ data: T; escalated: boolean }> {
  try {
    return { data: await callJson({ ...o, tier: "PRIMARY" }), escalated: false };
  } catch (e) {
    if (e instanceof AiError && e.kind === "INVALID_OUTPUT") {
      return { data: await callJson({ ...o, tier: "ESCALATION", maxOutputTokens: escalationMaxTokens ?? o.maxOutputTokens }), escalated: true };
    }
    throw e;
  }
}

export function logCacheHit(feature: Feature, userId?: string | null, latencyMs = 0) {
  logUsage({
    dateKey: istDateKey(), userId: userId ?? null, feature, modelUsed: "CACHE", cacheHit: true, success: true,
    inputTokens: 0, outputTokens: 0, estimatedCostUsd: 0, latencyMs, createdAt: new Date(),
  });
}

function logUsage(doc: AiUsageLog) {
  // fire-and-forget; logging must never fail a user request
  C.aiUsage().then((c) => c.insertOne(doc)).catch((e) => console.error("[ai-usage] log failed", e));
}

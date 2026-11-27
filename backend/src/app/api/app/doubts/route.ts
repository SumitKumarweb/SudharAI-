import { z } from "zod";
import { C } from "@/lib/db";
import { LIMITS } from "@/lib/env";
import { ApiError, Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { refundDoubt, reserveDoubt } from "@/lib/quota";
import { assertAppAvailable } from "@/lib/services";
import { AiError, callWithEscalation, logCacheHit } from "@/lib/ai/gemini";
import { langOf, langRule } from "@/lib/lang";
import { DoubtOut, mocks, prompts } from "@/lib/ai/prompts";
import { id, normalizeQuestion, questionHash, sanitizeText } from "@/lib/util";

const SUBJECTS = ["Quantitative Aptitude", "Reasoning", "English", "General Awareness"] as const;

const Body = z.object({
  imageBase64: z.string().regex(/^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/, "imageBase64 must be a data URL"),
  ocrText: z.string().max(2000).nullish(),
  subject: z.enum(SUBJECTS),
});

/**
 * Snap Doubt (PRD §3, fixed flow):
 *  1. reserve 1 quota atomically   2. cache lookup by the ON-DEVICE OCR text hash (no AI call)
 *  3. miss → Gemini Flash-Lite with image (+OCR hint), JSON, 450 tokens, 14s timeout
 *     invalid JSON → escalate once to Flash
 *  4. store solution under both hashes (OCR + Gemini-extracted text) for future hits
 * Quota is refunded for cache hits (they cost nothing), unreadable photos and AI timeouts.
 * The raw image is never stored.
 */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "ai", user.userId);
  const b = await body(req, Body, 450 * 1024);

  const [, mime, b64] = b.imageBase64.match(/^data:(image\/\w+);base64,(.+)$/)!;
  if (Math.floor((b64.length * 3) / 4) > LIMITS.MAX_IMAGE_BYTES) throw new ApiError(413, "IMAGE_TOO_LARGE", "Image 300KB se chhoti bhejo");
  const ocr = b.ocrText ? sanitizeText(b.ocrText, LIMITS.MAX_TEXT_CHARS) : null;
  const lang = langOf(req);
  // Cached solutions are per language: English answers live under an "en:" key.
  const keyOf = (h: string) => (lang === "en" ? `en:${h}` : h);

  const quota = await reserveDoubt(user);
  const cache = await C.doubtCache();
  const started = Date.now();

  try {
    // 2. Cache-first on device OCR text (only when there's enough text to be a real key)
    const ocrHash = ocr && normalizeQuestion(ocr).length >= 25 ? keyOf(questionHash(ocr)) : null;
    if (ocrHash) {
      const hit = await cache.findOneAndUpdate({ hashes: ocrHash }, { $inc: { hits: 1 }, $set: { lastHitAt: new Date() } });
      if (hit) {
        await refundDoubt(user.userId);
        logCacheHit("PHOTO_DOUBT", user.userId, Date.now() - started);
        const doubtId = id("dbt");
        await (await C.doubts()).insertOne({ doubtId, userId: user.userId, cacheHash: hit.hashes[0], steps: hit.steps, createdAt: new Date() });
        return json({
          doubtId, extractedText: hit.extractedText, steps: hit.steps, shortTrick: hit.shortTrick ?? null,
          cacheHit: true, quota: { used: quota.used - 1, limit: quota.limit },
        });
      }
    }

    // 3. AI solve
    const { data } = await callWithEscalation({
      feature: "PHOTO_DOUBT", userId: user.userId,
      system: prompts.doubtSystem + langRule(lang), prompt: prompts.doubtUser(b.subject, ocr),
      image: { mimeType: mime, base64: b64 },
      schema: DoubtOut, maxOutputTokens: 450, timeoutMs: 14_000,
      mock: () => mocks.doubt(ocr),
    }, 600);

    if (!data.readable || data.extractedText.trim().length < 4) {
      await refundDoubt(user.userId);
      throw new ApiError(422, "IMAGE_UNREADABLE", "Photo me question padh nahi paye. Saaf photo lo aur sirf ek question crop karo. (Quota deduct nahi hua)");
    }

    // 4. Persist for future hits
    const textHash = keyOf(questionHash(data.extractedText));
    const hashes = [...new Set([textHash, ...(ocrHash ? [ocrHash] : [])])];
    const now = new Date();
    await cache.updateOne(
      { hashes: { $in: hashes } },
      {
        $setOnInsert: { subject: b.subject, extractedText: data.extractedText, steps: data.steps, shortTrick: data.shortTrick ?? null, easier: {}, hits: 0, createdAt: now },
        $addToSet: { hashes: { $each: hashes } },
        $set: { lastHitAt: now },
      },
      { upsert: true },
    );
    const doubtId = id("dbt");
    await (await C.doubts()).insertOne({ doubtId, userId: user.userId, cacheHash: textHash, steps: data.steps, createdAt: now });
    return json({ doubtId, extractedText: data.extractedText, steps: data.steps, shortTrick: data.shortTrick ?? null, cacheHit: false, quota });
  } catch (e) {
    if (e instanceof ApiError) throw e;
    await refundDoubt(user.userId);
    if (e instanceof AiError && e.kind === "TIMEOUT") throw new ApiError(504, "AI_TIMEOUT", "AI slow hai, dobara try karo. (Quota deduct nahi hua)");
    if (e instanceof AiError) throw new ApiError(502, "AI_FAILED", "Solution generate nahi hua, dobara try karo. (Quota deduct nahi hua)");
    throw e;
  }
});

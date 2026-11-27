import { z } from "zod";
import { LIMITS } from "@/lib/env";
import { ApiError, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { requireUser } from "@/lib/authGuard";
import { refundChat, reserveChat } from "@/lib/quota";
import { assertAppAvailable } from "@/lib/services";
import { AiError, callWithEscalation } from "@/lib/ai/gemini";
import { ChatOut, mocks, prompts } from "@/lib/ai/prompts";
import { sanitizeText } from "@/lib/util";
import { langOf, langRule } from "@/lib/lang";

const Body = z.object({
  message: z.string().max(500).nullish(),
  history: z.array(z.object({ role: z.enum(["user", "ai"]), text: z.string().max(1500) })).max(20).default([]),
  imageBase64: z.string().regex(/^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/).nullish(),
  ocrText: z.string().max(2000).nullish(),
  subject: z.string().max(40).nullish(),
}).refine((b) => (b.message && b.message.trim()) || b.imageBase64, { message: "message or imageBase64 required" });

/**
 * Doubt chat: short Hinglish mentor replies. Only the last 6 turns are replayed (each capped),
 * so a long chat never grows the prompt. Separate daily quota (free 10 / pro 200), refunded on AI failure.
 */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  await assertAppAvailable(req);
  rateLimit(req, "ai", user.userId);
  const b = await body(req, Body, 450 * 1024);

  let image: { mimeType: string; base64: string } | null = null;
  if (b.imageBase64) {
    const [, mimeType, base64] = b.imageBase64.match(/^data:(image\/\w+);base64,(.+)$/)!;
    if (Math.floor((base64.length * 3) / 4) > LIMITS.MAX_IMAGE_BYTES) throw new ApiError(413, "IMAGE_TOO_LARGE", "Image 300KB se chhoti bhejo");
    image = { mimeType, base64 };
  }
  const message = b.message ? sanitizeText(b.message, 500) : null;
  const history = b.history.slice(-6).map((h) => ({ role: h.role, text: sanitizeText(h.text, 400) }));
  const ocr = b.ocrText ? sanitizeText(b.ocrText, LIMITS.MAX_TEXT_CHARS) : null;
  const weak = user.weakTopics.map((w) => w.topic);

  const quota = await reserveChat(user);
  try {
    const { data } = await callWithEscalation({
      feature: "DOUBT_CHAT", userId: user.userId,
      system: prompts.chatSystem + langRule(langOf(req)), prompt: prompts.chatUser(history, message, b.subject, ocr, weak),
      image, schema: ChatOut, maxOutputTokens: 500, timeoutMs: 14_000,
      mock: () => mocks.chat(message, weak),
    }, 700);
    return json({ reply: { text: data.text, steps: data.steps }, quota, xpAwarded: 0 });
  } catch (e) {
    await refundChat(user.userId);
    if (e instanceof AiError && e.kind === "TIMEOUT") throw new ApiError(504, "AI_TIMEOUT", "AI slow hai, dobara bhejo. (Message count nahi hua)");
    if (e instanceof AiError) throw new ApiError(502, "AI_FAILED", "Jawab generate nahi hua, dobara bhejo. (Message count nahi hua)");
    throw e;
  }
});

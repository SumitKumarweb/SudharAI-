import { C } from "./db";
import { doubtLimit } from "./authGuard";
import { ApiError, Errors } from "./http";
import { istDateKey } from "./util";
import type { UserDoc } from "./types";
import { LIMITS } from "./env";
import { isPro } from "./authGuard";

/**
 * Atomically reserves one photo doubt. Two concurrent requests can never both pass the
 * limit because the check and the increment happen in one findOneAndUpdate.
 * Call refundDoubt() if the request then fails (blurry image, AI timeout, cache hit).
 */
export async function reserveDoubt(user: Pick<UserDoc, "userId" | "planTier" | "proExpiresAt">) {
  const users = await C.users();
  const today = istDateKey();
  const limit = doubtLimit(user);
  // Lazy IST reset (no cron): first request of a new IST day zeroes the counter.
  await users.updateOne(
    { userId: user.userId, lastDoubtResetDate: { $ne: today } },
    { $set: { doubtsUsedToday: 0, lastDoubtResetDate: today } },
  );
  const updated = await users.findOneAndUpdate(
    { userId: user.userId, lastDoubtResetDate: today, doubtsUsedToday: { $lt: limit } },
    { $inc: { doubtsUsedToday: 1 } },
    { returnDocument: "after", projection: { doubtsUsedToday: 1 } },
  );
  if (!updated) throw Errors.quota(limit);
  return { used: updated.doubtsUsedToday, limit };
}

export async function refundDoubt(userId: string) {
  const today = istDateKey();
  await (await C.users()).updateOne(
    { userId, lastDoubtResetDate: today, doubtsUsedToday: { $gt: 0 } },
    { $inc: { doubtsUsedToday: -1 } },
  );
}

/** Free users get 10 practice questions per IST day; Pro is unlimited. Returns how many may be served. */
export async function reservePractice(user: UserDoc, wanted: number): Promise<number> {
  if (isPro(user)) return wanted;
  const users = await C.users();
  const today = istDateKey();
  await users.updateOne(
    { userId: user.userId, lastPracticeDate: { $ne: today } },
    { $set: { practiceServedToday: 0, lastPracticeDate: today } },
  );
  const fresh = await users.findOne({ userId: user.userId }, { projection: { practiceServedToday: 1 } });
  const left = LIMITS.FREE_PRACTICE_PER_DAY - (fresh?.practiceServedToday ?? 0);
  if (left <= 0) throw Errors.proRequired("Free plan: 10 practice questions per day. Pro me unlimited.");
  const n = Math.min(wanted, left);
  const res = await users.findOneAndUpdate(
    { userId: user.userId, lastPracticeDate: today, practiceServedToday: { $lte: LIMITS.FREE_PRACTICE_PER_DAY - n } },
    { $inc: { practiceServedToday: n } },
  );
  if (!res) throw Errors.proRequired("Free plan: 10 practice questions per day. Pro me unlimited.");
  return n;
}

export async function currentQuota(user: UserDoc) {
  const today = istDateKey();
  return { used: user.lastDoubtResetDate === today ? user.doubtsUsedToday : 0, limit: doubtLimit(user) };
}

export function chatLimit(user: Pick<UserDoc, "planTier" | "proExpiresAt">) {
  return isPro(user) ? LIMITS.PRO_CHAT_PER_DAY : LIMITS.FREE_CHAT_PER_DAY;
}

/** Atomically reserves one doubt-chat message (separate, larger quota than photo doubts). */
export async function reserveChat(user: Pick<UserDoc, "userId" | "planTier" | "proExpiresAt">) {
  const users = await C.users();
  const today = istDateKey();
  const limit = chatLimit(user);
  await users.updateOne(
    { userId: user.userId, lastChatResetDate: { $ne: today } },
    { $set: { chatUsedToday: 0, lastChatResetDate: today } },
  );
  const updated = await users.findOneAndUpdate(
    { userId: user.userId, lastChatResetDate: today, chatUsedToday: { $lt: limit } },
    { $inc: { chatUsedToday: 1 } },
    { returnDocument: "after", projection: { chatUsedToday: 1 } },
  );
  if (!updated) throw new ApiError(429, "CHAT_LIMIT", isPro(user)
    ? "Aaj ki chat limit poori ho gayi. Kal phir poocho!"
    : `Aaj ke ${limit} free chat messages khatam. Pro Pass me ${LIMITS.PRO_CHAT_PER_DAY}/day milte hain.`);
  return { used: updated.chatUsedToday ?? 1, limit };
}

export async function refundChat(userId: string) {
  await (await C.users()).updateOne(
    { userId, lastChatResetDate: istDateKey(), chatUsedToday: { $gt: 0 } },
    { $inc: { chatUsedToday: -1 } },
  );
}

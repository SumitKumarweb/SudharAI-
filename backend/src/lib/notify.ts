import { C } from "./db";
import { id } from "./util";
import type { NotificationType, UserDoc } from "./types";

const KEEP_DAYS = 30;

/** Adds an inbox item. userId null = broadcast. Never throws: notifications must not fail a request. */
export async function notify(userId: string | null, type: NotificationType, title: string, body: string) {
  try {
    await (await C.notifications()).insertOne({ notifId: id("ntf", 8), userId, type, title: title.slice(0, 120), body: body.slice(0, 400), createdAt: new Date() });
  } catch (e) {
    console.error("[notify] failed", (e as Error).message);
  }
}

function visibleFilter(user: Pick<UserDoc, "userId" | "createdAt">) {
  const since = new Date(Math.max(Date.now() - KEEP_DAYS * 86_400_000, new Date(user.createdAt ?? 0).getTime() - 2 * 86_400_000));
  return { $or: [{ userId: user.userId }, { userId: null }], createdAt: { $gte: since } };
}

export async function listNotifications(user: Pick<UserDoc, "userId" | "createdAt" | "notifsReadAllAt">, limit = 50) {
  const items = await (await C.notifications()).find(visibleFilter(user), { sort: { createdAt: -1 }, limit }).toArray();
  const reads = new Set(
    (await (await C.notifReads()).find({ userId: user.userId, notifId: { $in: items.map((i) => i.notifId) } }, { projection: { notifId: 1 } }).toArray())
      .map((r) => r.notifId),
  );
  const watermark = user.notifsReadAllAt ? new Date(user.notifsReadAllAt).getTime() : 0;
  const view = items.map((n) => ({
    id: n.notifId, type: n.type, title: n.title, body: n.body, createdAt: n.createdAt.toISOString(),
    read: reads.has(n.notifId) || n.createdAt.getTime() <= watermark,
  }));
  return { items: view, unread: view.filter((v) => !v.read).length };
}

export async function unreadCount(user: Pick<UserDoc, "userId" | "createdAt" | "notifsReadAllAt">) {
  return (await listNotifications(user, 50)).unread;
}

export async function markRead(userId: string, ids: string[], all: boolean) {
  const now = new Date();
  if (all) {
    await (await C.users()).updateOne({ userId }, { $set: { notifsReadAllAt: now } });
    return;
  }
  if (!ids.length) return;
  await (await C.notifReads()).bulkWrite(
    ids.map((notifId) => ({ updateOne: { filter: { userId, notifId }, update: { $setOnInsert: { userId, notifId, readAt: now } }, upsert: true } })),
    { ordered: false },
  );
}

import { Errors, body, json, route } from "@/lib/http";
import { rateLimit } from "@/lib/rateLimit";
import { isPro, requireUser } from "@/lib/authGuard";
import { gradeAndStore } from "@/lib/study";
import { SubmitBody } from "@/lib/schemas";
import { C } from "@/lib/db";

/** Submit practice / mock answers (also used by the app's offline sync, idempotent). */
export const POST = route(async (req) => {
  const user = await requireUser(req);
  rateLimit(req, "write", user.userId);
  const b = await body(req, SubmitBody, 128 * 1024);
  if (b.sessionType === "DIAGNOSTIC") throw Errors.badRequest("Use /api/app/diagnostic");
  // Full error classification is a Pro feature; Free gets basic score.
  let mockTitle: string | undefined;
  if (b.sessionType === "MOCK") {
    const sess = await (await C.sessions()).findOne({ sessionId: b.sessionId, userId: user.userId }, { projection: { mockId: 1 } });
    if (sess?.mockId) mockTitle = (await (await C.mocks()).findOne({ mockId: sess.mockId }, { projection: { title: 1 } }))?.title ?? "Fresh AI Mock";
  }
  return json(await gradeAndStore(user, b, isPro(user), { mockTitle }));
});

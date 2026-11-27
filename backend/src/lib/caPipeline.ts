import { C } from "./db";
import { id, istDateKey, sanitizeText } from "./util";
import { getConfig } from "./services";
import { callWithEscalation } from "./ai/gemini";
import { CaDraftOut, CaSelectOut, mocks, prompts } from "./ai/prompts";
import { fetchArticleText, fetchOfficialNews } from "./caSources";
import { notify } from "./notify";
import type { CaItem } from "./types";

export interface CaRunResult {
  dateKey: string;
  status: "PUBLISHED" | "DRAFT" | "SKIPPED";
  reason?: string;
  fetched: number;
  used: number;
  feedErrors: { source: string; error: string }[];
}

/**
 * Daily current-affairs pipeline (runs from the cron route, ~7 AM IST):
 *  1. read the allow-listed official RSS feeds (PIB, RBI, …) for the last 30 hours
 *  2. AI picks the exam-relevant headlines (titles only — cheap)
 *  3. read each picked release's own page on the official site
 *  4. AI writes the bilingual capsule + MCQs, grounded ONLY in that text
 *  5. save for today; publish straight away or keep as DRAFT (admin setting)
 * An editor-made capsule for the same day is never overwritten.
 */
export async function runDailyCa(opts: { dateKey?: string; force?: boolean } = {}): Promise<CaRunResult> {
  const dateKey = opts.dateKey ?? istDateKey();
  const cfg = await getConfig(true);
  const ca = cfg.ca ?? { autoPublish: true, sources: [] };
  const col = await C.ca();
  const existing = await col.findOne({ dateKey });
  if (existing && !opts.force && (existing.origin === "EDITOR" || existing.status === "PUBLISHED")) {
    return { dateKey, status: "SKIPPED", reason: existing.origin === "EDITOR" ? "Editor capsule exists" : "Already published", fetched: 0, used: 0, feedErrors: [] };
  }

  const { news, errors } = await fetchOfficialNews(ca.sources);
  if (!news.length) return { dateKey, status: "SKIPPED", reason: "No fresh items in official feeds", fetched: 0, used: 0, feedErrors: errors };

  const candidates = news.slice(0, 60);
  const { data: sel } = await callWithEscalation({
    feature: "CA_GEN", userId: null, system: prompts.caSelectSystem,
    prompt: prompts.caSelectUser(candidates.map((n) => `[${n.source}] ${n.title}`)),
    schema: CaSelectOut, maxOutputTokens: 200, timeoutMs: 20_000, mock: () => mocks.caSelect(candidates.length),
  });
  const picked = [...new Set(sel.picks)].map((i) => candidates[i - 1]).filter(Boolean).slice(0, 12);
  if (!picked.length) return { dateKey, status: "SKIPPED", reason: "Nothing exam-relevant today", fetched: news.length, used: 0, feedErrors: errors };

  const feedUrl = (name: string) => ca.sources.find((s) => s.name === name)?.url ?? "";
  const texts = await Promise.all(picked.map(async (n) => sanitizeText(`${n.title}. ${await fetchArticleText(n, feedUrl(n.source))}`, 2500)));

  const { data } = await callWithEscalation({
    feature: "CA_GEN", userId: null, system: prompts.caSystem, prompt: prompts.caUser(texts),
    schema: CaDraftOut, maxOutputTokens: 6000, timeoutMs: 60_000, mock: () => mocks.ca(picked.map((p) => p.title)),
  }, 8000);

  const items: CaItem[] = data.items
    .filter((it) => picked[it.sourceIndex - 1])
    .map((it) => {
      const src = picked[it.sourceIndex - 1];
      return {
        id: id("ca", 5),
        priority: it.priority,
        category: it.category,
        headlineHinglish: it.headlineHinglish,
        headlineEnglish: it.headlineEnglish ?? it.headlineHinglish,
        summaryHinglish: it.summaryHinglish ?? "",
        summaryEnglish: it.summaryEnglish ?? "",
        staticGkNotes: it.staticGkNotes,
        sourceText: texts[it.sourceIndex - 1].slice(0, 800),
        sourceUrl: src.link,
        sourceName: src.source,
        mcqs: it.mcqs.map((m) => ({ ...m, id: id("cq", 5) })),
      };
    })
    .sort((a, b) => (a.priority === b.priority ? 0 : a.priority === "HIGH" ? -1 : b.priority === "HIGH" ? 1 : a.priority === "SKIP" ? 1 : -1));

  const useful = items.filter((i) => i.priority !== "SKIP");
  if (!useful.length) return { dateKey, status: "SKIPPED", reason: "AI marked every item low-yield", fetched: news.length, used: 0, feedErrors: errors };

  const status = ca.autoPublish ? "PUBLISHED" : "DRAFT";
  const now = new Date();
  await col.updateOne(
    { dateKey },
    { $set: { dateKey, examType: "ALL", status, items, origin: "AUTO", updatedAt: now, ...(status === "PUBLISHED" ? { publishedAt: now, publishedBy: "auto-pipeline" } : {}) } },
    { upsert: true },
  );
  if (status === "PUBLISHED") {
    await notify(null, "CA", `Aaj ka CA capsule ready (${useful.length} high-yield)`, useful[0].headlineHinglish);
  }
  return { dateKey, status, fetched: news.length, used: useful.length, feedErrors: errors };
}

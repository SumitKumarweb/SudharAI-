import { pick, type AppLang } from "./lang";
import type { CaItem } from "./types";

/** App-facing CA item in the user's language (keeps headlineHinglish for older app versions). */
export function caItemView(i: CaItem, lang: AppLang) {
  return {
    id: i.id,
    priority: i.priority,
    category: i.category ?? "OTHER",
    headline: pick(lang, i.headlineHinglish, i.headlineEnglish),
    headlineHinglish: i.headlineHinglish,
    summary: pick(lang, i.summaryHinglish, i.summaryEnglish),
    staticGkNotes: i.staticGkNotes ?? [],
    sourceUrl: i.sourceUrl ?? null,
    sourceName: i.sourceName ?? null,
    mcqs: (i.mcqs ?? []).map((m, idx) => ({
      id: m.id ?? `${i.id}_${idx}`,
      questionText: m.questionText,
      options: m.options,
      correctIndex: m.correctIndex,
      explanation: pick(lang, m.explanationHinglish, m.explanationEnglish),
    })),
  };
}


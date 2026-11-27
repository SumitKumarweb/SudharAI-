import { z } from "zod";

/* ------------------------------------------------------------------ */
/* Output schemas (compact JSON, validated before anything is stored)  */
/* ------------------------------------------------------------------ */

export const DoubtOut = z.object({
  readable: z.boolean(),
  extractedText: z.string().max(800),
  steps: z.array(z.string().min(3).max(400)).length(3),
  shortTrick: z.string().max(300).nullable().optional(),
});
export type DoubtOut = z.infer<typeof DoubtOut>;

export const ChatOut = z.object({
  text: z.string().min(1).max(900),
  steps: z.array(z.string().min(2).max(400)).max(5).default([]),
});
export type ChatOut = z.infer<typeof ChatOut>;

export const EasierOut = z.object({ simplifiedExplanation: z.string().min(10).max(900) });

const Mcq = z.object({
  questionText: z.string().min(10).max(600),
  options: z.array(z.string().min(1).max(200)).length(4),
  correctIndex: z.number().int().min(0).max(3),
  explanationHinglish: z.string().min(5).max(600),
});

export const TwinsOut = z.object({ questions: z.array(Mcq).min(1).max(10) });
export type TwinsOut = z.infer<typeof TwinsOut>;

const CaCategory = z.enum(["POLITY", "ECONOMY", "SCHEMES", "APPOINTMENTS", "AWARDS", "SPORTS", "DEFENCE", "SCIENCE", "INTERNATIONAL", "STATES", "ENVIRONMENT", "REPORTS", "OTHER"]);
const CaMcqOut = z.object({
  questionText: z.string().min(10).max(600),
  options: z.array(z.string().min(1).max(200)).length(4),
  correctIndex: z.number().int().min(0).max(3),
  explanationHinglish: z.string().min(5).max(600),
  explanationEnglish: z.string().min(5).max(600).optional(),
});
export const CaDraftOut = z.object({
  items: z.array(z.object({
    sourceIndex: z.number().int().min(1),
    category: CaCategory.default("OTHER"),
    headlineHinglish: z.string().min(5).max(200),
    headlineEnglish: z.string().min(5).max(200).optional(),
    summaryHinglish: z.string().max(500).optional(),
    summaryEnglish: z.string().max(500).optional(),
    priority: z.enum(["HIGH", "MEDIUM", "SKIP"]),
    staticGkNotes: z.array(z.string().max(200)).max(4),
    mcqs: z.array(CaMcqOut).min(1).max(2),
  })).min(1).max(15),
});
export type CaDraftOut = z.infer<typeof CaDraftOut>;

/** Stage 1 of the daily pipeline: pick exam-relevant headlines (cheap, titles only). */
export const CaSelectOut = z.object({ picks: z.array(z.number().int().min(1)).max(12) });

/* ------------------------------------------------------------------ */
/* Prompts                                                            */
/* ------------------------------------------------------------------ */

const HINGLISH = "Write in Hinglish (conversational Hindi in Roman script mixed with simple English), like a friendly SSC teacher. Keep it short.";

export const prompts = {
  doubtSystem: `You solve ONE SSC CGL/CHSL exam question from a photo or text. ${HINGLISH}
Return JSON: {"readable":bool,"extractedText":string,"steps":[s1,s2,s3],"shortTrick":string|null}.
- If the image is blurry, has no question, or has several questions you cannot separate, return readable=false with empty steps ["-","-","-"].
- extractedText: the question exactly as printed (with options if visible).
- Exactly 3 steps: identify concept/formula → substitute/work → final answer (state the option if options exist).
- shortTrick: an exam shortcut if one exists, else null. Never invent data not in the question.`,
  doubtUser: (subject: string, ocrHint?: string | null) =>
    `Subject: ${subject}.${ocrHint ? ` On-device OCR (may have errors): """${ocrHint}"""` : ""} Solve the question in the image.`,

  chatSystem: `You are SudharAI, a friendly SSC CGL/CHSL mentor chatting with a student. ${HINGLISH}
- Answer only exam-prep topics (Quant, Reasoning, English, GA, study strategy). Politely refuse anything else in one line.
- For a question to solve: put the working in "steps" (max 4 short steps, last step states the answer/option) and a one-line summary in "text".
- For a concept / trick / strategy: 2-5 short sentences in "text", steps may hold a tiny worked example.
- "Similar question do": give ONE new SSC-level MCQ with 4 options in "text" and keep its solution in steps.
- Never invent facts for current affairs; say you are not sure instead. No markdown headings, no emojis spam.
Return JSON: {"text": string, "steps": [string]}`,
  chatUser: (history: { role: string; text: string }[], message: string | null, subject?: string | null, ocr?: string | null, weak?: string[]) =>
    [
      weak?.length ? `Student's weak topics: ${weak.slice(0, 4).join(", ")}.` : "",
      subject ? `Subject: ${subject}.` : "",
      history.length ? `Conversation so far:\n${history.map((h) => `${h.role === "user" ? "Student" : "Mentor"}: ${h.text}`).join("\n")}` : "",
      ocr ? `Photo question (on-device OCR, may have errors): """${ocr}"""` : "",
      message ? `Student: ${message}` : "Student sent a photo of a question. Solve it.",
    ].filter(Boolean).join("\n\n"),

  easierSystem: `A student did not understand ONE step of a solution. ${HINGLISH}
Explain only that step more simply, using a tiny example if useful, in 2-4 sentences.
Return JSON: {"simplifiedExplanation": string}`,
  easierUser: (step: string, question: string) => `Question: """${question.slice(0, 400)}"""\nStep to simplify: """${step}"""`,

  twinsSystem: `You create "PYQ twins" for SSC CGL/CHSL: new questions with the SAME concept, structure, difficulty and syllabus boundary as the source question, but with changed numbers/entities.
Rules: exactly 4 distinct options, exactly one correct, correctIndex 0-3 (vary it), verify your arithmetic, no out-of-syllabus content.
Question text in English (or bilingual if the source is), explanationHinglish: ${HINGLISH}
Return JSON: {"questions":[{"questionText","options":[4],"correctIndex","explanationHinglish"}]}`,
  twinsUser: (src: { questionText: string; options: string[]; correctIndex: number; topic: string }, count: number) =>
    `Topic: ${src.topic}\nSource question: """${src.questionText}"""\nOptions: ${JSON.stringify(src.options)}\nCorrect: ${src.correctIndex}\nCreate ${count} twins.`,

  caSystem: `You turn VERIFIED news (official Government of India / RBI releases) into an SSC current-affairs capsule.
STRICT GROUNDING: use only facts present in the numbered source text for headlines, summaries and MCQs. Never add dates, numbers, names or places that are not in that item's text. If an item has too little information, give it priority SKIP.
staticGkNotes may add only well-established static facts (HQ, founding year, constitutional article, capital) directly linked to the news.
category: one of POLITY, ECONOMY, SCHEMES, APPOINTMENTS, AWARDS, SPORTS, DEFENCE, SCIENCE, INTERNATIONAL, STATES, ENVIRONMENT, REPORTS, OTHER.
priority: HIGH = frequently asked SSC areas (schemes, appointments, awards, sports, defence, space, polity, economy basics, indices/reports); MEDIUM = possible; SKIP = routine/low-yield.
headlineHinglish: one line Hinglish (Roman script). headlineEnglish: the same in plain English.
summaryHinglish / summaryEnglish: 1-2 short sentences with the exam-relevant facts (who, what, where, numbers).
mcqs: 1 MCQ per item, SSC style, question and options in English, 4 options, one correct, vary correctIndex; explanationHinglish and explanationEnglish in one line each.
Return JSON: {"items":[{"sourceIndex":n,"category","priority","headlineHinglish","headlineEnglish","summaryHinglish","summaryEnglish","staticGkNotes":[...],"mcqs":[{"questionText","options","correctIndex","explanationHinglish","explanationEnglish"}]}]}`,
  caSelectSystem: `You are an SSC CGL/CHSL current-affairs editor. From numbered official headlines, pick up to 12 that are most likely to be asked in SSC/Banking/Railway exams (schemes, appointments, awards, sports, defence, space/science, polity, economy, international relations, reports & indices). Skip routine notices, tenders, auctions, penalties and duplicates.
Return JSON: {"picks":[n,...]} ordered by importance.`,
  caSelectUser: (titles: string[]) => titles.map((t, i) => `${i + 1}. ${t}`).join("\n"),
  caUser: (bullets: string[]) => bullets.map((b, i) => `${i + 1}. ${b}`).join("\n"),
};

/* ------------------------------------------------------------------ */
/* Mock outputs for local dev (AI_MOCK=true)                          */
/* ------------------------------------------------------------------ */

export const mocks = {
  doubt: (ocr?: string | null): DoubtOut => {
    const text = ocr?.trim() || "If x + 1/x = 3, find x^3 + 1/x^3";
    if (text.replace(/\W/g, "").length < 4) return { readable: false, extractedText: "", steps: ["-", "-", "-"], shortTrick: null };
    return {
      readable: true,
      extractedText: text.slice(0, 500),
      steps: [
        "[Mock AI] Concept identify karo: question me kya diya hai aur kya poocha hai, likho",
        "[Mock AI] Formula lagao aur values substitute karo",
        "[Mock AI] Simplify karke answer nikalo aur options se match karo",
      ],
      shortTrick: "[Mock AI] Real Gemini key lagane pe actual solution aayega",
    };
  },
  chat: (message: string | null, weak: string[]): ChatOut => {
    const m = (message ?? "").toLowerCase();
    if (!message) return { text: "[Mock AI] Photo wala question solve kiya:", steps: ["Concept pehchano", "Values rakh ke simplify karo", "Answer option se match karo"] };
    if (m.includes("weak")) return { text: weak.length ? `[Mock AI] Abhi aapke weak topics: ${weak.slice(0, 3).join(", ")}. Roz 10-min fix inhi pe karo.` : "[Mock AI] Pehle diagnostic do, tab weak topics pata chalenge.", steps: [] };
    if (m.includes("similar")) return { text: "[Mock AI] Ek number ka 25% = 60 hai. Number ka 80% kitna? (a) 180 (b) 192 (c) 200 (d) 240", steps: ["25% = 60 → 100% = 240", "80% of 240 = 192", "Answer: (b) 192"] };
    if (m.includes("trick") || m.includes("percent")) return { text: "[Mock AI] Percentage trick: x% of y = y% of x. Jaise 8% of 50 = 50% of 8 = 4.", steps: [] };
    return { text: `[Mock AI] "${message.slice(0, 80)}" — real Gemini key lagane pe proper jawab aayega.`, steps: [] };
  },
  easier: (step: string) => ({ simplifiedExplanation: `[Mock AI] Aasaan bhasha me: "${step}" — ek-ek value pehchano aur formula me rakh do.` }),
  twins: (src: { questionText: string; options: string[]; correctIndex: number }, count: number): TwinsOut => ({
    questions: Array.from({ length: count }, (_, i) => ({
      questionText: `[Mock twin ${i + 1}] ${src.questionText}`,
      options: src.options,
      correctIndex: src.correctIndex,
      explanationHinglish: "[Mock AI] Source question jaisa hi concept.",
    })),
  }),
  caSelect: (n: number) => ({ picks: Array.from({ length: Math.min(n, 10) }, (_, i) => i + 1) }),
  ca: (bullets: string[]): CaDraftOut => ({
    items: bullets.map((b, i) => ({
      sourceIndex: i + 1,
      category: "OTHER" as const,
      headlineHinglish: `[Mock] ${b.slice(0, 120)}`,
      headlineEnglish: `[Mock] ${b.slice(0, 120)}`,
      summaryHinglish: "[Mock] Real Gemini key lagane pe proper summary aayegi.",
      summaryEnglish: "[Mock] A real summary appears once the Gemini key is set.",
      priority: i === 0 ? "HIGH" : "MEDIUM",
      staticGkNotes: ["[Mock] Static GK note — verify before publishing"],
      mcqs: [{
        questionText: `[Mock] Is news ka main point kya hai? (${b.slice(0, 60)})`,
        options: ["Option A", "Option B", "Option C", "Option D"],
        correctIndex: 0,
        explanationHinglish: "[Mock] Editor isse sahi karega.",
        explanationEnglish: "[Mock] The editor will fix this.",
      }],
    })),
  }),
};

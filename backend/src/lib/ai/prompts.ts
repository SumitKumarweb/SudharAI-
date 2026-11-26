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

export const EasierOut = z.object({ simplifiedExplanation: z.string().min(10).max(900) });

const Mcq = z.object({
  questionText: z.string().min(10).max(600),
  options: z.array(z.string().min(1).max(200)).length(4),
  correctIndex: z.number().int().min(0).max(3),
  explanationHinglish: z.string().min(5).max(600),
});

export const TwinsOut = z.object({ questions: z.array(Mcq).min(1).max(10) });
export type TwinsOut = z.infer<typeof TwinsOut>;

export const CaDraftOut = z.object({
  items: z.array(z.object({
    sourceIndex: z.number().int().min(1),
    headlineHinglish: z.string().min(5).max(200),
    priority: z.enum(["HIGH", "MEDIUM", "SKIP"]),
    staticGkNotes: z.array(z.string().max(200)).max(4),
    mcqs: z.array(Mcq).min(1).max(2),
  })).min(1).max(15),
});
export type CaDraftOut = z.infer<typeof CaDraftOut>;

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

  caSystem: `You turn VERIFIED news bullets (from PIB / official sources, pasted by an editor) into an SSC current-affairs capsule.
STRICT GROUNDING: use only facts present in the bullets for headlines and MCQs. Do not add dates, numbers or names that are not in the bullet.
staticGkNotes may add well-established static facts (HQ, founding year, constitutional article) linked to the news — the editor will verify them.
priority: HIGH = frequently asked SSC areas (schemes, appointments, awards, sports, defence, space, polity, economy basics); MEDIUM = possible; SKIP = local/low-yield.
headlineHinglish: one line Hinglish. 1 MCQ per bullet (4 options, one correct, vary correctIndex).
Return JSON: {"items":[{"sourceIndex":n,"headlineHinglish","priority","staticGkNotes":[...],"mcqs":[{"questionText","options","correctIndex","explanationHinglish"}]}]}`,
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
  easier: (step: string) => ({ simplifiedExplanation: `[Mock AI] Aasaan bhasha me: "${step}" — ek-ek value pehchano aur formula me rakh do.` }),
  twins: (src: { questionText: string; options: string[]; correctIndex: number }, count: number): TwinsOut => ({
    questions: Array.from({ length: count }, (_, i) => ({
      questionText: `[Mock twin ${i + 1}] ${src.questionText}`,
      options: src.options,
      correctIndex: src.correctIndex,
      explanationHinglish: "[Mock AI] Source question jaisa hi concept.",
    })),
  }),
  ca: (bullets: string[]): CaDraftOut => ({
    items: bullets.map((b, i) => ({
      sourceIndex: i + 1,
      headlineHinglish: `[Mock] ${b.slice(0, 120)}`,
      priority: i === 0 ? "HIGH" : "MEDIUM",
      staticGkNotes: ["[Mock] Static GK note — verify before publishing"],
      mcqs: [{
        questionText: `[Mock] Is news ka main point kya hai? (${b.slice(0, 60)})`,
        options: ["Option A", "Option B", "Option C", "Option D"],
        correctIndex: 0,
        explanationHinglish: "[Mock] Editor isse sahi karega.",
      }],
    })),
  }),
};

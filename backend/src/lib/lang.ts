import type { NextRequest } from "next/server";

/** App language sent by the Android app as `x-app-lang` ("hi-en" default, or "en"). */
export type AppLang = "hi-en" | "en";

export function langOf(req: NextRequest): AppLang {
  return req.headers.get("x-app-lang") === "en" ? "en" : "hi-en";
}

/** Appended to AI system prompts so the same prompt serves both languages. */
export function langRule(lang: AppLang) {
  return lang === "en"
    ? "\nLANGUAGE OVERRIDE: write every user-facing string in clear, simple English (no Hindi words). Keep the same JSON shape."
    : "";
}

/** Pick the field for the user's language, falling back to the other one. */
export const pick = (lang: AppLang, hinglish?: string | null, english?: string | null) =>
  (lang === "en" ? english || hinglish : hinglish || english) ?? "";

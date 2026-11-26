import { createHash, randomBytes } from "node:crypto";

/** IST calendar date (YYYY-MM-DD) — all daily quotas reset at IST midnight. */
export function istDateKey(d: Date = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata", year: "numeric", month: "2-digit", day: "2-digit" }).format(d);
}

export function daysBetweenIst(fromKey: string, toKey: string): number {
  const a = Date.parse(fromKey + "T00:00:00Z");
  const b = Date.parse(toKey + "T00:00:00Z");
  return Math.round((b - a) / 86_400_000);
}

export function sha256(s: string): string {
  return createHash("sha256").update(s).digest("hex");
}

export function id(prefix: string, bytes = 8): string {
  return `${prefix}_${randomBytes(bytes).toString("hex")}`;
}

/**
 * Normalises question text for cache keys: lowercase, unify unicode math symbols,
 * strip whitespace/punctuation noise. Same question photographed twice → same hash.
 */
export function normalizeQuestion(text: string): string {
  return text
    // superscripts first: NFKC would otherwise turn x³ into x3
    .replace(/³/g, "^3").replace(/²/g, "^2")
    .normalize("NFKC")
    .toLowerCase()
    .replace(/[×✕]/g, "*")
    .replace(/[÷]/g, "/")
    .replace(/[−–—]/g, "-")
    .replace(/\b(q\.?\s*\d+|question\s*\d+)[.):]?/g, "") // leading "Q12." numbering
    .replace(/[^\p{L}\p{N}+\-*/^=().%<>]/gu, "")
    .trim();
}

export function questionHash(text: string): string {
  return sha256(normalizeQuestion(text));
}

export function sanitizeText(s: string, max: number): string {
  return s.replace(/[\u0000-\u0008\u000B-\u001F\u007F]/g, "").replace(/\s+/g, " ").trim().slice(0, max);
}

export function shuffle<T>(arr: T[]): T[] {
  const a = [...arr];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

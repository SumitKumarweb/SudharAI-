import { describe, expect, it } from "vitest";
import { errorTag, summarize } from "@/lib/grading";
import { istDateKey, normalizeQuestion, questionHash } from "@/lib/util";
import { checkRate } from "@/lib/rateLimit";

describe("mistake classifier (same cases as the Android GradingTest)", () => {
  it("skipped", () => expect(errorTag(null, 1, 30, 45)).toBe("SKIPPED"));
  it("correct on time", () => expect(errorTag(1, 1, 40, 45)).toBe("NONE"));
  it("correct but slow = time trap", () => expect(errorTag(1, 1, 64, 45)).toBe("TIME_TRAP"));
  it("wrong and rushed = calculation trap", () => expect(errorTag(0, 1, 20, 45)).toBe("CALCULATION_TRAP"));
  it("wrong normal time = concept gap", () => expect(errorTag(0, 1, 40, 45)).toBe("CONCEPT_GAP"));
  it("wrong and slow = time trap (precedence)", () => expect(errorTag(0, 1, 85, 45)).toBe("TIME_TRAP"));
});

describe("SSC marking", () => {
  it("+2 / -0.5, accuracy on attempted", () => {
    const rows = [...Array(9).fill({ selected: 1, correct: 1 }), ...Array(3).fill({ selected: 0, correct: 1 }), ...Array(3).fill({ selected: null, correct: 1 })];
    expect(summarize(rows)).toEqual({ score: 16.5, maxScore: 30, correct: 9, wrong: 3, skipped: 3, accuracy: 75 });
  });
});

describe("cache key normalisation", () => {
  it("same question with different spacing/symbols/numbering hashes equal", () => {
    expect(questionHash("Q12. If x + 1/x = 3, find x³ + 1/x³")).toBe(questionHash("if x+1/x=3 , find x^3+1/x^3"));
  });
  it("different numbers hash differently", () => {
    expect(questionHash("If x + 1/x = 3")).not.toBe(questionHash("If x + 1/x = 4"));
  });
  it("normalises unicode operators", () => expect(normalizeQuestion("6 × 4 ÷ 2 − 1")).toBe("6*4/2-1"));
});

describe("IST date", () => {
  it("rolls over at IST midnight, not UTC", () => {
    expect(istDateKey(new Date("2026-11-26T18:29:00Z"))).toBe("2026-11-26"); // 23:59 IST
    expect(istDateKey(new Date("2026-11-26T18:31:00Z"))).toBe("2026-11-27"); // 00:01 IST
  });
});

describe("rate limiter", () => {
  it("allows the limit then returns RATE_LIMITED with retry-after", () => {
    const t = 1_000_000;
    for (let i = 0; i < 3; i++) checkRate("test-user", "payment", t + i);
    expect(() => checkRate("test-user", "payment", t + 10)).toThrowError(/Too many/);
  });
});

import { SubmitBody } from "@/lib/schemas";
describe("submit contract with the Android app", () => {
  it("accepts a skipped answer sent without selectedIndex (kotlinx explicitNulls=false)", () => {
    const parsed = SubmitBody.parse({
      sessionId: "sess_abc", sessionType: "DAILY_FIX", clientSubmissionId: "uuid-1234-5678",
      responses: [{ questionId: "q1", timeTakenSec: 20 }, { questionId: "q2", selectedIndex: 2, timeTakenSec: 30 }],
    });
    expect(parsed.responses[0].selectedIndex).toBeNull();
    expect(parsed.responses[1].selectedIndex).toBe(2);
  });
});

import { describe, expect, it } from "vitest";
import { badges, challengeCleared, levelFor, levelTitle, xpFor } from "@/lib/gamification";
import { ChatOut, mocks } from "@/lib/ai/prompts";
import { SubmitBody } from "@/lib/schemas";
import { dayLetter } from "@/lib/progress";

describe("levels (same thresholds as Android Gamification.kt)", () => {
  it("starts at L1", () => expect(levelFor(0)).toEqual({ level: 1, xp: 0, levelStartXp: 0, nextLevelXp: 100 }));
  it("L2 at 100", () => expect(levelFor(100).level).toBe(2));
  it("L3 at 300", () => expect(levelFor(299).level).toBe(2));
  it("L5 at 1000", () => expect(levelFor(1000)).toMatchObject({ level: 5, levelStartXp: 1000, nextLevelXp: 1500 }));
  it("titles", () => {
    expect(levelTitle(1)).toBe("Beginner");
    expect(levelTitle(3)).toBe("Aspirant");
    expect(levelTitle(20)).toBe("Topper");
  });
  it("xp = 2/attempt + 10/correct", () => expect(xpFor(10, 6)).toBe(80));
});

describe("daily challenge", () => {
  it("3 correct within time clears", () => expect(challengeCleared(3, 170, 180, false)).toBe(true));
  it("too slow fails", () => expect(challengeCleared(5, 200, 180, false)).toBe(false));
  it("only once a day", () => expect(challengeCleared(5, 100, 180, true)).toBe(false));
  it("CHALLENGE is a valid submit type", () =>
    expect(SubmitBody.safeParse({ sessionId: "sess_1234", sessionType: "CHALLENGE", clientSubmissionId: "sub_12345678", responses: [{ questionId: "q1", timeTakenSec: 20 }] }).success).toBe(true));
});

describe("badges & chat", () => {
  it("unlocks streak7", () => {
    const b = badges({ bestStreak: 8, tookMock: false, clearedChallenge: false, reportsFiled: 0, diagnosticCompleted: true, maxQuestionsInADay: 5, attempted: 10, accuracy: 50 });
    expect(b.find((x) => x.id === "streak7")?.unlocked).toBe(true);
    expect(b.find((x) => x.id === "streak30")?.unlocked).toBe(false);
    expect(b).toHaveLength(8);
  });
  it("mock chat replies satisfy the schema", () => {
    for (const m of ["Similar question do", "Mera weak topic kya hai?", "trick?", "hello", null]) {
      expect(ChatOut.safeParse(mocks.chat(m, ["Percentage"])).success).toBe(true);
    }
  });
  it("IST weekday letter", () => expect(dayLetter("2026-11-27")).toBe("F"));
});

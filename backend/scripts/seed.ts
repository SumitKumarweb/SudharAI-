/**
 * Seeds: 50 SSC questions (same set as the app's demo mode), 15-question diagnostic pool,
 * 3 mocks, default app_config, a sample CA capsule, and the first admin (from env).
 * Idempotent. Usage: npm run db:seed
 */
import "./load-env";
import bcrypt from "bcryptjs";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { C, getClient } from "../src/lib/db";
import { DEFAULT_CONFIG } from "../src/lib/services";
import { id, istDateKey, questionHash } from "../src/lib/util";
import type { QuestionDoc } from "../src/lib/types";

type SeedQ = { key: string; subject: string; topic: string; questionText: string; options: string[]; correctIndex: number; explanationHinglish: string; targetTimeSeconds: number; inDiagnosticPool: boolean };
const data = JSON.parse(readFileSync(join(__dirname, "seed-data.json"), "utf8")) as {
  questions: SeedQ[]; mocks: { mockId: string; title: string; keys: string[]; durationMin: number; isSample: boolean }[];
};

async function main() {
  const now = new Date();
  const qs = await C.questions();
  let inserted = 0;
  for (const q of data.questions) {
    // Stable IDs (seed_q_101 …) so re-running the seed never duplicates
    const doc: QuestionDoc = {
      questionId: `seed_${q.key}`, examType: "ALL", subject: q.subject, topic: q.topic, sourceType: "PYQ_ORIGINAL",
      parentPyqId: null, pyqRef: "SudharAI original (SSC pattern)", difficulty: "MEDIUM", questionText: q.questionText,
      options: q.options, correctIndex: q.correctIndex, explanationHinglish: q.explanationHinglish, targetTimeSeconds: q.targetTimeSeconds,
      isVerified: true, inDiagnosticPool: q.inDiagnosticPool, reportedCount: 0, reportReasons: [], normHash: questionHash(q.questionText),
      createdBy: "SEED", createdAt: now, updatedAt: now,
    };
    const r = await qs.updateOne({ questionId: doc.questionId }, { $setOnInsert: doc }, { upsert: true });
    if (r.upsertedCount) inserted++;
  }
  console.log(`questions: +${inserted} (total ${await qs.countDocuments()})`);

  const mocks = await C.mocks();
  for (const m of data.mocks) {
    await mocks.updateOne({ mockId: m.mockId }, {
      $setOnInsert: { mockId: m.mockId, examType: "ALL", title: m.title, questionIds: m.keys.map((k) => `seed_${k}`), durationMin: m.durationMin, isSample: m.isSample, createdAt: now },
    }, { upsert: true });
  }
  console.log(`mocks: ${await mocks.countDocuments()}`);

  await (await C.config()).updateOne({ _id: "global_config" }, { $setOnInsert: { ...DEFAULT_CONFIG, updatedAt: now } }, { upsert: true });
  console.log("app_config: ok");

  const today = istDateKey();
  await (await C.ca()).updateOne({ dateKey: today }, {
    $setOnInsert: {
      dateKey: today, examType: "ALL", status: "PUBLISHED", publishedAt: now, publishedBy: "SEED", updatedAt: now,
      items: [
        { id: id("ca", 5), priority: "HIGH", headlineHinglish: "[Sample] RBI ki Monetary Policy Committee ne repo rate review kiya", staticGkNotes: ["RBI sthapana: 1 April 1935 (RBI Act, 1934)", "RBI headquarters: Mumbai", "MPC members: 6 (RBI Governor chair karte hain)"], sourceText: "Sample item", sourceUrl: null, mcqs: [] },
        { id: id("ca", 5), priority: "HIGH", headlineHinglish: "[Sample] ISRO ne Sriharikota se naya earth observation satellite launch kiya", staticGkNotes: ["ISRO sthapana: 15 August 1969, HQ Bengaluru", "Satish Dhawan Space Centre, Sriharikota (Andhra Pradesh)"], sourceText: "Sample item", sourceUrl: null, mcqs: [] },
        { id: id("ca", 5), priority: "MEDIUM", headlineHinglish: "[Sample] Namami Gange mission ke tahat naye projects ka review", staticGkNotes: ["Namami Gange programme: 2014 me approve hua"], sourceText: "Sample item", sourceUrl: null, mcqs: [] },
      ],
    },
  }, { upsert: true });
  console.log(`sample CA capsule: ${today}`);

  const email = process.env.ADMIN_EMAIL?.toLowerCase();
  const pass = process.env.ADMIN_PASSWORD;
  const pin = process.env.ADMIN_PIN;
  if (email && pass && pin) {
    if (pass.length < 12) throw new Error("ADMIN_PASSWORD must be at least 12 characters");
    const admins = await C.admins();
    if (!(await admins.findOne({ email }))) {
      await admins.insertOne({
        adminId: id("adm"), email, name: "Super Admin", role: "ADMIN",
        passwordHash: await bcrypt.hash(pass, 12), pinHash: await bcrypt.hash(pin, 12), createdAt: now,
      });
      console.log(`admin created: ${email}`);
    } else console.log(`admin exists: ${email}`);
  } else console.log("ADMIN_EMAIL/ADMIN_PASSWORD/ADMIN_PIN not set — skipped admin");
}

main().then(async () => (await getClient()).close()).catch((e) => { console.error(e); process.exit(1); });

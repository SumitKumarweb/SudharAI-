"use client";
import { useEffect, useState } from "react";
import { api } from "@/components/api";

type Mcq = { id?: string; questionText: string; options: string[]; correctIndex: number; explanationHinglish: string; explanationEnglish?: string };
type Item = {
  id?: string; priority: "HIGH" | "MEDIUM" | "SKIP"; category?: string; headlineHinglish: string; headlineEnglish?: string;
  summaryHinglish?: string; summaryEnglish?: string; staticGkNotes: string[]; sourceText: string; sourceUrl?: string | null; sourceName?: string | null;
  reportCount?: number; mcqs: Mcq[];
};
type Report = { dateKey: string; itemId: string; mcqId: string | null; count: number; reasons: string[]; comments: string[]; headline: string; question: string | null; sourceUrl: string | null };
const CATEGORIES = ["POLITY", "ECONOMY", "SCHEMES", "APPOINTMENTS", "AWARDS", "SPORTS", "DEFENCE", "SCIENCE", "INTERNATIONAL", "STATES", "ENVIRONMENT", "REPORTS", "OTHER"];

const istToday = () => new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata" }).format(new Date());

export default function CaStudio() {
  const [raw, setRaw] = useState("");
  const [sourceUrl, setSourceUrl] = useState("");
  const [dateKey, setDateKey] = useState(istToday());
  const [items, setItems] = useState<Item[]>([]);
  const [status, setStatus] = useState<string>("");
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [push, setPush] = useState(true);
  const [reports, setReports] = useState<Report[]>([]);
  const loadReports = () => api("/api/admin/ca/reports").then((d) => setReports(d.reports)).catch(() => {});
  useEffect(() => { loadReports(); }, []);

  async function autoFetch(force: boolean) {
    setBusy(true); setMsg(null);
    try {
      const d = await api("/api/admin/ca/run", { body: { dateKey, force } });
      const r = d.result;
      const errs = r.feedErrors?.length ? ` · feed errors: ${r.feedErrors.map((e: { source: string; error: string }) => `${e.source} (${e.error})`).join(", ")}` : "";
      setMsg({ ok: r.status !== "SKIPPED", text: `${r.status}${r.reason ? ` — ${r.reason}` : ""} · fetched ${r.fetched}, used ${r.used}${errs}` });
      const c = await api(`/api/admin/ca?dateKey=${dateKey}`);
      setItems(c.capsule?.items ?? []); setStatus(c.capsule?.status ?? "");
    } catch (e) { setMsg({ ok: false, text: (e as Error).message }); } finally { setBusy(false); }
  }
  async function resolve(r: Report) {
    const note = window.prompt("Note for reporters (optional)", "Item review karke update kar diya gaya hai. Thanks!") ?? undefined;
    await api("/api/admin/ca/reports", { body: { dateKey: r.dateKey, itemId: r.itemId, mcqId: r.mcqId, note } });
    loadReports();
  }

  useEffect(() => {
    api(`/api/admin/ca?dateKey=${dateKey}`).then((d) => {
      setItems(d.capsule?.items ?? []); setStatus(d.capsule?.status ?? "");
    }).catch(() => {});
  }, [dateKey]);

  async function generate() {
    setBusy(true); setMsg(null);
    try {
      const d = await api("/api/admin/ca/generate-draft", { body: { rawNewsText: raw, sourceUrl: sourceUrl || null } });
      setItems((prev) => [...prev, ...d.draft.items]);
      setMsg({ ok: true, text: `Draft ready: ${d.draft.items.length} items${d.escalated ? " (escalation model used)" : ""}. Fact-check every line before publishing.` });
    } catch (e) { setMsg({ ok: false, text: (e as Error).message }); } finally { setBusy(false); }
  }
  async function save(publish: boolean) {
    setBusy(true); setMsg(null);
    try {
      const d = await api("/api/admin/ca/publish", { body: { dateKey, items, status: publish ? "PUBLISHED" : "DRAFT", triggerPushNotification: publish && push } });
      setStatus(publish ? "PUBLISHED" : "DRAFT");
      setMsg({ ok: true, text: `${d.message} Push: ${d.pushNotification}` });
    } catch (e) { setMsg({ ok: false, text: (e as Error).message }); } finally { setBusy(false); }
  }
  const upd = (i: number, patch: Partial<Item>) => setItems((arr) => arr.map((it, j) => (j === i ? { ...it, ...patch } : it)));
  const updMcq = (i: number, m: number, patch: Partial<Mcq>) =>
    setItems((arr) => arr.map((it, j) => (j === i ? { ...it, mcqs: it.mcqs.map((q, k) => (k === m ? { ...q, ...patch } : q)) } : it)));

  return (
    <>
      <h1>Daily Current Affairs Publisher</h1>
      <div className="card">
        <h2>Auto · official sources (runs daily ~7:00 IST)</h2>
        <p className="small muted">Reads the allow-listed official feeds (Settings → Current affairs), picks exam-relevant releases, and writes a bilingual capsule + quiz grounded only in each release&apos;s text. Auto-publish can be turned off in Settings.</p>
        <div className="row">
          <button className="btn primary" disabled={busy} onClick={() => autoFetch(false)}>{busy ? "Working…" : `Fetch now for ${dateKey}`}</button>
          <button className="btn" disabled={busy} onClick={() => { if (window.confirm("Replace this date's capsule with a fresh auto run?")) autoFetch(true); }}>Re-run (replace)</button>
        </div>
      </div>

      {reports.length > 0 && (
        <div className="card">
          <h2>User reports · {reports.length} open</h2>
          <table><thead><tr><th>Date</th><th>Item / question</th><th>Reasons</th><th>#</th><th /></tr></thead><tbody>
            {reports.map((r) => (
              <tr key={`${r.dateKey}${r.itemId}${r.mcqId}`}>
                <td className="small">{r.dateKey}</td>
                <td><div>{r.headline}</div>{r.question && <div className="small muted">Q: {r.question}</div>}{r.comments.map((c, i) => <div key={i} className="small muted">“{c}”</div>)}{r.sourceUrl && <a className="small" href={r.sourceUrl} target="_blank" rel="noreferrer">source ↗</a>}</td>
                <td className="small">{r.reasons.join(", ")}</td>
                <td><span className="badge b-amber">{r.count}</span></td>
                <td><button className="btn" onClick={() => setDateKey(r.dateKey)}>Open</button> <button className="btn primary" onClick={() => resolve(r)}>Resolve</button></td>
              </tr>))}
          </tbody></table>
        </div>
      )}

      <div className="card">
        <h2>Step 1 · Paste raw news bullets (PIB / official sources), one per line</h2>
        <textarea value={raw} onChange={(e) => setRaw(e.target.value)} placeholder={"1. ...\n2. ..."} style={{ minHeight: 140 }} />
        <div className="row" style={{ marginTop: 8 }}>
          <input placeholder="Source URL (optional, e.g. pib.gov.in link)" value={sourceUrl} onChange={(e) => setSourceUrl(e.target.value)} />
          <button className="btn primary" disabled={busy || raw.trim().length < 20} onClick={generate}>{busy ? "Working…" : "Generate AI Draft (PRIMARY_AI_MODEL)"}</button>
        </div>
        <p className="small muted">The AI may only restate facts from your bullets. Static GK notes come from the model's general knowledge — verify them.</p>
      </div>

      <div className="card">
        <div className="row">
          <h2 style={{ margin: 0 }}>Step 2 · Review &amp; fact-check</h2>
          <input type="date" value={dateKey} onChange={(e) => setDateKey(e.target.value)} style={{ flex: "0 0 170px" }} />
          {status && <span className={`badge ${status === "PUBLISHED" ? "b-green" : "b-amber"}`} style={{ flex: "0 0 auto" }}>{status}</span>}
        </div>
        {items.length === 0 && <p className="muted">No items for this date yet.</p>}
        {items.map((it, i) => (
          <div key={i} className="card" style={{ background: "var(--canvas)", marginTop: 12 }}>
            <div className="row">
              <span className="small muted" style={{ flex: 3 }}>
                {it.sourceName && <b>{it.sourceName} · </b>}{it.sourceUrl ? <a href={it.sourceUrl} target="_blank" rel="noreferrer">open source ↗</a> : null} {(it.sourceText || "—").slice(0, 240)}
              </span>
              {!!it.reportCount && <span className="badge b-amber" style={{ flex: "0 0 auto" }}>{it.reportCount} reports</span>}
              <button className="btn danger" onClick={() => setItems((a) => a.filter((_, j) => j !== i))}>Remove</button>
            </div>
            <div className="row">
              <div style={{ flex: 1 }}><label>Headline (Hinglish)</label><input value={it.headlineHinglish} onChange={(e) => upd(i, { headlineHinglish: e.target.value })} /></div>
              <div style={{ flex: 1 }}><label>Headline (English)</label><input value={it.headlineEnglish ?? ""} onChange={(e) => upd(i, { headlineEnglish: e.target.value })} /></div>
              <div style={{ flex: "0 0 170px" }}><label>Category</label>
                <select value={it.category ?? "OTHER"} onChange={(e) => upd(i, { category: e.target.value })}>{CATEGORIES.map((c) => <option key={c}>{c}</option>)}</select></div>
            </div>
            <div className="row">
              <div style={{ flex: 1 }}><label>Summary (Hinglish)</label><textarea value={it.summaryHinglish ?? ""} onChange={(e) => upd(i, { summaryHinglish: e.target.value })} style={{ minHeight: 50 }} /></div>
              <div style={{ flex: 1 }}><label>Summary (English)</label><textarea value={it.summaryEnglish ?? ""} onChange={(e) => upd(i, { summaryEnglish: e.target.value })} style={{ minHeight: 50 }} /></div>
            </div>
            <label>Priority</label>
            <div className="row">{(["HIGH", "MEDIUM", "SKIP"] as const).map((p) => (
              <label key={p} style={{ flex: "0 0 auto", margin: 0, color: "var(--text)" }}>
                <input type="radio" style={{ width: "auto" }} checked={it.priority === p} onChange={() => upd(i, { priority: p })} /> {p}
              </label>))}
            </div>
            <label>Static GK notes (one per line)</label>
            <textarea value={it.staticGkNotes.join("\n")} onChange={(e) => upd(i, { staticGkNotes: e.target.value.split("\n").filter(Boolean) })} style={{ minHeight: 60 }} />
            {it.mcqs.map((m, k) => (
              <div key={k}>
                <label>MCQ {k + 1}</label>
                <input value={m.questionText} onChange={(e) => updMcq(i, k, { questionText: e.target.value })} />
                <div className="row" style={{ marginTop: 6 }}>
                  {m.options.map((o, oi) => (
                    <div key={oi} className="row" style={{ flex: 1, gap: 4 }}>
                      <input type="radio" style={{ width: "auto", flex: "0 0 auto" }} checked={m.correctIndex === oi} onChange={() => updMcq(i, k, { correctIndex: oi })} title="Correct" />
                      <input value={o} onChange={(e) => updMcq(i, k, { options: m.options.map((x, xi) => (xi === oi ? e.target.value : x)) })} />
                    </div>
                  ))}
                </div>
                <div className="row">
                  <div style={{ flex: 1 }}><label>Explanation (Hinglish)</label><input value={m.explanationHinglish} onChange={(e) => updMcq(i, k, { explanationHinglish: e.target.value })} /></div>
                  <div style={{ flex: 1 }}><label>Explanation (English)</label><input value={m.explanationEnglish ?? ""} onChange={(e) => updMcq(i, k, { explanationEnglish: e.target.value })} /></div>
                </div>
              </div>
            ))}
          </div>
        ))}
        <div className="row" style={{ marginTop: 12 }}>
          <button className="btn" onClick={() => setItems((a) => [...a, { priority: "MEDIUM", headlineHinglish: "", staticGkNotes: [], sourceText: "", mcqs: [{ questionText: "", options: ["", "", "", ""], correctIndex: 0, explanationHinglish: "" }] }])}>+ Add item</button>
          <div style={{ flex: 1 }} />
          <label style={{ flex: "0 0 auto", margin: 0, color: "var(--text)" }}><input type="checkbox" style={{ width: "auto" }} checked={push} onChange={(e) => setPush(e.target.checked)} /> Push notification</label>
          <button className="btn" disabled={busy || !items.length} onClick={() => save(false)}>Save draft</button>
          <button className="btn primary" disabled={busy || !items.length} onClick={() => save(true)}>Publish Today&apos;s Capsule</button>
        </div>
        {msg && <div className={msg.ok ? "okmsg" : "err"}>{msg.text}</div>}
      </div>
    </>
  );
}

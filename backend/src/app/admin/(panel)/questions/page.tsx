"use client";
import { Suspense, useCallback, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import { api } from "@/components/api";

type Q = {
  questionId: string; examType: string; subject: string; topic: string; sourceType: string; questionText: string;
  options: string[]; correctIndex: number; explanationHinglish: string; isVerified: boolean; reportedCount: number;
  reportReasons: string[]; inDiagnosticPool: boolean; targetTimeSeconds: number;
};

function Bank() {
  const sp = useSearchParams();
  const [f, setF] = useState({
    reportedOnly: sp.get("reportedOnly") ?? "", isVerified: sp.get("isVerified") ?? "", examType: "", subject: "", sourceType: "", q: "", page: 1,
  });
  const [data, setData] = useState<{ questions: Q[]; pagination: { totalRecords: number; totalPages: number } } | null>(null);
  const [edit, setEdit] = useState<Q | null>(null);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [importText, setImportText] = useState("");

  const load = useCallback(() => {
    const qs = new URLSearchParams(Object.entries(f).filter(([, v]) => v !== "").map(([k, v]) => [k, String(v)]));
    api(`/api/admin/questions?${qs}`).then(setData).catch((e) => setMsg({ ok: false, text: e.message }));
  }, [f]);
  useEffect(load, [load]);

  async function act(fn: () => Promise<unknown>, ok: string) {
    setMsg(null);
    try { await fn(); setMsg({ ok: true, text: ok }); load(); } catch (e) { setMsg({ ok: false, text: (e as Error).message }); }
  }
  const approve = (q: Q) => act(() => api(`/api/admin/questions/${q.questionId}`, { method: "PATCH", body: { isVerified: true, resetReports: true } }), "Approved");
  const del = (q: Q) => confirm("Permanently delete this question?") && act(() => api(`/api/admin/questions/${q.questionId}`, { method: "DELETE" }), "Deleted");
  const twins = (q: Q) => act(() => api("/api/admin/questions/generate-twins", { body: { questionId: q.questionId, count: 4 } }), "Twins generated (unverified)");
  const saveEdit = () => edit && act(async () => {
    const { questionText, options, correctIndex, explanationHinglish, topic, targetTimeSeconds, inDiagnosticPool } = edit;
    await api(`/api/admin/questions/${edit.questionId}`, { method: "PATCH", body: { questionText, options, correctIndex, explanationHinglish, topic, targetTimeSeconds, inDiagnosticPool, isVerified: true, resetReports: true } });
    setEdit(null);
  }, "Saved & verified");

  function parseImport(): unknown[] {
    const t = importText.trim();
    if (t.startsWith("[")) return JSON.parse(t);
    // CSV: subject,topic,questionText,optA,optB,optC,optD,correctIndex(0-3),explanation,targetTimeSeconds,examType
    return t.split("\n").filter(Boolean).slice(1).map((line) => {
      const c = line.match(/("([^"]|"")*"|[^,]*)(,|$)/g)!.map((x) => x.replace(/,$/, "").replace(/^"|"$/g, "").replace(/""/g, '"'));
      return { subject: c[0], topic: c[1], questionText: c[2], options: [c[3], c[4], c[5], c[6]], correctIndex: Number(c[7]), explanationHinglish: c[8] ?? "", targetTimeSeconds: Number(c[9] || 45), examType: c[10] || "ALL" };
    });
  }
  const doImport = () => act(async () => {
    const r = await api("/api/admin/questions", { body: { questions: parseImport() } });
    setImportText(""); setMsg({ ok: true, text: `Inserted ${r.inserted}, skipped duplicates ${r.skippedDuplicates}` });
  }, "Imported");

  const set = (k: keyof typeof f) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => setF({ ...f, [k]: e.target.value, page: 1 });

  return (
    <>
      <h1>Question Bank Moderation</h1>
      <div className="card">
        <div className="row">
          <select value={f.reportedOnly === "true" ? "reported" : f.isVerified === "false" ? "unverified" : f.isVerified === "true" ? "verified" : ""}
            onChange={(e) => setF({ ...f, page: 1, reportedOnly: e.target.value === "reported" ? "true" : "", isVerified: e.target.value === "unverified" ? "false" : e.target.value === "verified" ? "true" : "" })}>
            <option value="">All items</option><option value="reported">Flagged items only</option>
            <option value="unverified">Unverified AI generations</option><option value="verified">Verified</option>
          </select>
          <select value={f.examType} onChange={set("examType")}><option value="">All exams</option><option>SSC_CGL</option><option>SSC_CHSL</option></select>
          <select value={f.subject} onChange={set("subject")}>
            <option value="">All subjects</option><option>Quantitative Aptitude</option><option>Reasoning</option><option>English</option><option>General Awareness</option>
          </select>
          <select value={f.sourceType} onChange={set("sourceType")}><option value="">All sources</option><option>PYQ_ORIGINAL</option><option>PYQ_TWIN</option></select>
          <input placeholder="Search text or ID" value={f.q} onChange={set("q")} />
        </div>
      </div>
      {msg && <div className={msg.ok ? "okmsg" : "err"}>{msg.text}</div>}
      <div className="card">
        <table>
          <thead><tr><th>ID / Source</th><th>Question preview</th><th>Reports</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            {data?.questions.map((q) => (
              <tr key={q.questionId}>
                <td className="small">#{q.questionId}<br /><span className="muted">{q.sourceType}</span><br /><span className="muted">{q.topic}</span></td>
                <td style={{ maxWidth: 460 }}>
                  {q.questionText.slice(0, 140)}{q.questionText.length > 140 ? "…" : ""}
                  <div className="small muted">Options: {q.options.map((o, i) => (i === q.correctIndex ? `[${o}]` : o)).join(" · ")}</div>
                  {q.reportReasons.length > 0 && <div className="small" style={{ color: "var(--amber)" }}>Reason: {q.reportReasons.slice(-2).join(" | ")}</div>}
                </td>
                <td>{q.reportedCount > 0 ? <span className="badge b-amber">{q.reportedCount} flags</span> : "—"}</td>
                <td>{q.isVerified ? <span className="badge b-green">VERIFIED</span> : <span className="badge b-amber">UNVERIFIED</span>}
                  {q.inDiagnosticPool && <div><span className="badge b-blue">DIAGNOSTIC</span></div>}</td>
                <td><div style={{ display: "grid", gap: 4 }}>
                  <button className="btn" onClick={() => setEdit({ ...q })}>Edit</button>
                  <button className="btn ok" onClick={() => approve(q)}>Approve</button>
                  {q.sourceType === "PYQ_ORIGINAL" && <button className="btn" onClick={() => twins(q)}>+ Twins</button>}
                  <button className="btn danger" onClick={() => del(q)}>Delete</button>
                </div></td>
              </tr>
            ))}
          </tbody>
        </table>
        {data && (
          <div className="row" style={{ marginTop: 10 }}>
            <span className="muted">{data.pagination.totalRecords} records</span>
            <div style={{ flex: 1 }} />
            <button className="btn" disabled={f.page <= 1} onClick={() => setF({ ...f, page: f.page - 1 })}>Prev</button>
            <span style={{ flex: "0 0 auto" }}>{f.page} / {Math.max(1, data.pagination.totalPages)}</span>
            <button className="btn" disabled={f.page >= data.pagination.totalPages} onClick={() => setF({ ...f, page: f.page + 1 })}>Next</button>
          </div>
        )}
      </div>

      {edit && (
        <div className="card" style={{ border: "2px solid var(--primary)" }}>
          <h2>Edit #{edit.questionId}</h2>
          <label>Question</label><textarea value={edit.questionText} onChange={(e) => setEdit({ ...edit, questionText: e.target.value })} />
          <label>Options (select correct)</label>
          {edit.options.map((o, i) => (
            <div className="row" key={i} style={{ marginBottom: 4 }}>
              <input type="radio" style={{ width: "auto", flex: "0 0 auto" }} checked={edit.correctIndex === i} onChange={() => setEdit({ ...edit, correctIndex: i })} />
              <input value={o} onChange={(e) => setEdit({ ...edit, options: edit.options.map((x, j) => (j === i ? e.target.value : x)) })} />
            </div>
          ))}
          <label>Explanation (Hinglish)</label><textarea value={edit.explanationHinglish} onChange={(e) => setEdit({ ...edit, explanationHinglish: e.target.value })} />
          <div className="row">
            <div><label>Topic</label><input value={edit.topic} onChange={(e) => setEdit({ ...edit, topic: e.target.value })} /></div>
            <div><label>Target time (sec)</label><input type="number" value={edit.targetTimeSeconds} onChange={(e) => setEdit({ ...edit, targetTimeSeconds: Number(e.target.value) })} /></div>
            <div><label>Diagnostic pool</label><select value={String(edit.inDiagnosticPool)} onChange={(e) => setEdit({ ...edit, inDiagnosticPool: e.target.value === "true" })}><option value="false">No</option><option value="true">Yes</option></select></div>
          </div>
          <div className="row" style={{ marginTop: 12 }}><div style={{ flex: 1 }} /><button className="btn" onClick={() => setEdit(null)}>Cancel</button><button className="btn primary" onClick={saveEdit}>Save &amp; verify</button></div>
        </div>
      )}

      <div className="card">
        <h2>Bulk import (JSON array or CSV)</h2>
        <p className="small muted">CSV header: subject,topic,questionText,optA,optB,optC,optD,correctIndex,explanation,targetTimeSeconds,examType (correctIndex is 0–3)</p>
        <textarea value={importText} onChange={(e) => setImportText(e.target.value)} style={{ minHeight: 120, fontFamily: "monospace", fontSize: 12 }} />
        <div style={{ marginTop: 8 }}><button className="btn primary" disabled={!importText.trim()} onClick={doImport}>Import</button></div>
      </div>
    </>
  );
}

export default function Page() { return <Suspense><Bank /></Suspense>; }

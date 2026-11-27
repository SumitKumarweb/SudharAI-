"use client";
import { useEffect, useState } from "react";
import { api, fmtDate } from "@/components/api";

type Cfg = {
  isMaintenanceMode: boolean; maintenanceMessage: string; estimatedEta?: string | null; minSupportedVersionCode: number; latestVersionCode: number;
  updateUrl: string; forceUpdateTitle: string; forceUpdateBody: string; diagnostic: { questionCount: number; durationSec: number };
  topicTargetTimes: Record<string, number>; examDates: Record<string, string>;
  ca?: { autoPublish: boolean; sources: { name: string; url: string; enabled: boolean }[] };
};

export default function Settings() {
  const [c, setC] = useState<Cfg | null>(null);
  const [times, setTimes] = useState("");
  const [dates, setDates] = useState("");
  const [logs, setLogs] = useState<{ action: string; adminId: string; targetId?: string; createdAt: string; details: unknown }[]>([]);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);

  useEffect(() => {
    api("/api/admin/config").then((d) => {
      setC(d.config);
      setTimes(Object.entries(d.config.topicTargetTimes).map(([k, v]) => `${k}=${v}`).join("\n"));
      setDates(Object.entries(d.config.examDates).map(([k, v]) => `${k}=${v}`).join("\n"));
    });
    api("/api/admin/audit").then((d) => setLogs(d.logs)).catch(() => {});
  }, []);
  if (!c) return <p className="muted">Loading…</p>;

  const kv = (s: string) => Object.fromEntries(s.split("\n").map((l) => l.split("=").map((x) => x.trim())).filter((p) => p.length === 2 && p[0] && p[1]));
  async function save() {
    setMsg(null);
    try {
      const t = kv(times);
      const d = await api("/api/admin/config", {
        method: "PUT",
        body: { ...c, estimatedEta: c!.estimatedEta || null, topicTargetTimes: Object.fromEntries(Object.entries(t).map(([k, v]) => [k, Number(v)])), examDates: kv(dates) },
      });
      setC(d.config); setMsg({ ok: true, text: "Settings saved. Apps pick this up on next launch." });
    } catch (e) { setMsg({ ok: false, text: (e as Error).message }); }
  }
  const set = (p: Partial<Cfg>) => setC({ ...c, ...p });

  return (
    <>
      <h1>Settings</h1>
      <div className="card" style={c.isMaintenanceMode ? { border: "2px solid var(--amber)" } : {}}>
        <h2>Maintenance mode</h2>
        <label style={{ color: "var(--text)" }}><input type="checkbox" style={{ width: "auto" }} checked={c.isMaintenanceMode} onChange={(e) => set({ isMaintenanceMode: e.target.checked })} /> App is in maintenance (all app APIs return 503)</label>
        <label>Hinglish notice</label><input value={c.maintenanceMessage} onChange={(e) => set({ maintenanceMessage: e.target.value })} />
        <label>Estimated back-online (ISO, optional)</label><input value={c.estimatedEta ?? ""} placeholder="2026-12-01T18:00:00+05:30" onChange={(e) => set({ estimatedEta: e.target.value })} />
      </div>
      <div className="card">
        <h2>Version policy</h2>
        <div className="row">
          <div><label>minSupportedVersionCode (force update below this)</label><input type="number" value={c.minSupportedVersionCode} onChange={(e) => set({ minSupportedVersionCode: Number(e.target.value) })} /></div>
          <div><label>latestVersionCode (soft update banner)</label><input type="number" value={c.latestVersionCode} onChange={(e) => set({ latestVersionCode: Number(e.target.value) })} /></div>
        </div>
        <label>Update URL</label><input value={c.updateUrl} onChange={(e) => set({ updateUrl: e.target.value })} />
        <label>Force update title</label><input value={c.forceUpdateTitle} onChange={(e) => set({ forceUpdateTitle: e.target.value })} />
        <label>Force update body</label><input value={c.forceUpdateBody} onChange={(e) => set({ forceUpdateBody: e.target.value })} />
      </div>
      <div className="card">
        <h2>Diagnostic engine</h2>
        <div className="row">
          <div><label>Questions</label><input type="number" value={c.diagnostic.questionCount} onChange={(e) => set({ diagnostic: { ...c.diagnostic, questionCount: Number(e.target.value) } })} /></div>
          <div><label>Duration (sec)</label><input type="number" value={c.diagnostic.durationSec} onChange={(e) => set({ diagnostic: { ...c.diagnostic, durationSec: Number(e.target.value) } })} /></div>
        </div>
        <p className="small muted">Pool: mark questions as &quot;Diagnostic pool&quot; in Question Bank → Edit.</p>
        <label>Topic target times — Time Trap = over 1.4× this (one per line: Topic=seconds)</label>
        <textarea value={times} onChange={(e) => setTimes(e.target.value)} placeholder={"Algebra=60\nPercentage=45"} />
        <label>Exam dates for countdowns (one per line: EXAM=YYYY-MM-DD)</label>
        <textarea value={dates} onChange={(e) => setDates(e.target.value)} placeholder={"SSC_CGL=2027-06-15"} />
      </div>
      <div className="card">
        <h2>Current affairs (free for all users)</h2>
        <label style={{ color: "var(--text)" }}>
          <input type="checkbox" style={{ width: "auto" }} checked={c.ca?.autoPublish ?? true}
            onChange={(e) => set({ ca: { sources: c.ca?.sources ?? [], autoPublish: e.target.checked } })} /> Auto-publish the daily capsule (off = saved as DRAFT for review in CA Studio)
        </label>
        <p className="small muted">Only official sources. Every item must link to the same domain as its feed. Use https feed URLs.</p>
        {(c.ca?.sources ?? []).map((src, i) => (
          <div className="row" key={i} style={{ marginTop: 6 }}>
            <input type="checkbox" style={{ width: "auto", flex: "0 0 auto" }} checked={src.enabled} title="Enabled"
              onChange={(e) => set({ ca: { autoPublish: c.ca?.autoPublish ?? true, sources: c.ca!.sources.map((x, j) => (j === i ? { ...x, enabled: e.target.checked } : x)) } })} />
            <input style={{ flex: "0 0 140px" }} value={src.name} onChange={(e) => set({ ca: { autoPublish: c.ca?.autoPublish ?? true, sources: c.ca!.sources.map((x, j) => (j === i ? { ...x, name: e.target.value } : x)) } })} />
            <input value={src.url} onChange={(e) => set({ ca: { autoPublish: c.ca?.autoPublish ?? true, sources: c.ca!.sources.map((x, j) => (j === i ? { ...x, url: e.target.value } : x)) } })} />
            <button className="btn danger" onClick={() => set({ ca: { autoPublish: c.ca?.autoPublish ?? true, sources: c.ca!.sources.filter((_, j) => j !== i) } })}>Remove</button>
          </div>
        ))}
        <button className="btn" style={{ marginTop: 8 }} onClick={() => set({ ca: { autoPublish: c.ca?.autoPublish ?? true, sources: [...(c.ca?.sources ?? []), { name: "", url: "https://", enabled: false }] } })}>+ Add official feed</button>
      </div>
      {msg && <div className={msg.ok ? "okmsg" : "err"}>{msg.text}</div>}
      <button className="btn primary" onClick={save}>Save settings</button>
      <div className="card" style={{ marginTop: 16 }}>
        <h2>Audit log (latest 100)</h2>
        <table><tbody>{logs.map((l, i) => (
          <tr key={i}><td className="small">{fmtDate(l.createdAt)}</td><td><b>{l.action}</b></td><td className="small muted">{l.targetId}</td><td className="small">{JSON.stringify(l.details).slice(0, 140)}</td></tr>
        ))}</tbody></table>
      </div>
    </>
  );
}

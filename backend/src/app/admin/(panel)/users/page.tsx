"use client";
import { useState } from "react";
import { api, fmtDate } from "@/components/api";

type U = {
  userId: string; name: string; email: string; phone?: string; status: string; planTier: string; isPro: boolean; proExpiresAt?: string;
  createdAt: string; diagnosticScore?: number; weakTopics: { topic: string; subject?: string; errorRate: number }[];
  doubtsUsedToday: number; dailyDoubtLimit: number; activeDeviceName?: string; activeDeviceId?: string; deviceSwitchesToday: number;
  blockReason?: string; adminNotes?: string; targetExam?: string; attemptsToday: number;
};

export default function Users() {
  const [q, setQ] = useState("");
  const [list, setList] = useState<{ userId: string; name: string; email: string; planTier: string; status: string }[]>([]);
  const [u, setU] = useState<U | null>(null);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [plan, setPlan] = useState("PRO");
  const [expiry, setExpiry] = useState("");
  const [note, setNote] = useState("");
  const [resetQuota, setResetQuota] = useState(false);
  const [blockReason, setBlockReason] = useState("");

  const search = async () => { setMsg(null); try { setList((await api(`/api/admin/users?q=${encodeURIComponent(q)}`)).users); } catch (e) { setMsg({ ok: false, text: (e as Error).message }); } };
  const open = async (id: string) => { const d = await api(`/api/admin/users/${id}`); setU(d.user); setNote(d.user.adminNotes ?? ""); };
  async function act(fn: () => Promise<unknown>, ok: string) {
    setMsg(null);
    try { await fn(); setMsg({ ok: true, text: ok }); if (u) await open(u.userId); } catch (e) { setMsg({ ok: false, text: (e as Error).message }); }
  }
  const applyPlan = () => u && act(() => api(`/api/admin/users/${u.userId}/subscription`, {
    method: "PATCH",
    body: { isPro: plan === "PRO", proExpiresAt: plan === "PRO" && expiry ? new Date(expiry + "T23:59:59+05:30").toISOString() : undefined, proGrantedBy: "ADMIN_MANUAL", resetPhotoDoubtsToday: resetQuota, adminNotes: note },
  }), "User access updated");
  const status = (body: Record<string, unknown>, ok: string) => u && act(() => api(`/api/admin/users/${u.userId}/status`, { method: "PATCH", body }), ok);

  return (
    <>
      <h1>User Access Control</h1>
      <div className="card">
        <div className="row">
          <input placeholder="Email / phone / user ID / name" value={q} onChange={(e) => setQ(e.target.value)} onKeyDown={(e) => e.key === "Enter" && search()} />
          <button className="btn primary" onClick={search}>Search</button>
        </div>
        {list.length > 0 && (
          <table style={{ marginTop: 10 }}><tbody>
            {list.map((x) => (
              <tr key={x.userId} style={{ cursor: "pointer" }} onClick={() => open(x.userId)}>
                <td>{x.name}</td><td>{x.email}</td><td className="small muted">{x.userId}</td>
                <td><span className={`badge ${x.planTier === "PRO" ? "b-green" : "b-blue"}`}>{x.planTier}</span></td>
                <td>{x.status === "BLOCKED" && <span className="badge b-red">BLOCKED</span>}</td>
              </tr>
            ))}
          </tbody></table>
        )}
      </div>
      {msg && <div className={msg.ok ? "okmsg" : "err"}>{msg.text}</div>}
      {u && (
        <>
          <div className="card">
            <h2>User profile: {u.name} <span className="muted small">({u.userId})</span></h2>
            <table><tbody>
              <tr><td>Email / Phone</td><td>{u.email} {u.phone ? `· ${u.phone}` : ""}</td><td>Registered</td><td>{fmtDate(u.createdAt)}</td></tr>
              <tr><td>Status</td><td>{u.status === "BLOCKED" ? <span className="badge b-red">BLOCKED</span> : <span className="badge b-green">ACTIVE</span>} {u.blockReason}</td><td>Target</td><td>{u.targetExam ?? "—"}</td></tr>
              <tr><td>Plan</td><td>{u.isPro ? `PRO till ${fmtDate(u.proExpiresAt)}` : "FREE"}</td><td>Doubts used today</td><td>{u.doubtsUsedToday} / {u.dailyDoubtLimit}</td></tr>
              <tr><td>Diagnostic score</td><td>{u.diagnosticScore ?? "—"}</td><td>Attempts today</td><td>{u.attemptsToday}</td></tr>
              <tr><td>Active device</td><td>{u.activeDeviceName ?? "—"} <span className="small muted">{u.activeDeviceId}</span></td><td>Device switches today</td><td>{u.deviceSwitchesToday} / 2</td></tr>
              <tr><td>Top weakness</td><td colSpan={3}>{u.weakTopics.slice(0, 3).map((w) => `${w.topic} (${Math.round(w.errorRate * 100)}% errors)`).join(", ") || "—"}</td></tr>
            </tbody></table>
          </div>
          <div className="card">
            <h2>Manual override controls</h2>
            <div className="row">
              <div><label>Action</label><select value={plan} onChange={(e) => setPlan(e.target.value)}><option value="PRO">Upgrade to PRO Pass</option><option value="FREE">Downgrade to FREE</option></select></div>
              {plan === "PRO" && <div><label>Expiry date</label><input type="date" value={expiry} onChange={(e) => setExpiry(e.target.value)} /></div>}
            </div>
            <label>Admin note (required — reason for manual intervention)</label>
            <input value={note} onChange={(e) => setNote(e.target.value)} placeholder="e.g. Manual UPI transaction verified TXN_..." />
            <label style={{ color: "var(--text)" }}><input type="checkbox" style={{ width: "auto" }} checked={resetQuota} onChange={(e) => setResetQuota(e.target.checked)} /> Reset daily photo doubt quota to 0</label>
            <div className="row" style={{ marginTop: 12 }}>
              <button className="btn primary" disabled={note.trim().length < 3} onClick={applyPlan}>Apply user access changes</button>
              <button className="btn" onClick={() => status({ resetDeviceLock: true }, "Device lock reset")}>Reset device lock</button>
              <button className="btn" onClick={() => status({ forceLogout: true }, "User logged out")}>Force logout</button>
            </div>
            <hr style={{ border: 0, borderTop: "1px solid var(--border)", margin: "16px 0" }} />
            {u.status === "BLOCKED" ? (
              <button className="btn ok" onClick={() => status({ status: "ACTIVE" }, "User unblocked")}>Unblock account</button>
            ) : (
              <div className="row">
                <input placeholder="Block reason (mandatory, logged)" value={blockReason} onChange={(e) => setBlockReason(e.target.value)} />
                <button className="btn danger" disabled={blockReason.trim().length < 5} onClick={() => status({ status: "BLOCKED", blockReason }, "User blocked")}>Block account</button>
              </div>
            )}
          </div>
        </>
      )}
    </>
  );
}

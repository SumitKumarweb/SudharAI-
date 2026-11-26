"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { api } from "@/components/api";

type Stats = {
  users: { totalUsers: number; newToday: number; dauToday: number; proUsersActive: number; comingSoonInterest: Record<string, number> };
  aiMetricsToday: { totalCalls: number; photoDoubtsCount: number; pyqTwinCount: number; caGenCount: number; stepEasierCount: number; cacheHitRatePercent: number; estimatedCostUsdToday: number; latencyP50Ms: number; latencyP95Ms: number };
  moderation: { unverifiedQuestions: number; reportedQuestionsCount: number };
};

export default function Overview() {
  const [s, setS] = useState<Stats | null>(null);
  const [err, setErr] = useState("");
  useEffect(() => { api("/api/admin/stats/overview").then((d) => setS(d.data)).catch((e) => setErr(e.message)); }, []);
  if (err) return <div className="err">{err}</div>;
  if (!s) return <p className="muted">Loading…</p>;
  const ai = s.aiMetricsToday;
  const rows = [
    ["Photo Doubts", ai.photoDoubtsCount], ["PYQ Twins", ai.pyqTwinCount], ["Step Easier", ai.stepEasierCount], ["CA Generator", ai.caGenCount],
  ] as const;
  return (
    <>
      <h1>Overview</h1>
      <div className="grid4">
        <div className="card kpi"><div className="l">Total users</div><div className="v">{s.users.totalUsers.toLocaleString("en-IN")}</div><div className="small muted">+{s.users.newToday} today</div></div>
        <div className="card kpi"><div className="l">Active DAU (today)</div><div className="v">{s.users.dauToday}</div><div className="small muted">{s.users.proUsersActive} Pro active</div></div>
        <div className="card kpi"><div className="l">Cache hit rate</div><div className="v">{ai.cacheHitRatePercent}%</div><div className="small muted">MongoDB cache</div></div>
        <div className="card kpi"><div className="l">Est. daily cost</div><div className="v">${ai.estimatedCostUsdToday.toFixed(3)}</div><div className="small muted">p50 {ai.latencyP50Ms}ms · p95 {ai.latencyP95Ms}ms</div></div>
      </div>
      <div className="card">
        <h2>System alerts queue</h2>
        <div className="row"><span>⚠ {s.moderation.reportedQuestionsCount} questions flagged by users</span><Link className="btn" href="/admin/questions?reportedOnly=true">Review queue →</Link></div>
        <div className="row" style={{ marginTop: 8 }}><span>⚠ {s.moderation.unverifiedQuestions} AI-generated questions pending verification</span><Link className="btn" href="/admin/questions?isVerified=false">Approve items →</Link></div>
      </div>
      <div className="card">
        <h2>AI API usage (today) — {ai.totalCalls} calls</h2>
        {rows.map(([label, n]) => (
          <div key={label} className="row" style={{ marginBottom: 8 }}>
            <span style={{ flex: "0 0 120px" }}>{label}</span>
            <div className="bar" style={{ flex: 1 }}><span style={{ width: `${ai.totalCalls ? (n / ai.totalCalls) * 100 : 0}%` }} /></div>
            <span style={{ flex: "0 0 120px" }} className="small">{n} calls ({ai.totalCalls ? ((n / ai.totalCalls) * 100).toFixed(1) : 0}%)</span>
          </div>
        ))}
      </div>
      <div className="card">
        <h2>"Notify Me" demand (Coming Soon exams)</h2>
        {Object.keys(s.users.comingSoonInterest).length === 0 ? <p className="muted">No signups yet.</p> :
          <table><tbody>{Object.entries(s.users.comingSoonInterest).map(([k, v]) => <tr key={k}><td>{k}</td><td>{v}</td></tr>)}</tbody></table>}
      </div>
    </>
  );
}

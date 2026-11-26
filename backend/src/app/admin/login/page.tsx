"use client";
import { useState, Suspense } from "react";
import { useSearchParams } from "next/navigation";
import { api } from "@/components/api";

function LoginForm() {
  const params = useSearchParams();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [secretPin, setPin] = useState("");
  const [err, setErr] = useState("");
  const [busy, setBusy] = useState(false);
  async function submit(e: React.FormEvent) {
    e.preventDefault(); setBusy(true); setErr("");
    try {
      await api("/api/admin/auth/login", { body: { email, password, secretPin } });
      const next = params.get("next");
      window.location.href = next && next.startsWith("/admin") ? next : "/admin";
    } catch (e) { setErr((e as Error).message); } finally { setBusy(false); }
  }
  return (
    <form onSubmit={submit} className="card" style={{ maxWidth: 380, margin: "12vh auto" }}>
      <h1>SudharAI Admin</h1>
      <label>Email</label><input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoFocus />
      <label>Password</label><input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required />
      <label>Secret PIN</label><input type="password" inputMode="numeric" value={secretPin} onChange={(e) => setPin(e.target.value)} required />
      {err && <div className="err">{err}</div>}
      <div style={{ marginTop: 16 }}><button className="btn primary" disabled={busy} style={{ width: "100%" }}>{busy ? "Signing in…" : "Sign in"}</button></div>
      <p className="small muted">Session expires after 8 hours.</p>
    </form>
  );
}

export default function Login() {
  return <Suspense><LoginForm /></Suspense>;
}

"use client";
import { useState } from "react";

export default function DeleteAccount() {
  const [email, setEmail] = useState("");
  const [done, setDone] = useState("");
  const [err, setErr] = useState("");
  async function submit(e: React.FormEvent) {
    e.preventDefault(); setErr("");
    const r = await fetch("/api/public/deletion-request", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ email }) });
    if (r.ok) setDone("Request received. We'll delete your account and data within 30 days and email you when it's done.");
    else setErr((await r.json().catch(() => ({})))?.error?.message || "Something went wrong");
  }
  return (
    <div className="legal">
      <h1>Delete your SudharAI account</h1>
      <p><b>Fastest:</b> open the app → <b>Profile → Delete Account</b>. Deletion is immediate.</p>
      <p>If you no longer have the app, request deletion here with the Google email you signed in with:</p>
      {done ? <div className="okmsg">{done}</div> : (
        <form onSubmit={submit} className="row">
          <input type="email" required placeholder="you@gmail.com" value={email} onChange={(e) => setEmail(e.target.value)} />
          <button className="btn danger">Request deletion</button>
        </form>
      )}
      {err && <div className="err">{err}</div>}
      <h2 style={{ marginTop: 24 }}>What gets deleted</h2>
      <p>Your profile, answers, analytics and doubt history. We keep payment records as required for tax and refund purposes, without your study data. Cancel any active subscription separately in Google Play.</p>
    </div>
  );
}

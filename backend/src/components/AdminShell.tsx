"use client";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState, type ReactNode } from "react";
import { api } from "./api";

const NAV = [
  { href: "/admin", label: "Overview", key: "D" },
  { href: "/admin/ca-studio", label: "CA Studio", key: "C" },
  { href: "/admin/questions", label: "Question Bank", key: "Q" },
  { href: "/admin/users", label: "Users & Pro", key: "U" },
  { href: "/admin/settings", label: "Settings", key: "S" },
];

export function AdminShell({ children }: { children: ReactNode }) {
  const path = usePathname();
  const [cost, setCost] = useState<number | null>(null);
  useEffect(() => {
    api("/api/admin/stats/overview").then((d) => setCost(d.data.aiMetricsToday.estimatedCostUsdToday)).catch(() => {});
  }, [path]);
  async function logout() {
    await api("/api/admin/auth/logout", { method: "POST" }).catch(() => {});
    window.location.href = "/admin/login";
  }
  return (
    <div className="shell">
      <aside className="side">
        <div className="brand">SUDHAR AI ADMIN</div>
        <nav className="nav">
          {NAV.map((n) => (
            <Link key={n.href} href={n.href} className={(n.href === "/admin" ? path === "/admin" : path.startsWith(n.href)) ? "active" : ""}>
              <span className="muted">[{n.key}]</span> {n.label}
            </Link>
          ))}
        </nav>
      </aside>
      <div>
        <div className="top">
          <div style={{ flex: 1 }} />
          <span className="badge b-blue">{cost === null ? "…" : `$${cost.toFixed(3)} USD/day`}</span>
          <button className="btn" onClick={logout}>Logout</button>
        </div>
        <main className="main">{children}</main>
      </div>
    </div>
  );
}

import "./globals.css";
import type { ReactNode } from "react";

export const metadata = { title: "SudharAI", description: "AI mentor for SSC aspirants" };

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}

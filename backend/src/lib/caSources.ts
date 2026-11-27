import type { CaSource } from "./types";

/**
 * Official, verified sources only. Every news item we use must link back to the SAME official domain
 * as its feed (e.g. a PIB feed item must point to *.pib.gov.in), so third-party pages never sneak in.
 */
export interface RawNews {
  source: string;
  title: string;
  link: string;
  pubDate: Date | null;
  description: string;
}

const UA = "SudharAI-CA-Bot/1.0 (+https://sudharai.com)";

const decode = (s: string) =>
  s.replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'").replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)));

export const stripHtml = (s: string) =>
  decode(s)
    .replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>|<nav[\s\S]*?<\/nav>|<footer[\s\S]*?<\/footer>|<header[\s\S]*?<\/header>/gi, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim();

const baseDomain = (u: string) => new URL(u).hostname.replace(/^www\./, "").toLowerCase();

/** True when `link` is on the same official domain as the feed. */
export function isSameOfficialDomain(feedUrl: string, link: string) {
  try {
    const base = baseDomain(feedUrl);
    const host = new URL(link).hostname.toLowerCase();
    return (host === base || host.endsWith("." + base)) && new URL(link).protocol.startsWith("http");
  } catch {
    return false;
  }
}

async function get(url: string, timeoutMs: number) {
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const r = await fetch(url, { headers: { "user-agent": UA, accept: "application/rss+xml, application/xml, text/xml, text/html" }, signal: ctrl.signal, cache: "no-store" });
    if (!r.ok) throw new Error(`HTTP ${r.status}`);
    return await r.text();
  } finally {
    clearTimeout(t);
  }
}

export function parseRss(xml: string, source: CaSource): RawNews[] {
  const items = xml.match(/<item[\s>][\s\S]*?<\/item>/gi) ?? [];
  const tag = (block: string, name: string) => {
    const m = block.match(new RegExp(`<${name}[^>]*>([\\s\\S]*?)<\\/${name}>`, "i"));
    return m ? decode(m[1]).trim() : "";
  };
  return items.map((b) => {
    const pd = tag(b, "pubDate");
    const d = pd ? new Date(pd) : null;
    return {
      source: source.name,
      title: stripHtml(tag(b, "title")).slice(0, 300),
      link: tag(b, "link").trim(),
      pubDate: d && !Number.isNaN(d.getTime()) ? d : null,
      description: stripHtml(tag(b, "description")).slice(0, 1200),
    };
  }).filter((n) => n.title && n.link && isSameOfficialDomain(source.url, n.link));
}

/** Routine notices that are never asked in SSC — skipped before any AI call (saves tokens). */
const LOW_YIELD = /money market operations|treasury bills?|auction (of|result)|cut-?off|state government securities|monetary penalty|reverse repo .*auction|vrr|weekly statistical|tender|corrigendum|recruitment|cancels certificate of registration/i;

export async function fetchOfficialNews(sources: CaSource[], sinceHours = 30) {
  const since = Date.now() - sinceHours * 3600_000;
  const errors: { source: string; error: string }[] = [];
  const all: RawNews[] = [];
  await Promise.all(sources.filter((s) => s.enabled).map(async (s) => {
    try {
      const list = parseRss(await get(s.url, 12_000), s);
      all.push(...list.filter((n) => !n.pubDate || n.pubDate.getTime() >= since).slice(0, 60));
    } catch (e) {
      errors.push({ source: s.name, error: (e as Error).message });
    }
  }));
  const seen = new Set<string>();
  const news = all.filter((n) => {
    const k = n.link.replace(/[#?].*$/, "") + "|" + n.title.toLowerCase().slice(0, 60);
    if (seen.has(k) || LOW_YIELD.test(n.title)) return false;
    seen.add(k);
    return true;
  });
  return { news, errors };
}

/** Full text of an official release page (first ~2500 chars of readable text). */
export async function fetchArticleText(n: RawNews, feedUrl: string) {
  if (!isSameOfficialDomain(feedUrl, n.link)) return n.description;
  try {
    const html = await get(n.link, 10_000);
    const body = html.match(/<body[\s\S]*<\/body>/i)?.[0] ?? html;
    const text = stripHtml(body);
    // Start near the headline when we can find it, to skip site menus.
    const at = text.toLowerCase().indexOf(n.title.toLowerCase().slice(0, 40));
    return (at > 0 ? text.slice(at) : text).slice(0, 2500) || n.description;
  } catch {
    return n.description;
  }
}

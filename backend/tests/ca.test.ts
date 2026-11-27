import { describe, expect, it } from "vitest";
import { isSameOfficialDomain, parseRss, stripHtml } from "@/lib/caSources";
import { CaDraftOut, mocks } from "@/lib/ai/prompts";
import { caItemView } from "@/lib/caView";
import { langRule, pick } from "@/lib/lang";

const PIB = { name: "PIB", url: "https://www.pib.gov.in/RssMain.aspx?ModId=6&Lang=1&Regid=3", enabled: true };

describe("official-source guard", () => {
  it("accepts same domain and subdomains", () => {
    expect(isSameOfficialDomain(PIB.url, "https://pib.gov.in/PressReleasePage.aspx?PRID=1")).toBe(true);
    expect(isSameOfficialDomain(PIB.url, "https://www.pib.gov.in/x")).toBe(true);
  });
  it("rejects other sites and look-alikes", () => {
    expect(isSameOfficialDomain(PIB.url, "https://pib.gov.in.evil.com/x")).toBe(false);
    expect(isSameOfficialDomain(PIB.url, "https://example.com/pib.gov.in")).toBe(false);
    expect(isSameOfficialDomain(PIB.url, "javascript:alert(1)")).toBe(false);
  });
});

describe("rss parsing", () => {
  const xml = `<rss><channel>
    <item><title><![CDATA[Cabinet approves new scheme]]></title><link>https://pib.gov.in/PressReleasePage.aspx?PRID=10</link><pubDate>Fri, 27 Nov 2026 10:00:00 GMT</pubDate><description>&lt;p&gt;Details&amp;nbsp;here&lt;/p&gt;</description></item>
    <item><title>Fake</title><link>https://evil.com/x</link></item>
  </channel></rss>`;
  it("keeps only official links and decodes text", () => {
    const items = parseRss(xml, PIB);
    expect(items).toHaveLength(1);
    expect(items[0].title).toBe("Cabinet approves new scheme");
    expect(items[0].description).toBe("Details here");
    expect(items[0].pubDate?.toISOString()).toBe("2026-11-27T10:00:00.000Z");
  });
  it("strips scripts and tags", () => expect(stripHtml("<p>a<script>x()</script> <b>b</b></p>")).toBe("a b"));
});

describe("bilingual CA", () => {
  it("mock draft matches the schema", () => expect(CaDraftOut.safeParse(mocks.ca(["Some official news line here"])).success).toBe(true));
  it("picks the user's language with fallback", () => {
    expect(pick("en", "hi", "en")).toBe("en");
    expect(pick("en", "hi", undefined)).toBe("hi");
    expect(pick("hi-en", "hi", "en")).toBe("hi");
    expect(langRule("hi-en")).toBe("");
    expect(langRule("en")).toContain("English");
  });
  it("item view gives stable MCQ ids and English text", () => {
    const v = caItemView({ id: "ca_1", priority: "HIGH", headlineHinglish: "H", headlineEnglish: "E", staticGkNotes: [], sourceText: "", mcqs: [{ questionText: "Q?", options: ["a", "b", "c", "d"], correctIndex: 1, explanationHinglish: "hi", explanationEnglish: "en" }] }, "en");
    expect(v.headline).toBe("E");
    expect(v.mcqs[0]).toMatchObject({ id: "ca_1_0", explanation: "en" });
  });
});

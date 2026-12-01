export const PRODUCTION_ORIGIN = "https://zen-web-umber.vercel.app";
const EXTRA_ORIGINS = ["https://*.vercel.app", "https://zen-web-git-main-swayam-sources-projects.vercel.app", "https://zen.in", "https://zen-8bw.pages.dev"];
const DEV_ORIGIN = "http://localhost:5173";
export const SITE_ORIGINS: string[] = (process.env.ZEN_SITE_ORIGINS ?? process.env.BITCHORD_SITE_ORIGINS ?? [PRODUCTION_ORIGIN, ...EXTRA_ORIGINS, ...(process.env.BITCHORD_STORE_BUILD === "1" ? [] : [DEV_ORIGIN])].join(",")).split(",").map((o) => o.trim().replace(/\/+$/, "")).filter(Boolean);
export function matchPatternsFor(origins: string[]): string[] {
  return [...new Set(origins.map((o) => { const url = new URL(o); return `${url.protocol}//${url.hostname}/*`; }))];
}

/**
 * Checks a monthly report sent by the Toolkit app before it is stored. Pure functions with no Cloudflare APIs, so
 * they can be tested with plain Node (`npm test`).
 *
 * A report looks like this (see app/src/main/java/.../links/CommunityRecap.kt, which builds it):
 *
 *   {
 *     "v": 1,
 *     "month": "2026-11",
 *     "id": "0b7c6a1e-3c2d-4f5e-9a8b-7c6d5e4f3a2b",   // random, new every month
 *     "links": 41,
 *     "trackers": 118,
 *     "sites": { "amazon.ca": 12, "youtube.com": 9 },  // links per site
 *     "params": { "utm_source": 30, "si": 9 }          // trackers removed per name
 *   }
 *
 * Anything else (full links, paths, extra fields) is rejected rather than ignored, so a buggy or modified client
 * can't put more into the database than the app promises the user.
 */

export interface Report {
  month: string;
  id: string;
  links: number;
  trackers: number;
  sites: Record<string, number>;
  params: Record<string, number>;
}

export const LIMITS = {
  /** Most links one phone could plausibly clean in a month. */
  maxLinks: 50_000,
  maxSites: 300,
  maxParams: 300,
  maxNameLength: 80,
};

const MONTH = /^(\d{4})-(0[1-9]|1[0-2])$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
/** A site name as the app makes it: lower-case labels separated by dots, no scheme, path or port. */
const SITE = /^(?=.{3,80}$)[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+$/;
/** A tracker parameter name: letters, digits and a few symbols seen in real names (utm_source, __hssc, p[0]). */
const PARAM = /^[a-z0-9_.\-%\[\]]{1,80}$/;

/** The months a phone may report: this one and the two before (a phone may be offline for a while). */
export function allowedMonths(now: Date): string[] {
  const out: string[] = [];
  for (let back = 0; back < 3; back++) {
    const d = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - back, 1));
    out.push(`${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`);
  }
  return out;
}

const isCount = (n: unknown, max: number): n is number => Number.isInteger(n) && (n as number) >= 0 && (n as number) <= max;

/** Returns the report if it is valid, or a short error message. */
export function validateReport(body: unknown, now: Date): Report | string {
  if (typeof body !== "object" || body === null || Array.isArray(body)) return "not an object";
  const b = body as Record<string, unknown>;
  const allowed = new Set(["v", "month", "id", "links", "trackers", "sites", "params"]);
  for (const key of Object.keys(b)) if (!allowed.has(key)) return `unexpected field ${key}`;
  if (b.v !== 1) return "unsupported version";
  if (typeof b.month !== "string" || !MONTH.test(b.month)) return "bad month";
  if (!allowedMonths(now).includes(b.month)) return "month out of range";
  if (typeof b.id !== "string" || !UUID.test(b.id)) return "bad id";
  if (!isCount(b.links, LIMITS.maxLinks) || b.links === 0) return "bad links";
  if (!isCount(b.trackers, LIMITS.maxLinks * 20)) return "bad trackers";

  const sites = countMap(b.sites, SITE, LIMITS.maxSites, LIMITS.maxLinks);
  if (typeof sites === "string") return `sites: ${sites}`;
  const params = countMap(b.params, PARAM, LIMITS.maxParams, LIMITS.maxLinks * 20);
  if (typeof params === "string") return `params: ${params}`;
  if (Object.values(sites).reduce((a, n) => a + n, 0) > b.links) return "sites add up to more than links";
  if (Object.values(params).reduce((a, n) => a + n, 0) > b.trackers) return "params add up to more than trackers";

  return { month: b.month, id: b.id, links: b.links, trackers: b.trackers as number, sites, params };
}

function countMap(value: unknown, name: RegExp, maxEntries: number, maxCount: number): Record<string, number> | string {
  if (typeof value !== "object" || value === null || Array.isArray(value)) return "not an object";
  const entries = Object.entries(value as Record<string, unknown>);
  if (entries.length > maxEntries) return "too many entries";
  const out: Record<string, number> = {};
  for (const [k, n] of entries) {
    if (!name.test(k)) return `bad name ${k.slice(0, 40)}`;
    if (!isCount(n, maxCount) || n === 0) return `bad count for ${k.slice(0, 40)}`;
    out[k] = n;
  }
  return out;
}

/**
 * A recap period as asked in `?period=`: a year ("2026"), a quarter ("2026-Q4") or a month ("2026-11").
 * Returns the months it covers, or null if it isn't one of those forms.
 */
export function monthsOf(period: string): string[] | null {
  let m = /^(\d{4})$/.exec(period);
  if (m) return Array.from({ length: 12 }, (_, i) => `${m![1]}-${String(i + 1).padStart(2, "0")}`);
  m = /^(\d{4})-Q([1-4])$/.exec(period);
  if (m) {
    const first = (Number(m[2]) - 1) * 3 + 1;
    return [0, 1, 2].map((i) => `${m![1]}-${String(first + i).padStart(2, "0")}`);
  }
  m = MONTH.exec(period);
  return m ? [period] : null;
}

/** Links per report at every 5th percentile (0, 5, ..., 100), for "you clean more links than N% of people". */
export function percentiles(sortedLinks: number[]): number[] {
  if (sortedLinks.length === 0) return [];
  return Array.from({ length: 21 }, (_, i) => {
    const idx = Math.min(sortedLinks.length - 1, Math.round((i / 20) * (sortedLinks.length - 1)));
    return sortedLinks[idx];
  });
}

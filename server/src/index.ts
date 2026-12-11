/**
 * Toolkit community recap: a Cloudflare Worker with a D1 database.
 *
 *   POST /v1/reports            a phone's anonymous counts for one month (see validate.ts for the format)
 *   GET  /v1/recap?period=P     totals for a year "2026", quarter "2026-Q4" or month "2026-11"
 *   GET  /                      a one-line description
 *
 * Privacy rules this file enforces (the app's "Add your counts?" sheet promises them):
 * - Only counts per site and per tracker name are stored, never links. validate.ts rejects anything else.
 * - Reports carry a random id that changes every month, so months can't be joined up. IP addresses are not stored
 *   (Cloudflare sees them to deliver the request, like any website).
 * - A site or tracker name is published only when at least MIN_PEOPLE reports in the period mention it.
 */

import { monthsOf, percentiles, validateReport } from "./validate.ts";

export interface Env {
  DB: D1Database;
  MIN_PEOPLE: string;
}

const JSON_HEADERS = { "content-type": "application/json; charset=utf-8", "access-control-allow-origin": "*" };
const MAX_BODY_BYTES = 64 * 1024;
/** How long the public recap is cached at Cloudflare's edge, in seconds. */
const RECAP_CACHE_SECONDS = 3600;

const json = (data: unknown, status = 200, extra: Record<string, string> = {}) =>
  new Response(JSON.stringify(data), { status, headers: { ...JSON_HEADERS, ...extra } });

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(request.url);
    try {
      if (request.method === "POST" && url.pathname === "/v1/reports") return await postReport(request, env);
      if (request.method === "GET" && url.pathname === "/v1/recap") return await getRecap(request, url, env, ctx);
      if (request.method === "GET" && url.pathname === "/") {
        return new Response("Toolkit community recap. Source: https://github.com/stephenjoy98/toolkit/tree/main/server\n");
      }
      return json({ error: "not found" }, 404);
    } catch (e) {
      console.error(e);
      return json({ error: "server error" }, 500);
    }
  },
};

/** Stores (or replaces) one monthly report. Sending the same month and id again overwrites it. */
async function postReport(request: Request, env: Env): Promise<Response> {
  const text = await request.text();
  if (text.length > MAX_BODY_BYTES) return json({ error: "too large" }, 413);
  let body: unknown;
  try {
    body = JSON.parse(text);
  } catch {
    return json({ error: "not JSON" }, 400);
  }
  const report = validateReport(body, new Date());
  if (typeof report === "string") return json({ error: report }, 400);

  const { month, id } = report;
  const statements: D1PreparedStatement[] = [
    env.DB.prepare("DELETE FROM site_counts WHERE month = ? AND id = ?").bind(month, id),
    env.DB.prepare("DELETE FROM param_counts WHERE month = ? AND id = ?").bind(month, id),
    env.DB.prepare("INSERT OR REPLACE INTO reports (month, id, links, trackers, received) VALUES (?, ?, ?, ?, ?)")
      .bind(month, id, report.links, report.trackers, Math.floor(Date.now() / 1000)),
  ];
  for (const [site, links] of Object.entries(report.sites)) {
    statements.push(env.DB.prepare("INSERT INTO site_counts (month, id, site, links) VALUES (?, ?, ?, ?)").bind(month, id, site, links));
  }
  for (const [param, n] of Object.entries(report.params)) {
    statements.push(env.DB.prepare("INSERT INTO param_counts (month, id, param, n) VALUES (?, ?, ?, ?)").bind(month, id, param, n));
  }
  await env.DB.batch(statements); // one transaction
  return json({ ok: true });
}

/**
 * The public recap for a period. Response:
 *   { period, months, people, links, trackers,
 *     sites:  [{ name, links, people }],      // only names in >= MIN_PEOPLE reports, most links first, top 50
 *     params: [{ name, n, people }],          // same rule, top 100
 *     linksPercentiles: [p0, p5, ..., p100],  // links per monthly report
 *     minPeople }
 * "people" counts monthly reports: one phone reporting in three months of a quarter counts three times, because
 * reports can't be linked across months (on purpose).
 */
async function getRecap(request: Request, url: URL, env: Env, ctx: ExecutionContext): Promise<Response> {
  const period = url.searchParams.get("period") ?? "";
  const months = monthsOf(period);
  if (!months) return json({ error: "period must look like 2026, 2026-Q4 or 2026-11" }, 400);

  const cache = caches.default;
  const cacheKey = new Request(`${url.origin}/v1/recap?period=${encodeURIComponent(period)}`, request);
  const hit = await cache.match(cacheKey);
  if (hit) return hit;

  const minPeople = Math.max(1, Number(env.MIN_PEOPLE) || 20);
  const marks = months.map(() => "?").join(",");
  const [totals, sites, params, perReport] = await env.DB.batch([
    env.DB.prepare(`SELECT COUNT(*) AS people, COALESCE(SUM(links), 0) AS links, COALESCE(SUM(trackers), 0) AS trackers FROM reports WHERE month IN (${marks})`).bind(...months),
    env.DB.prepare(
      `SELECT site AS name, SUM(links) AS links, COUNT(*) AS people FROM site_counts WHERE month IN (${marks}) ` +
        `GROUP BY site HAVING COUNT(*) >= ? ORDER BY links DESC LIMIT 50`,
    ).bind(...months, minPeople),
    env.DB.prepare(
      `SELECT param AS name, SUM(n) AS n, COUNT(*) AS people FROM param_counts WHERE month IN (${marks}) ` +
        `GROUP BY param HAVING COUNT(*) >= ? ORDER BY n DESC LIMIT 100`,
    ).bind(...months, minPeople),
    env.DB.prepare(`SELECT links FROM reports WHERE month IN (${marks}) ORDER BY links`).bind(...months),
  ]);

  const t = (totals.results[0] ?? {}) as { people?: number; links?: number; trackers?: number };
  const body = {
    period,
    months,
    people: t.people ?? 0,
    links: t.links ?? 0,
    trackers: t.trackers ?? 0,
    sites: sites.results,
    params: params.results,
    linksPercentiles: percentiles((perReport.results as { links: number }[]).map((r) => r.links)),
    minPeople,
  };
  const response = json(body, 200, { "cache-control": `public, max-age=${RECAP_CACHE_SECONDS}` });
  ctx.waitUntil(cache.put(cacheKey, response.clone()));
  return response;
}

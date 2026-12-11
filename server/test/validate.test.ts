// Run with: npm test (Node 22+). Covers the checks that keep the database to what the app promises.
import { test } from "node:test";
import assert from "node:assert/strict";
import { allowedMonths, monthsOf, percentiles, validateReport } from "../src/validate.ts";

const now = new Date(Date.UTC(2026, 11, 11)); // 11 Dec 2026
const good = {
  v: 1,
  month: "2026-12",
  id: "0b7c6a1e-3c2d-4f5e-9a8b-7c6d5e4f3a2b",
  links: 41,
  trackers: 118,
  sites: { "amazon.ca": 12, "youtube.com": 9 },
  params: { utm_source: 30, si: 9 },
};

test("accepts a normal report", () => {
  const r = validateReport(good, now);
  assert.equal(typeof r, "object");
});

test("rejects full links and extra fields", () => {
  assert.match(validateReport({ ...good, sites: { "https://amazon.ca/dp/1": 1 } }, now) as string, /bad name/);
  assert.match(validateReport({ ...good, url: "x" }, now) as string, /unexpected field/);
  assert.match(validateReport({ ...good, sites: { "amazon.ca/dp": 1 } }, now) as string, /bad name/);
});

test("rejects months too old or in the future", () => {
  assert.deepEqual(allowedMonths(now), ["2026-12", "2026-11", "2026-10"]);
  assert.equal(validateReport({ ...good, month: "2026-09" }, now), "month out of range");
  assert.equal(validateReport({ ...good, month: "2027-01" }, now), "month out of range");
});

test("rejects counts that don't add up", () => {
  assert.equal(validateReport({ ...good, sites: { "amazon.ca": 50 } }, now), "sites add up to more than links");
  assert.match(validateReport({ ...good, links: -1 }, now) as string, /bad links/);
  assert.match(validateReport({ ...good, id: "1" }, now) as string, /bad id/);
});

test("periods", () => {
  assert.equal(monthsOf("2026")!.length, 12);
  assert.deepEqual(monthsOf("2026-Q4"), ["2026-10", "2026-11", "2026-12"]);
  assert.deepEqual(monthsOf("2026-11"), ["2026-11"]);
  assert.equal(monthsOf("2026-13"), null);
  assert.equal(monthsOf("x"), null);
});

test("percentiles", () => {
  const p = percentiles([1, 2, 3, 4, 5]);
  assert.equal(p.length, 21);
  assert.equal(p[0], 1);
  assert.equal(p[20], 5);
  assert.deepEqual(percentiles([]), []);
});

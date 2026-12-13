# Community recap server

A [Cloudflare Worker](https://developers.cloudflare.com/workers/) with a [D1](https://developers.cloudflare.com/d1/)
database. Toolkit phones that opted in send one report per month; anyone can read the totals. The free Workers
plan is enough.

| Request | What it does |
| --- | --- |
| `POST /v1/reports` | Stores one phone's counts for one month (format in [`src/validate.ts`](src/validate.ts)). Sending the same month and id again replaces the earlier copy. Only the current month and the two before are accepted. |
| `GET /v1/recap?period=2026-11` | Totals for a month, a quarter (`2026-Q4`) or a year (`2026`): people (reports), links, trackers, top 50 sites, top 100 trackers, link-count percentiles. Cached for an hour. |

Privacy rules are enforced here, not just promised in the app:

- Only counts per site and per tracker name are stored. Reports with anything else are rejected.
- The report id is random and new every month, so months can't be joined up. IP addresses aren't stored.
- A site or tracker shows up only when at least `MIN_PEOPLE` (20, in `wrangler.toml`) reports in the period
  include it.

## Set it up

You need a Cloudflare account and Node 20 or newer.

```sh
cd server
npm install
npx wrangler login                     # opens a browser to sign in to Cloudflare
npx wrangler d1 create toolkit-recap   # prints a database_id
# put that database_id into wrangler.toml
npm run db:init                        # creates the tables (schema.sql)
npm run deploy                         # prints the URL, e.g. https://toolkit-community-recap.<you>.workers.dev
```

The live server is https://toolkit-community-recap.stephenjoy98.workers.dev (deployed 2026-12-13, set in
`gradle.properties`). Redeploying with `npm run deploy` keeps the database; run `npm run db:init` again only after
adding tables (schema.sql uses `IF NOT EXISTS`).

Then give the app that URL. Either set `communityUrl=https://…` in the root `gradle.properties`, or add a
repository variable `COMMUNITY_URL` (GitHub › Settings › Secrets and variables › Actions › Variables), which CI
passes to the build. With no URL the app hides the community recap.

## Develop

```sh
npm run db:init:local   # local database for wrangler dev
npm run dev             # http://localhost:8787
npm run check           # type check
npm test                # unit tests for validate.ts (plain Node, no Cloudflare)
```

Try it by hand:

```sh
curl -X POST localhost:8787/v1/reports -H 'content-type: application/json' \
  -d '{"v":1,"month":"2026-12","id":"0b7c6a1e-3c2d-4f5e-9a8b-7c6d5e4f3a2b","links":3,"trackers":5,"sites":{"amazon.ca":2,"youtube.com":1},"params":{"utm_source":3,"si":2}}'
curl 'localhost:8787/v1/recap?period=2026-12'
```

## Changing the format

The app and the server must agree. If you add a field, bump `v` in the report, accept both versions here for a
while (old app versions keep sending `v: 1`), and update `CommunityRecap.kt` in the app and the "Add your counts?"
sheet's description, which tells people exactly what is sent.

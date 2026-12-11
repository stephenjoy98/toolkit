-- Toolkit community recap database (Cloudflare D1, SQLite). Run once: npm run db:init
-- Every row belongs to one monthly report: (month, id), where id is a random number the phone makes up for that
-- month only. Nothing identifies a person or a phone; reports from different months can't be linked.

CREATE TABLE IF NOT EXISTS reports (
  month    TEXT    NOT NULL,          -- "2026-11"
  id       TEXT    NOT NULL,          -- random UUID, new every month
  links    INTEGER NOT NULL,          -- links cleaned that month
  trackers INTEGER NOT NULL,          -- trackers removed that month
  received INTEGER NOT NULL,          -- unix seconds, for clean-up of junk
  PRIMARY KEY (month, id)
);

CREATE TABLE IF NOT EXISTS site_counts (
  month TEXT    NOT NULL,
  id    TEXT    NOT NULL,
  site  TEXT    NOT NULL,             -- "amazon.ca" (never a full link)
  links INTEGER NOT NULL,
  PRIMARY KEY (month, id, site)
);

CREATE TABLE IF NOT EXISTS param_counts (
  month TEXT    NOT NULL,
  id    TEXT    NOT NULL,
  param TEXT    NOT NULL,             -- tracker name, e.g. "utm_source"
  n     INTEGER NOT NULL,
  PRIMARY KEY (month, id, param)
);

CREATE INDEX IF NOT EXISTS site_counts_month ON site_counts (month, site);
CREATE INDEX IF NOT EXISTS param_counts_month ON param_counts (month, param);

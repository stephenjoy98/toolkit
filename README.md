# Toolkit

An Android toolbox by [@stephenjoy98](https://github.com/stephenjoy98): small, private tools in one Material 3 app.
Tools arrive one at a time, each finished before the next. The first is the **link cleaner**. Measuring, unit
conversion, light and signal, time tools and the phone's sensors come next.

No account, no ads, no analytics. Toolkit has the internet permission only to update the tracker rules, check
GitHub for app updates and list my other apps.

## Link cleaner

Links you copy often carry trackers: `utm_source`, `fbclid`, `gclid`, YouTube's `si`, Instagram's `igsh`, Amazon's
`ref_` and `tag`, and many more. Toolkit removes them, so what you paste is clean.

- **Clean as you copy**: turn on Toolkit in *Settings › Accessibility*. When you copy, Toolkit spots it (a tap on
  "Copy", a "Copied" pop-up, the clipboard preview), cleans the link and puts it back on the clipboard. Android
  10 and later only let the app with focus read the clipboard, so the service adds a 1-pixel invisible window that
  takes focus for a few milliseconds: no screen switch, nothing in Recents, you stay in your app. The accessibility
  service reads no screen content.
- **Other ways**: a Quick Settings tile, **Clean link** in the menu when you select text, **Clean link** in the
  Share menu, and cleaning the clipboard when you open Toolkit.
- **Rules**: the [ClearURLs](https://github.com/ClearURLs/Rules) list (about 200 sites plus global rules),
  bundled and refreshed weekly on Wi-Fi, plus Toolkit's own list of ad, email and analytics trackers ClearURLs
  doesn't know (`nbt`, `wm_source`, `campaign_id`…). Also unwraps redirect links (Google, Facebook, …) and can expand short
  links (bit.ly and others; off by default because it contacts the shortener).
- **Remove every parameter** (off by default): like linkcleaner.app, removes everything after the `?` except what
  a page needs (YouTube `v=` and `t=`, search `q=`, product `variant=`, dates, meeting passwords…), so trackers no
  list knows yet go too. If a site breaks, keep its parameters with one tap from the result.
- **Change links** (off by default): FxBluesky, FxTwitter, short `youtu.be` links, Shorts as normal videos,
  YouTube Music to YouTube, readable letters (`%C3%A9` → `é`), your own Amazon tracking ID.
- **Your own rules**: extra parameters to remove and sites to leave alone.
- **History**: everything, the last 50 or 100 links, the past week, 14, 30 or 90 days, or nothing.
- **Your recap**: by week, month, quarter or year: links per day, top sites, top trackers compared with the period
  before, and the kinds of trackers (campaign tags, share IDs, ad click IDs, affiliate tags, email tracking,
  analytics, other). Counts are kept even when links aren't.
- **Community recap** (opt-in, off until you say yes): see what everyone using Toolkit cleans. Once a month the app sends that month's counts (links per site, trackers removed
  per name, totals) with a random ID made for that month. Never links, never anything about you. Sites and
  trackers appear only once 20 or more people's reports include them. The server is in [`server/`](server).

## Everything else

- Home screen with every tool in a grid or a list, grouped by kind or A to Z, with search.
- Light, dark or system theme; colours from your wallpaper (Android 12+); Material expressive.
- Vibration: a different buzz for each kind of action (tap, choose, switch on or off, link copied, nothing to
  clean, clear history), from app-common's haptics engine; Settings → Look and feel → Vibration turns it off.
- Updates from GitHub releases (stable, stable features only, or beta), and a list of my other apps on the About
  page.
- **Settings**: one short page of sections, each with a page of its own, in the same order in all my apps: Look and feel,
  Link cleaner, Updates, About.
- **Dock**: a floating dock at the bottom, the same in all my apps: Tools · Settings.
- **Winter**: from December to February snow falls over the pages and settles on the cards (Settings → Look and
  feel → Winter turns it off or on).

## Install

Download `toolkit-X.Y.Z.apk` from [Releases](https://github.com/stephenjoy98/toolkit/releases). Android 8.0 or
later.

## Build

JDK 17 and the Android SDK (platform 36). Clone with `git clone --recurse-submodules` (the shared
[app-common](https://github.com/stephenjoy98/app-common) library is a submodule; or run `git submodule update --init`),
then `./gradlew assembleDebug testDebugUnitTest`. To turn on the community
recap in your build, deploy the server ([server/README.md](server/README.md)) and set `communityUrl` in
`gradle.properties` (or `-PcommunityUrl=…`).

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the code fits together and
[CONTRIBUTING.md](CONTRIBUTING.md) for how to change it.

## Licence

GPL-3.0-or-later. The bundled ClearURLs rules are LGPL-3.0. See [NOTICE](NOTICE) and
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

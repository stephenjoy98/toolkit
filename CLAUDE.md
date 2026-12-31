# CLAUDE.md — Toolkit

Working notes for Claude. Read this first; it keeps decisions from earlier sessions so work can continue after the
conversation is compacted. README.md describes features for users, docs/ARCHITECTURE.md the code, CHANGELOG.md
every release.

## The project

**Toolkit**: an Android toolbox app. The user (2026-12-10) picked these tools: Measure, Convert & calculate,
Light & signal, Time, and tools built on every sensor on the phone, plus a **link cleaner** like linkcleaner.app.
**One feature at a time, polished before the next** (user's rule). Done: Link cleaner (0.1.0), Video splitter (0.10.0), Music widget (1.1.0), Widgets tile + Step counter (1.3.0), Picture picker for other apps (1.6.0). Waiting: Speedometer (mockups A–E sent 2026-12-26, no pick yet). Next: whichever the
user picks; the approved early mockups (scratchpad, may be gone) showed home, all sensors, barometer, level, unit
converter, stopwatch.

- Owner **@stephenjoy98** (GitHub), Canada. Licence **GPL-3.0-or-later**; bundled ClearURLs rules are LGPL-3.0.
- Repo **`stephenjoy98/toolkit`**, `main` is the default branch (user, 2026-12-12: work goes on `main`). If a session is assigned another work branch,
  branch from `main` and open a draft PR into `main`. Commit trailers from the session's system reminder; no model
  names in commits or code.
- Package `io.github.stephenjoy98.toolkit`, single `app` module. Toolchain copied from Mycopi: Kotlin 2.2.21,
  AGP 8.13.0, Gradle 8.14.3, compileSdk 36, targetSdk 35, minSdk 26, Compose BOM 2025.09.01, WorkManager 2.10.3.
  No Play services, no Firebase.
- **Same rules as heat-map and Mycopi** (read their CLAUDE.md's style, About page, theme and apps-list sections):
  mockup first for any UI change (Pillow, before/after, SendUserFile, wait for approval); before/after pictures
  in `docs/screenshots/<x.y.z>/`; SemVer; beta/stable CI; wide dialogs; Material icons, no emoji (JoyPixels 🇨🇦
  on About is the exception); neutral dark default theme; Theme / Colours from wallpaper / Material expressive;
  standard About page (description, What it does + See all, links, credits, apps list, privacy line, MadeWith).
- Code is open source: the user asked (2026-12-10) for **proper comments and documentation** (now a rule for every app, see "Docs in every app") so the next developer
  can change it easily. Keep KDoc on classes, explain Android quirks, update docs/ARCHITECTURE.md.
- Home (user's request 2026-12-10): grid or list switch at the top, tools **A to Z** when listed together or
  within groups (`Collator`), "Group by kind" option. Mockup 7 (home) was sent; implemented as drawn.

## Docs in every app (user's rule, 2026-12-12)

Every app built for the user is open source and ships these docs from its first release (Toolkit 0.1.0 is the
model; copy its files and adapt them). Keep them true with every release, alongside CHANGELOG and `FEATURES`.
- **Code comments**: KDoc on every public class and function; say *why*, and explain Android quirks where they
  bite (e.g. why a step waits for window focus). A new developer should be able to change a feature from the
  comments and docs alone.
- **README.md** (for users): what the app does, feature by feature; privacy (what leaves the phone and when);
  install (release APK name, minimum Android); build (`./gradlew assembleDebug testDebugUnitTest`, any Gradle
  properties); links to the docs below; licence.
- **docs/ARCHITECTURE.md** (for developers): package layout tree, how pages/navigation work and how to add one,
  how to add a feature/tool (every file to touch, incl. FEATURES, CHANGELOG, README, smoke test), each subsystem's
  flow in order, storage (databases, prefs files), background jobs, tests and checks.
- **CONTRIBUTING.md**: house rules (design/mockup first, Material 3 + Material icons, wide dialogs, privacy by
  default, SemVer + CHANGELOG entry, comments), the checks to run before a PR, and the GPL contribution line.
- **NOTICE** (copyright + licence, bundled third-party data) and **THIRD_PARTY_NOTICES.md** (table: component,
  licence, use; test-only and server-only dependencies listed separately).
- **CLAUDE.md**: working notes for the next session (rules, toolchain, keystore SHA-1, architecture, open items).
- Any **server or extra component** gets its own README: endpoints, privacy rules it enforces, step-by-step
  setup/deploy, local development and test commands, and how to change its format safely.

## Shared code: app-common (user's request, 2026-12-13)

- **https://github.com/stephenjoy98/app-common** (public) holds everything the apps share, so one change reaches every
  app: `AppTheme` (neutral schemes, Colours from wallpaper, Material expressive, `LocalExpressive`, `spatialSpring`),
  Gmail-style settings tiles (`SettingsGroup(title) { tile(highlight) { SettingRow(..., new = true) } }`, `TiledCard` +
  `TileGap()`, `NewBadge`), About parts (`AboutCard`, `LinkRow`, `FeaturesCard`, `FeatureRow`, `CreditsCard`, `MadeWith`,
  `ClaudeMark`, `GITHUB_USER`), the apps list (`AppsSection`, `AppCatalog`, `CatalogInstallReceiver` + its manifest
  entries), `SwipeSnackbarHost`, the JoyPixels flag and **every `ic_*` icon** (Material **Round**: filled, rounded
  corners; new ones with app-common's `tools/make_icons.py`; Compose `Icons.Rounded` / `Icons.AutoMirrored.Rounded`).
- It is the `app-common/` git submodule, built from source as Gradle module `:common` (settings.gradle.kts), with
  `android.nonTransitiveRClass=false` so app code keeps writing `R.drawable.ic_*`. CI checks it out with
  `submodules: recursive`; Dependabot (`gitsubmodule`) opens a PR when it moves. Clone with `--recurse-submodules` or
  run `git submodule update --init`.
- **Haptics** (user, 2026-12-15: "different type of actions must have different haptic feel"): app-common's engine,
  `tapped { }` / `tapped(Haptic.X) { }` / `switched { }` on every control, `Haptics.play(Haptic.X)` for outcomes
  (CONFIRM copied/updated, REJECT nothing to clean/failed/cleared, WARNING before a destructive question, DONE);
  never wrap `SettingRow`/About parts (they buzz already).
- **Newer shared rules (2026-12-28, details in app-common's CLAUDE.md and docs/)**: every text box is app-common's
  `AppTextField` and every search bar its `SearchField`, never a bare `OutlinedTextField` (Toolkit since 1.3.4); haptics
  follow app-common's [docs/HAPTICS.md](app-common/docs/HAPTICS.md) (read it before adding a control: `slid`/`rememberNotches`
  for drags, `GRAB`/`DROP`, rising CONFIRM/DONE); click handlers are lambdas (`tapped { save() }`, never `::save`); a
  release's notes go in app-common's `UpdateNotes` box (Toolkit since 1.4.0; `notesText` is gone). `MaterialIcon`,
  `TipIconButton`, `WideAlertDialog` and `EmptyState` come from app-common's `ui/Basics.kt` since 1.4.1, and
  `BackButton`, `PageScaffold` and `SectionHeader` since 1.4.2 (import `io.github.stephenjoy98.common.ui.<name>`);
  Toolkit's `ui/Common.kt` is gone.
- Shared things live **in app-common**, never as a copy in this app. Keep its API stable (new parameters get defaults). The
  app keeps only its own bits: a thin `ui/Theme.kt` that feeds its prefs to `AppTheme`, its About text, `FEATURES` and
  `LIBRARIES`. Rules still apply: settings rows are tiles (outer corners 24 dp expressive / 16 dp, inner 4 dp, 2 dp gaps), a
  new feature's tile is highlighted with a NEW badge until people have tried it, theme buttons Light · Dark · System. A
  `SettingRow` that opens a question that can't be undone takes `feel = Haptic.WARNING` (app-common docs/HAPTICS.md), not a
  second buzz in its `onClick`.

## One leader for shared work (owner, 2026-12-29; app-common docs/ROLLOUT.md)

The chat named "app-common" is the **leader**: it looks after the app-common repo, every app's version, and all messages
between chats. This chat looks after Toolkit only.
- Message only the leader (send_message to its session); never the other apps' chats. If another chat messages here, tell
  the leader.
- Never push to app-common or open or merge pull requests there. If Toolkit needs something shared added, changed or fixed,
  send the leader what and why, the file, and the code if tried here; don't build a copy in Toolkit meanwhile. Unfinished
  app-common work gets handed over (branch, PR number, what's done, what's left).
- When the leader says a shared change is ready, that counts as the owner's request to update Toolkit: without asking, move
  the submodule to the commit it names, make the listed changes, raise the version, update CHANGELOG, README, About and
  CLAUDE.md, run every test, open a PR, and once all checks pass and the test pictures look right, merge it and release a beta.
- Still ask the owner first for: a stable release, a new design (mockup), anything that deletes data or changes who can see
  it, and anything the leader asks beyond the item above.
- After each release, and when starting or finishing something big, send the leader: app, version, beta tag, app-common
  commit, what changed, what was left out and why, and any problem in shared code.
- `python3 -I app-common/tools/app_versions.py` shows every app's version and how far behind app-common it is.

## How to work here

- Android SDK at `/opt/android-sdk` (reinstall in a new container: cmdline-tools + `sdkmanager "platform-tools"
  "platforms;android-36" "build-tools;36.0.0"`; `local.properties` has `sdk.dir`). `./gradlew --no-daemon -q
  assembleDebug testDebugUnitTest` (~3 min cold).
- CI runs in parallel (2026-12-24, user: "break down tests into smaller chunks and run in parallel"): `build` (APKs) ‖
  `unit-tests` ‖ then `emulator` as a matrix of suites `links` / `app` / `video` / `music` / `steps` (one emulator each, `emulator-smoke.sh
  <apk> <version> <out> <suite>`) → `screenshots` merges them onto ci-screenshots (steps.txt has a section per suite;
  logcat-<suite>.txt, run-<suite>.mp4); `publish` (main only) needs build + unit-tests. A new screen's taps go in the
  suite it belongs to, or a new suite (add it to the matrix).
  One job named `emulator` (`emulator-passed`, since PR #22, app-common docs/CI.md) passes only when every suite did, because
  main's protection rule asks for checks named exactly `build` and `emulator`.
  Also (user: "Try all six"): emulator snapshot cached (`actions/cache` key `avd-34-…-v1`, made once, then
  `-no-snapshot-save`); Gradle build + configuration cache + parallel in gradle.properties (clean rebuild 54 s → 8 s
  locally); branches build only `assembleDebug`, main adds `assembleRelease`; pushes touching only *.md / docs/ /
  server/ (not CHANGELOG.md) skip the emulator (`build` output `app_changed`); `concurrency` cancels older runs on
  work branches, never on main; the smoke test does one UI dump per tap look, `shot` waits 2 s, `back` 1 s.
- No emulator locally. CI's `emulator` jobs run `tools/emulator-smoke.sh` (shares 5 tracked links to CleanActivity,
  taps through home grid/list, Link cleaner, recap, kind page, settings, About; Community recap and the opt-in sheet (declined)) and pushes results to
  the **`ci-screenshots`** branch: look at them before saying a change works. Keep tap labels in sync.
- Server: `cd server && npm run check && npm test`.
- Progress in chat (user, 2026-12-24, "Show me the progress bar on every update and how long it will take"; 20 blocks on a
  background and the owner's own time zone since 2026-12-28, app-common CLAUDE.md and ~/.claude/CLAUDE.md): every update in
  chat starts with a bar of 20 blocks (5% each) in backticks, the percentage, the time left and the finish time in
  America/Vancouver, never UTC, e.g. `▰▰▰▰▰▰▰▰▰▰▰▱▱▱▱▱▱▱▱▱` 57% · about 4 min left (done ~8:31 AM), then a line per job
  (✓ done, … running, ✗ failed): `TZ=America/Vancouver python3 -I app-common/tools/ci_progress.py stephenjoy98/toolkit
  <commit or branch>`. For local work, estimate the share yourself and still show the bar.
- Icons live in app-common (`tools/make_icons.py` there). Launcher icon = Material filled "handyman" in
  `ic_launcher_foreground/monochrome.xml` (stays in the app).

## Versioning

`gradle.properties` → `appVersion` (currently **1.7.0**). versionCode = MAJOR*10000 + MINOR*100 + PATCH. Build
fails without a `## [x.y.z]` CHANGELOG entry. Since 1.0.0 (stable, 2026-12-26: Link cleaner + Video splitter) the update channel defaults to STABLE (BETA before; an explicit choice is kept). Keep README,
THIRD_PARTY_NOTICES and About `FEATURES` in sync. Signing: `app/signing/dev.keystore` (pkcs12, alias dev, password
toolkitdev), SHA-1 9C:3F:EA:3B:2C:E8:7C:9E:69:8A:F0:D3:3A:1E:CA:0E:4C:2F:57:BE.

## Link cleaner (0.1.0, mockups 3–6 approved 2026-12-10)

- Engine (`links/`): `UrlParts` (non-decoding), `ClearUrlsRules` (assets/links/clearurls.json from ClearURLs
  data.min.json; rules `^(?:p)$` ignore case), `LinkCleaner` + `CleanOptions` (toggles from linkcleaner.app:
  FxBluesky, FxTwitter, short YouTube, Shorts → video, Music → YouTube, Amazon tag, decode), `TrackerKinds`
  (CAMPAIGN/SHARE/ADS/AFFILIATE/EMAIL/ANALYTICS/OTHER by name pattern; `Sites.siteOf` ≈ eTLD+1), `RulesStore` +
  weekly `RulesUpdateWorker`, `ShortLinks`, `ToolkitRules` (0.1.2: Toolkit's own global tracker names on top of
  ClearURLs, after the user's Instagram ad link kept nbt/nb_*/wm_*/campaign_id/ad_id; linkcleaner.app removed them).
  0.2.0 "Remove every parameter" (mockup 8 approved 2026-12-13 with the user's change: **off by default, highlighted**
  card + NEW badge, `RemoveAllRow`): `CleanOptions.removeAll` drops every query param except `KeepParams` (EVERYWHERE
  + per-site `SITES`), skips `keepParamsSites` (result card "Link broken? Keep parameters on …", Own rules list).
  Tests: `LinkCleanerTest` (22).
- linkcleaner.app (reachable since the user widened network access, 2026-12-13) is a front end for the npm package
  **link-cleaner-js** (MIT, Corbin Davenport): it strips every query param except `q` plus a few per-site keeps and
  trims Amazon/Best Buy/Walmart paths. 0.2.1 adopted its site keeps into `KeepParams` and its path trimming as
  `ProductPaths` (strict mode only), credited in THIRD_PARTY_NOTICES and About. Compare by running
  `npm pack link-cleaner-js` + node `require('dist/linkcleaner.cjs').clean(url).href` against Toolkit's engine on the
  same links (17-link comparison 2026-12-13: same on 12, Toolkit better on 4 (Zoom pwd, Sheets gid, Booking dates,
  Shopify variant), LinkedIn currentJobId kept by Toolkit).
- Auto clean: Android 10+ lets only the focused app read the clipboard, so `CopyWatcherService` (accessibility,
  no window content) spots copies → since 0.1.1 (user: the activity popping in and out "looks like a glitch")
  `cleanClipboardNow` adds a 1×1 transparent focusable `TYPE_ACCESSIBILITY_OVERLAY` (NOT_TOUCHABLE,
  ALT_FOCUSABLE_IM), reads/cleans/writes in the view's onWindowFocusChanged, removes it; no focus in 600 ms →
  falls back to invisible `CleanActivity`. Debug-only `src/debug` `DebugCopyReceiver` lets the smoke test act out
  a copy (`am broadcast … --es text`); steps.txt says which path ran. Also QS
  tile, PROCESS_TEXT, SEND, clean on open. `ClipboardCleaner.lastWritten` stops loops.
- `LinkStore` (links.db): history (`KeepLinks`: all, 50, 100, week, 14/30/90 days, none) and `counts(day, site,
  param, kind, n)` (param '' = links); update-then-insert (no UPSERT before Android 11).
- Recap UI `ui/links/`: RecapScreen (week/month/quarter/year), RecapKindScreen, CommunityScreen +
  CommunityOptInSheet (shows the real report JSON).
- Community recap (user chose **Cloudflare**): `server/` Worker + D1, monthly reports with a random per-month id,
  sites + tracker names + counts only, published at ≥ `MIN_PEOPLE` 20 reports. App side `CommunityRecap.kt`,
  `CommunityUploadWorker`. URL from Gradle `communityUrl` / CI repo variable `COMMUNITY_URL`; empty hides it.
  **Deployed 2026-12-13 (0.3.0)** on the user's Cloudflare account (id 93daf99eb041c945204a04e6fd4a5663, not secret):
  Worker `toolkit-community-recap` at https://toolkit-community-recap.stephenjoy98.workers.dev, D1 `toolkit-recap`
  (id in wrangler.toml). `communityUrl` is set in gradle.properties (the proxy refuses repo-variable writes; a
  `COMMUNITY_URL` repo variable would override it). Redeploy from `server/`: the user's API token is a network secret
  for api.cloudflare.com in the "Main" environment, injected by the proxy, so run wrangler with
  `CLOUDFLARE_API_TOKEN=proxy-injected CLOUDFLARE_ACCOUNT_ID=<id> npm run deploy` (curl needs a placeholder
  `Authorization: Bearer proxy-injected` header). Never let the smoke test opt in: it declines the sheet ("No thanks")
  so the emulator never sends a report to the live server. Delete any test rows you POST (reports, site_counts,
  param_counts by id).
- Settings tiles (0.4.0, mockup approved 2026-12-13, shared with Mycopi and heat-map): `ui/SettingsGroup.kt`
  (`SettingsGroup(title) { tile(highlight) { SettingRow(..., new = true) } }`, Gmail-style: own tile per row, 2 dp gaps,
  outer corners 24 dp expressive / 16 dp, inner 4 dp, `surfaceContainer`; highlight = `primaryContainer` + `NewBadge`
  in `primary`), now in app-common. Theme order Light · Dark · System
  (`ThemeChoice`). "Remove every parameter" is highlighted until first turned on (`LinkSettings.removeAllTried`).
  Icons: Material **Round** (filled, rounded corners) everywhere since 0.4.0, the user's pick from 6 styles (2026-12-13).
- Listed in app-common's apps list (`common/src/main/assets/apps/apps.json` id `toolkit`, `icons/toolkit.png` from the launcher
  icon's safe zone, 2026-12-13). First stable release: v0.4.0 (2026-12-13).

## M3 Expressive (user, 2026-12-15: "All UI, UX and animations follow M3 Expressive", in every app)

- Motion: app-common's `spatialSpring()` (moves, sizes), `fastSpatialSpring()` (small parts, corners) and
  `effectsSpring()` (colour, fades); no `tween`. Single choices: app-common's `ConnectedButtonGroup`, never
  segmented buttons. material3 1.4.0 has no public expressive components, so build missing ones in app-common on the
  M3 Expressive specs. Waypoint did it first (1.11.0); haptic strengths were raised a step in app-common the same day.
- Predictive back: app-common's `PredictiveBackPages` (seekable: previous page behind, top page shrinks, rounds and
  leans with the gesture) holds the page stack in `MainActivity`; Location Ticker's `PageHost` does the same its own way.
- **0.7.0 (owner, 2026-12-22, mockup approved in Waypoint `docs/design/dock-everywhere-mockup.png`)**: app-common's
  `AppDock` (Tools · Settings; home always left, Settings always right, the rest is this app's), shown on the first page and
  on Settings; the top bar's gear is gone. What's new is app-common's short `WhatsNewSheet` (`changelog/`, this app's
  own `data/Changelog.kt` removed). Winter theme: `ProvideSnow` in the theme, `Snowfall()` over the app,
  `winterTile()` in Settings → Appearance.
- **0.8.0, the settings tree (user, 2026-12-23: "Build the settings tree as you suggested, have the same sequence, settings
  names and icons")**: app-common's `SettingsTree`, mockups there in `docs/design/settings-tree-1.png` and `-2.png`. New
  settings go inside a section's page, never on the first one.
- **0.9.0 (user, 2026-12-23)**: no Vibration switch in Look and feel any more ("Remove the vibration buttons"); the buzzing stays and
  follows the phone's touch feedback.

## Video splitter (0.10.0, mockups approved 2026-12-24, scratchpad `vc/mock_vc.py`, may be gone)

- User's asks: markers on the timeline + Split; equal parts by seconds/minutes; named **Video splitter**; parts to
  **Movies › VideoSplits** by default, folder choice (Movies, any folder via SAF), optional folder per video; names
  `VideoName-1` / `-01` (default) / `-001` (that order) with dash/underscore/space, no "start counting at"; progress to
  2 decimals with a 1% tick (`ProgressHaptics(steps = 100)`) + CONFIRM per part; selected marker gets −/+ 1 s
  (hold repeats) and a typed time box (m:ss, h:mm:ss, seconds); quick picks 10 s · 15 s · 30 s · 1 min · 2 min · 5 min ·
  10 min; M3 Expressive (floating toolbar, connected buttons, grouped 24/4 dp lists, app-common `WavyCircularProgress`).
- Code: `video/` (`SplitPlan` pure + `SplitPlanTest`, `PartNames`, `VideoSettings` prefs "video", `VideoInfo`,
  `Cutter` exact = Media3 Transformer trim optimisation on a HandlerThread / fast = MediaExtractor→MediaMuxer from the
  previous keyframe, `Output` MediaStore/Files/SAF, `SplitWorker` foreground dataSync + `SplitJob` JSON in filesDir +
  `SplitState`, `VideoActions`, `VideoInbox` for "Split video" shares) and `ui/video/` (`VideoSplitterScreen`,
  `VideoTimeline`, `SplitProgressScreen`, `VideoSettingsScreen`). Media3 1.11.2 (needs compileSdk 36). Home tile NEW
  until the first split (`VideoSettings.tried`, `Tool.isNew`).
- Smoke test: `tools/smoke-video.mp4` (20 s, keyframes every 2 s, made with ffmpeg testsrc2) is copied into the app's
  files and shared as a file:// URI (the shell can't grant content URIs); split exact at a marker, then fast into 10 s
  parts; steps.txt lists /sdcard/Movies/VideoSplits after each.

## Share all and delete (0.11.0, mockup approved 2026-12-24 with the user's change: shortest wait 5 min)

- `video/ShareCleanup.kt`: Done screen's "Share all and delete" opens the share sheet with an IntentSender to
  `ChosenReceiver` (called only when an app is picked), then `DeleteSharedWorker` deletes the parts after
  `VideoSettings.deleteAfter` (5 min · 1 hour · 1 day (default) · 1 week; Settings › Video splitter › After sharing,
  NEW until first used). Pending shares in prefs "video" `pending_deletes`; Keep them / snackbar Keep cancel.
  Can't know whether the other app finished uploading: that's why there's a wait at all.
- Smoke test (video suite) acts out picking an app with `adb root` + `am broadcast -n …/.video.ChosenReceiver`
  (not exported); debug builds take `--el delay_ms 20000` so a real delete shows in steps.txt.
- Sending a video to Toolkit: SEND, SEND_MULTIPLE (first video) and VIEW ("Open with") → `MainActivity.takeSharedVideo`.

## Split by size (0.11.0, mockup approved 2026-12-24)

- `video/SizePlan.kt` (+ `SizePlanTest`): `read` sums MediaExtractor sample sizes (all tracks) per 100 ms, scaled to the
  file size, with the video's keyframes (API 28+; 26–27 spread evenly, said under the timeline); `cuts` keeps parts
  under limit × 0.97 (fast, snapped to keyframes) or × 0.92 (exact). UI: `Mode.SIZE` "By size", `SizeControls` (MB/GB,
  quick picks 10 16 25 50 100 500 MB). Decimal MB like `VideoInfo.sizeLabel`. Smoke test: 0.15 MB parts of the test
  video, sizes checked in steps.txt.

## Music widget (1.1.0, mockups approved 2026-12-26: `sp/music_widget_mock.png` + `music_widget_sizes.png`, scratchpad)

- Owner's ask: "a music player widget like YouTube Music's, M3 Expressive, 4×1 and 4×2", then "a music player widget that
  links to YouTube Music" (not a Toolkit-tools widget; a first mockup of that was rejected), resizable (5×1 etc.), and
  "follow default app theme when nothing is playing". Layout idea only: no YouTube Music logo, icons or colours.
- Code: `music/` (`MusicListener` notification listener = key to `getActiveSessions`, `MusicSession`, `MusicWidget` +
  `WidgetSize`, `WidgetColours`, `MusicSettings` prefs "music") and `ui/music/MusicWidgetScreen` (Page `MusicWidget`,
  `OPEN_MUSIC`). Layouts `widget_music_row/tall.xml` (generated once by a script; edit by hand now), shapes
  `widget_shape_*`, `xml/widget_music_info.xml`. Likes = player custom actions matched by name (unverified for YouTube
  Music: the owner tests on the phone; they show there). 1.1.1: no likes on one row (owner: at 5×1 keep the timeline
  with times instead). 1.1.2 (owner: "timer updates every 5-ish seconds"): `m_pos` is a Chronometer (the launcher
  counts it; format 00:05, so `clock()` writes 02:34), TICK_MS 1 s only while a widget is placed, art + colours cached
  (`artCache`), wave phase steps 10 px a second. Partial updates can't be used: merging into a size-map RemoteViews
  adds actions to the parent, which is never applied. Buttons: `widget_ripple_circle/pill` foregrounds (launcher ripple)
  and app-common haptics in `onReceive` (play ON / pause OFF, skips SELECT, like CONFIRM, dislike OFF). The Music widget
  page's preview redraws every 5 s with `reapply` (every second kept the page from going idle). Smoke suite `music` (debug `DebugMediaReceiver`, `cmd notification allow_listener`).

## Permissions page (1.2.0, owner 2026-12-27: "a permissions category under toolkit settings … granted, pending and revoked")

- Layout drawn like Location Ticker's Settings › Permissions and data, then moved to app-common at the owner's request
  ("Add that layout in app-commons"): `settings/Permissions.kt` there (`PermissionsGroup`, `PermissionItem`,
  `PermissionState` Allowed / Not allowed yet / Turned off / Not on this phone, `PermissionMemory` = prefs
  "app_common_permissions" of keys ever seen allowed, `permissionSummary`, `rememberResumeTick`, `openSettingsScreen`),
  mockup app-common `docs/design/permissions.png`. Toolkit's list: `ui/PermissionsScreen.kt` (`ToolkitPermissions`:
  notifications (asks with POST_NOTIFICATIONS on 13+), accessibility, notification access, install apps, storage on
  8–9 only; at install: internet, vibration). Settings tree row "Permissions" (ic_lock) with the summary. Location
  Ticker still has its own page; moving it onto the shared one is offered, not done.

## Widgets and the step counter (1.3.0, owner 2026-12-27: "Build both, call the tile Widgets")

- Home tile **Widgets** (`ToolGroup.WIDGETS`, `Page.Widgets`, `ui/widgets/WidgetsScreen.kt`) replaced "Music widget":
  cards with live previews for the YouTube Music widget (`Page.MusicWidget`, title "YouTube Music widget") and the
  Step counter. NEW until the step counter page is first opened (`StepSettings.tried`).
- Music widget changes (mockup `v5/widget_fix_mock.png`): no wave (plain bar; "seekbar is not interactive"), repeat in
  place of dislike via androidx.media `MediaControllerCompat` (framework MediaController has no repeat mode; fallback =
  custom action named repeat/loop), tall title one line. Debug player is a MediaSessionCompat so repeat shows.
- Step counter (mockups `sp/steps_mix_mock.png`, `steps_mix_mock2.png` (no pill marker on rings, owner),
  `steps_exceeded_mock.png`): `steps/` (`StepMetric`, `StepSettings` prefs "steps", `HealthData` (connect-client 1.1.0,
  aggregate today's totals, cached JSON), `StepArt` (round bitmap), `StepWidget` + `StepRefreshWorker` 15 min) and
  `ui/widgets/StepCounterScreen.kt` + `HealthRationaleActivity` (+ manifest alias, required by Health Connect).
  Reordering is by toggle order (drag to reorder from the mockup not built). Google Fit / Health screenshots were
  layout ideas only. Smoke suite `steps` (pm grants health permissions; emulator has no data, so "No data yet").
- `MainActivity` opens any page by key from `--es open <key>` (smoke test: `widgets`, `steps`, `permissions`).
- 1.3.1 (owner, 2026-12-27): taps open the respective apps: music widget root → player (`openPlayerIntent`, YouTube Music
  when idle), step widget → `HealthData.openSourceIntent` (prefs "steps" `source` = launchable data origin with the most
  of the first metric; else Health Connect settings; Toolkit while not set up). Two-ring round widget has curved labels
  (`ringLabel`: top with unit, bottom name only; no unit where it repeats the name: steps, floors; mockup
  `v7/ring_labels_mock.png`, top label made smaller). New widget card on the Widgets page = #3A3A3C on dark
  (owner picked it after mockups at #2B2B2B/#3A3A3C/#4E4E52), surfaceContainerHighest on light.
- 1.3.3 (owner: "open google health instead of google fit as fit is being deprecated"): `openSourceIntent` maps Google Fit
  (`com.google.android.apps.fitness`) and "no source" to Google Health (`com.fitbit.FitbitMobile`, the Fitbit app's
  package, kept after the 2026 rename) when installed.
- **1.4.0 (user, 2026-12-28)**: app-common's snow that piles up, slides, falls and turns with the phone; `UpdateNotes` for an update's
  notes (`notesText` is gone); its haptics by Google's guides (its docs/HAPTICS.md: read it before adding a control). Gaps
  filled here: `VideoTimeline` (notches across what is seen, GRAB/DROP for a marker), the update frequency and two outcomes.
- **1.4.2 (leader's rollout, owner approved, 2026-12-29)**: app-common eb9a4e0: a page that's leaving takes no touches
  (`PredictiveBackPages`; taps right after Back used to land on the page just left), the search bar lets go of the focus
  with the keyboard, `BackButton`/`PageScaffold`/`SectionHeader` from app-common, "Clear history and counts" =
  `SettingRow(feel = Haptic.WARNING)`. Smoke suite `app` checks the fix (`checked_of`; animations ×5, Back then a tap 0.3 s
  later where "Colours from wallpaper" was; screenshots 96–97).
- **1.5.0 (leader's rollout, owner approved, 2026-12-30)**: app-common 4ec5a95: stronger haptics, `AppSheet` for every sheet
  (Updates, Community opt-in, Video splitter, Step counter), `DownloadHaptics` beside both update bars (the Video splitter keeps
  its own `ProgressHaptics(steps = 100)`), the new swipe back, Settings › Localization (`Page.Localization`, `LocalizationScreen`,
  `Localization.init` in ToolkitApp, `SharedSettings.pull` in onStart, `SharedSettingsProvider` in the manifest), dates through
  `Dates.show`. Smoke suite `app`: Localization → 31 January, 2028, Settings summary checked, set back (screenshots 98–99); dumps
  delete the old ui.xml first and logcat is 16 MB (app-common docs/CI.md traps 8–9). Picture picker not used (Toolkit has no pictures).

## Picture picker for other apps (1.6.0, owner-approved mockups 2026-12-31, scratchpad `crop/`, may be gone)

- Owner (via the leader): "Have the image picker be integrated into Toolbox app, and let it be used as an image picker by other
  apps"; then "No need to create a section as it is of no use in the app. Just add a toggle in settings so other apps can use the
  service"; then "Have take photos, find on google photos and choose from gallery as well; add a mockup in the settings menu so
  others know what it offers"; approved ("Yes") `picker_sources_mock.png`.
- No Home tool. Settings › Picture picker (`Page.Picker`): drawn preview, switch "Let other apps use it" (off by default, NEW
  until first on), "What it offers". `PickActivity` is a disabled component while off. Code and flow: docs/ARCHITECTURE.md.
- Frames: app-common's `PictureCropSheet(shapes, onShape)` (app-common #53, merged as 58318f0; asked for by this chat): Square · Circle · 4:3 · 3:4 ·
  16:9 ("More" dropped, the owner never said what it should hold); none when the caller sent aspectX/aspectY. `mayShrink = false`.
  Smoke suite picks 16:9 (1440×810) and 3:4 (900×1200).
- Not done: "com.android.camera.action.CROP" (offered to the owner, no answer); several pictures at once (one is returned).
- **1.7.0 Google Images in place of Google Photos** (owner, 2026-12-31: "Add google image search instead of google photos, similar to
  MedicRx"; mockup `crop/picker_images_mock.png` approved "Yes"): app-common's `ImageSearchPage(null, …)` (moved there from MedicRx at this
  chat's request, app-common #54) full screen in PickActivity; camera and photo picker are app-common's `rememberPhotos`, debug pictures
  `uprightPicture` (Toolkit's own decode and camera file are gone). The leader changed two things from the mockup: the search bar replaces
  the title, and the line reads "Google gets what you search for, as in a browser". Smoke suite `picker` searches
  `tools/fake_image_search.py` on the host (10.0.2.2:8093, debug-only `image_search` extra, cleartext in debug only), never Google.


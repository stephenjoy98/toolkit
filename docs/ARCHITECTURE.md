# How Toolkit fits together

A single Android module (`app`), package `io.github.stephenjoy98.toolkit`, written in Kotlin with Jetpack Compose
and Material 3. No dependency injection, no navigation library: a small page stack and a few singletons
(`object`s) that hold state as `StateFlow`s. The community recap server is separate, in `server/`.

```
app/src/main/java/io/github/stephenjoy98/toolkit/
├── ToolkitApp.kt        Application: starts prefs and stores, schedules background jobs
├── tools/Tools.kt       The list of tools on the home screen (add new tools here)
├── links/               The link cleaner: engine, rules, clipboard, history, recap data
├── data/                App-wide settings (Prefs) and the changelog parser
├── update/              Self-update from GitHub releases
├── apps/                "My apps" list on the About page (shared verbatim with the owner's other apps)
└── ui/                  Screens; ui/links/ holds the link cleaner's screens
```

## Pages

`ui/MainActivity.kt` keeps a stack of `Page` keys (a sealed interface) in `rememberSaveable`. `open(page)` pushes,
back pops (with predictive back). Every screen is a composable taking `onBack` and, where it opens other pages,
`open`. To add a screen: add a `Page`, give it a key in `Page.key`/`fromKey`, and draw it in the `when` in
`MainActivity`.

## Settings pages

Every settings page is built from `ui/SettingsGroup.kt` (the same file in Mycopi and heat-map): `SettingsGroup("Title")
{ tile { SettingRow(...) } }` draws each row as its own tile, Gmail-style, with big corners at the ends of a group.
`tile(highlight = true)` plus `SettingRow(new = true)` marks a new feature (theme `primaryContainer` + NEW badge);
drop both once people have tried it. The group block may skip tiles with plain `if`s.

## Adding a tool

1. Add an entry to `Tools.ALL` in `tools/Tools.kt` (name, one-line description, icon, group, page).
2. Add its `Page` and screen as above.
3. The home screen sorts and groups tools itself (A to Z with the device's collator), so nothing else changes.
4. Add a line to `FEATURES` in `ui/AboutScreen.kt`, a CHANGELOG entry, README, and smoke-test taps.

## Link cleaner (`links/`)

How a link is cleaned, in order (`LinkCleaner.clean`):

1. `UrlParts.parse` splits the link without decoding it, so what isn't removed stays byte-for-byte the same.
2. Skip sites the user listed (`CleanOptions.skipSites`).
3. Redirect links (`google.com/url?q=…`) are unwrapped, up to `MAX_REDIRECTS` times, using ClearURLs
   `redirections`.
4. Parameters (query and `#fragment` parameters) matching a ClearURLs rule for the site, a global rule, Toolkit's
   own list (`ToolkitRules`: ad, email and analytics names ClearURLs lacks), or the user's own list are removed.
   With "Remove every parameter" (`CleanOptions.removeAll`) every other query parameter goes too, except names
   `KeepParams` keeps (everywhere, or per site) and sites in `keepParamsSites`. Add a site's needed names to
   `KeepParams.SITES` when it breaks. Strict mode also trims product links to their ID (`ProductPaths`: Amazon,
   Best Buy, Walmart), as link-cleaner-js (linkcleaner.app's engine, MIT) does. Each removed name is kept as a `RemovedParam` with its `TrackerKind`.
5. `LinkTransforms.apply` makes the optional changes (FxTwitter, Shorts, youtu.be, Amazon tag…).
6. Optional readable letters (`Percent.decodeLetters`).

`ClearUrlsRules` parses the ClearURLs JSON into `Provider`s with compiled regexes. `RulesStore` holds the current
cleaner: a downloaded copy in `filesDir` if there is one, else the bundled asset; `RulesUpdateWorker` refreshes it
weekly. `TrackerKinds.kindOf` sorts parameter names into kinds by name patterns (add patterns there).
`ShortLinks.expand` follows HEAD redirects for known shorteners.

Ways in, all ending in `ClipboardCleaner`:

| Entry | Class |
| --- | --- |
| Copy detected by accessibility events | `CopyWatcherService.cleanClipboardNow`: a 1×1 transparent accessibility overlay takes window focus (Android 10+ only lets the focused app read the clipboard), cleans, and is removed. No activity, so nothing flickers. If focus doesn't come within 600 ms it falls back to `CleanActivity` |
| Quick Settings tile | `CleanTileService` → `CleanActivity` |
| Share menu / text selection menu | `CleanActivity` (`ACTION_SEND`, `ACTION_PROCESS_TEXT`) |
| Opening Toolkit | `MainActivity.onWindowFocusChanged` |

`ClipboardCleaner` remembers what it last wrote so its own clipboard change doesn't start another round.

Storage: `LinkStore` (SQLite `links.db`): `links` (history, pruned by `KeepLinks`) and `counts(day, site, param,
kind, n)`, where a row with `param = ''` counts links. The recap screens read `LinkStore.recap(from, to)`. Counts
are separate from history, so the recap survives "Don't keep links". Settings for the cleaner live in
`LinkSettings` (SharedPreferences `links`); app-wide ones in `data/Prefs` (`toolkit`).

## Community recap

`links/CommunityRecap.kt` builds one report per month from `counts` (the opt-in sheet shows this exact JSON) and
`CommunityUploadWorker` sends last month's once a day until it goes through. The server's address is
`BuildConfig.COMMUNITY_URL`, from the `communityUrl` Gradle property; empty hides the feature. Server details:
[server/README.md](../server/README.md).

## Tests and checks

- `app/src/test/…/LinkCleanerTest.kt`: JUnit tests of the cleaner against the real bundled rules.
  `./gradlew testDebugUnitTest`.
- `tools/emulator-smoke.sh`: CI installs the app on an emulator, shares tracked links to it, taps through every
  screen and pushes screenshots to the `ci-screenshots` branch. Keep its tap labels in step with the UI text.
- `server`: `npm run check && npm test`.

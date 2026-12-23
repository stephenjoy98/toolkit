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
└── ui/                  Screens; ui/links/ holds the link cleaner's screens; Theme.kt feeds prefs to AppTheme

app-common/              Git submodule (https://github.com/stephenjoy98/app-common), Gradle module :common:
                         theme, settings tiles, About parts, apps list, every ic_* icon, shared by all the apps
```

## Shared code (app-common)

Anything that looks the same in all of the owner's apps lives in the `app-common` submodule, package
`io.github.stephenjoy98.common`: `theme.AppTheme` (Toolkit's `ToolkitTheme` passes it the theme, wallpaper-colour
and expressive prefs), `settings.*` (tiles), `about.*` (About page parts), `apps.*` (the apps list and its install
receiver, declared in the library's manifest), `ui.SwipeSnackbarHost` and all `R.drawable.ic_*` icons
(`android.nonTransitiveRClass=false` merges them into Toolkit's `R`). Change them there, not here: see
app-common's README. After cloning run `git submodule update --init`.

Haptics: app-common's `haptics` package. Buttons use `onClick = tapped { … }` (TAP; `tapped(Haptic.SELECT)` for chips,
segmented buttons and radio rows; `tapped(Haptic.CONFIRM)` where the tap copies a link), switches `switched { … }`,
and outcomes `Haptics.play(…)` (CleanActivity: CONFIRM when a link was cleaned, REJECT when there was none; rules
updated or not; Clear history WARNING then REJECT). `SettingRow` and the About parts buzz by themselves. There's
no switch: it follows the phone's touch feedback setting.

## Pages

`ui/MainActivity.kt` keeps a stack of `Page` keys (a sealed interface) in `rememberSaveable`. `open(page)` pushes,
back pops (with predictive back). Every screen is a composable taking `onBack` and, where it opens other pages,
`open`. To add a screen: add a `Page`, give it a key in `Page.key`/`fromKey`, and draw it in the `when` in
`MainActivity`.

## Settings pages

Every settings page is built from app-common's `SettingsGroup` (shared with every app): `SettingsGroup("Title")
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

## Dock, What's new and winter (0.7.0)

The first page and Settings share app-common's `AppDock` (home tab on the left, Settings on the right, as in every
app), drawn by `MainActivity` over the page stack; pages leave `LocalDockInset` free at the bottom. What's new after
an update is app-common's short `WhatsNewSheet`, reading the bundled CHANGELOG.md with app-common's `Changelog`.
The winter theme is app-common's `winter` package: `ProvideSnow` in the theme, `Snowfall()` over the app and
`winterTile()` in Settings → Look and feel.

## Settings as a tree

The first page is app-common's `SettingsTree`, which decides the order in every app. All of it is in `ui/SettingsScreen.kt`:
`SettingsScreen`: Look and feel (`LookScreen`), Link cleaner (`ui/links/LinkSettingsScreen.kt`: `LinkSettingsScreen` opens
`LinkRemovedScreen`, `LinkChangeScreen`, `LinkRulesScreen`, `LinkKeptScreen` and `LinkAfterScreen`), Updates, About. A new
tool with settings gets a `section(…)` in `SettingsScreen`, or a new `section(…)` with its own `Page` in `MainActivity`; never as a tile on the first page.

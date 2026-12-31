# How Toolkit fits together

A single Android module (`app`), package `io.github.stephenjoy98.toolkit`, written in Kotlin with Jetpack Compose
and Material 3. No dependency injection, no navigation library: a small page stack and a few singletons
(`object`s) that hold state as `StateFlow`s. The community recap server is separate, in `server/`.

```
app/src/main/java/io/github/stephenjoy98/toolkit/
├── ToolkitApp.kt        Application: starts prefs and stores, schedules background jobs
├── tools/Tools.kt       The list of tools on the home screen (add new tools here)
├── links/               The link cleaner: engine, rules, clipboard, history, recap data
├── video/               The video splitter: cut plan and names, cutting, saving, background job, settings
├── music/               The YouTube Music widget: media session follower, widget renderer, colours, settings
├── steps/               The step counter widget: metrics, settings, Health Connect reads, ring drawing, widget
├── data/                App-wide settings (Prefs) and the changelog parser
├── update/              Self-update from GitHub releases
└── ui/                  Screens; ui/links/ and ui/video/ hold each tool's screens; Theme.kt feeds prefs to AppTheme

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

Small building blocks come from app-common's `ui/Basics.kt` too: `MaterialIcon`, `TipIconButton`, `WideAlertDialog`,
`EmptyState` (since 1.4.1), `BackButton`, `PageScaffold` and `SectionHeader` (since 1.4.2); import them from
`io.github.stephenjoy98.common.ui`. Toolkit has no `ui/Common.kt` of its own any more. A release's notes (Updates page and update sheet) are drawn
by app-common's `UpdateNotes`, and the download bar there has `ProgressHaptics`.

Haptics: app-common's `haptics` package. Buttons use `onClick = tapped { … }` (TAP; `tapped(Haptic.SELECT)` for chips,
segmented buttons and radio rows; `tapped(Haptic.CONFIRM)` where the tap copies a link), switches `switched { … }`,
and outcomes `Haptics.play(…)` (CleanActivity: CONFIRM when a link was cleaned, REJECT when there was none; rules
updated or not; Clear history WARNING then REJECT). `SettingRow` and the About parts buzz by themselves. There's
no switch: it follows the phone's touch feedback setting.
Drags follow app-common's docs/HAPTICS.md: the Video splitter's timeline has `rememberNotches(20)` across what is seen (a STEP
each twentieth of the strip while scrubbing or moving a marker, EDGE at either end, as far apart however far it's zoomed), GRAB when a marker starts to move and DROP
when it's let go; the −1 s / +1 s buttons play STEP on every step, held or not.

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

## Video splitter (`video/`, `ui/video/`)

From picking a video to saved parts, in order:

1. **Picking** (`VideoSplitterScreen`): `PickVisualMedia(VideoOnly)` (the photo picker; on older phones it falls back
   to the document picker), a "Split video" share or "Open with" (SEND, SEND_MULTIPLE's first video, VIEW:
   `MainActivity.takeSharedVideo` → `VideoInbox` → the page), or a
   recent video (`VideoSettings.recent`, kept where `takePersistableUriPermission` allows). `VideoInfo.load` reads
   the name and size (OpenableColumns) and length and picture size (MediaMetadataRetriever, rotation applied).
2. **Placing cuts** (`Editor`): ExoPlayer on a TextureView with EXACT seeking, so the frame shown is where a cut will
   fall. `VideoTimeline` draws the filmstrip (`VideoInfo.frames`, keyframe thumbnails), flags, part bars and playhead
   on one Canvas and handles taps (select a flag / seek), drags (scrub / move the selected flag) and pinch (zoom,
   `TimelineZoom`). Markers are a `List<Long>` of milliseconds saved across rotation; Equal parts come from
   `SplitPlan.equalCuts`; By size from `SizePlan` (`read`: MediaExtractor's sample sizes of every track in 100 ms steps,
   scaled to the file size, plus the video track's keyframes; `cuts`: walk until the next step passes the limit × 0.97
   for fast cuts, snapped to a keyframe, or × 0.92 for exact cuts). `SplitPlan.parts` turns cuts into `Part`s (cuts closer than `MIN_PART_MS` are dropped).
3. **Split** (`rememberSplitStarter`): checks a picked folder still has its write permission (else asks for a folder)
   and, on Android 8–9, WRITE_EXTERNAL_STORAGE; then `SplitWorker.start` saves a `SplitJob` (JSON in filesDir:
   WorkManager's Data is capped at 10 KB) and enqueues the unique work `video-split`.
4. **Cutting** (`SplitWorker`, a foreground CoroutineWorker, type dataSync): for each part, `Cutter.exact` (Media3
   Transformer with `experimentalSetTrimOptimizationEnabled`, driven from its own HandlerThread looper, progress
   polled every 150 ms) or `Cutter.fast` (MediaExtractor → MediaMuxer, from the keyframe at or before the start,
   samples copied as they are, rotation kept) writes cacheDir/split/part.mp4.
5. **Saving** (`Output`): MediaStore with RELATIVE_PATH `Movies/VideoSplits/` and IS_PENDING on Android 10+, plain
   files plus a media scan on 8–9, or `DocumentsContract.createDocument` in a picked folder (persisted tree
   permission). Names from `PartNames` (`Numbering`, `Separator`; padding grows with the number of parts; `unique`
   adds " (2)"). The temporary file is deleted after each part.
6. **Showing it** (`SplitProgress`): `SplitWorker.state` (Running with the whole job's fraction by video time and an
   ETA; Done; Ended for Stop or an error). app-common's `WavyCircularProgress` and `ProgressHaptics(steps = 100)`;
   CONFIRM per saved part, DONE at the end. `VideoActions` shares, plays and opens the folder (the external storage
   provider's folder URI, which Files opens).
7. **Share all and delete** (`ShareCleanup`): `shareAndDelete` stores the parts as the current offer (prefs
   `share_offer`) and opens the share sheet with an IntentSender to `ChosenReceiver`, which Android calls only when an
   app is picked. `scheduleOffer` → `schedule` keeps a `PendingDelete` (prefs `pending_deletes`: id, time, URIs) and
   enqueues `DeleteSharedWorker` (unique work `delete-shared-<id>`, delay = `VideoSettings.deleteAfter`). The worker
   deletes each URI by its kind (MediaStore row, file, or document in a picked folder) and forgets the entry; `keep`
   cancels it. `SplitProgress` shows the countdown on each row, a card with "Keep them", and a snackbar after sharing.
   The debug build's receiver takes `delay_ms` so the smoke test can see a real delete.

Settings (`VideoSettings`, SharedPreferences "video"; `VideoSettingsScreen` with `SaveFolderDialog` and
`PartNamesDialog`): folder, custom tree URI, folder per video, exact cuts, numbering, separator, merge short last
part, recent videos, `tried` (the home tile's NEW badge until the first split), `delete_after` (`DeleteAfter`: 5 min,
1 hour, 1 day, 1 week) and `delete_tried` (the After sharing tile's NEW badge).

## Widgets (`ui/widgets/WidgetsScreen.kt`)

The home tool "Widgets" (`ToolGroup.WIDGETS`, Page `Widgets`) is a card per widget with a live preview made from the
widget's own `RemoteViews` (`WidgetPreview`, in `ui/music/MusicWidgetScreen.kt`), each opening that widget's page. A new
widget: its provider + layouts + `xml/widget_*_info.xml` + manifest receiver, a page and `Page` key, a card here, README,
FEATURES, CHANGELOG, and a smoke suite.

## Music widget (`music/`, `ui/music/`)

1. `MusicListener` is a `NotificationListenerService` that ignores every notification. Android binds it while the person
   has given Toolkit notification access, and that binding is the key `MediaSessionManager.getActiveSessions` asks for.
2. `MusicSession.attach` (from `onListenerConnected`) listens for active sessions, picks the chosen player's
   (`MusicSettings.player`, YouTube Music by default, "" = whichever is playing) and follows it with a
   `MediaController.Callback`. `publish` turns metadata and playback state into `NowPlaying` (title, artist, art,
   duration, position + speed + update time, playing, thumbs custom actions found by name, `Repeat`) and redraws.
   Repeat isn't in the framework `MediaController`, so a `MediaControllerCompat` on the same token reads and sets it
   once its extra binder is ready (`onSessionReady`); a custom action named repeat/loop is the fallback.
   While playing with the screen on and a widget placed, a 1 s tick redraws the bar (art and its
   colours are cached, and the time is a `Chronometer` the launcher counts itself); screen on and configuration changes
   (dark/light) redraw too.
3. `MusicWidget` (an `AppWidgetProvider`) draws `widget_music_row` or `widget_music_tall` for a `WidgetSize`
   (`ROW_S/M/L/XL`, `TALL_M/L/XL`, picked by width and height in dp). Android 12+ gets a `RemoteViews` size map so the
   launcher switches while resizing; older Android uses the widget's options. `Frame` is worked out once per redraw and
   its bitmaps (rounded 192 px art, the progress bar) are shared by every size, so the update stays small.
   Colours (`WidgetColours`): from the art's main hue (`fromArt`) while playing and `artColours` is on, else
   `theme()`: wallpaper colours (system_accent/neutral resources) when "Colours from wallpaper" is on, else
   app-common's neutral schemes; dark or light from Toolkit's Theme setting.
4. Buttons broadcast `PLAY/NEXT/PREV/LIKE/REPEAT` back to `MusicWidget.onReceive` → transport controls. With no session,
   play sends a media key through `AudioManager`, which resumes the last player.
5. `MusicWidgetScreen` (Page `MusicWidget`, opened from Widgets): the access card,
   a live preview made from the real `RemoteViews`, Add to home screen (`requestPinAppWidget`) and the settings.
   Settings: SharedPreferences "music" (`player`, `art_colours`, `likes`, `tried`).

Debug builds have `music/DebugMediaReceiver` (src/debug), which plays a pretend song (a `MediaSessionCompat`, so it
has a repeat mode) so the smoke test's `music` suite can check the widget without YouTube Music.

## Step counter widget (`steps/`, `ui/widgets/StepCounterScreen.kt`)

1. `StepMetric`: the five metrics (label, icon, default colour and goal, units: km or miles by region) and the palette.
   `StepSettings` (SharedPreferences "steps"): `shown` (ordered, 1–3), goals, colours, `tried`. Each change redraws.
2. `HealthData`: Health Connect's availability, which read permissions are granted (`granted`, cached), and `refresh`,
   one `aggregate` call for today's totals of the shown metrics (calories = active calories, active minutes = exercise
   session time), stored as JSON in "steps" so widgets draw without asking again. A reading from another day reads as none.
   It also notes the source app (`source`: of the result's `dataOrigins`, the launchable one that wrote the most of the
   first metric) for the widget's tap, `openSourceIntent`; no source → Health Connect's own screen.
3. `StepArt.round` draws the round widget at 480 px: curved label and line (`drawTextOnPath`), one ring or two
   concentric ones, laps past 100% lighter with a shadow at the tip. `StepWidget` picks round / wide / row per size
   (`kindFor`), sends a size map on Android 12+ with one shared ring bitmap, and fills tiles t1–t3 (layouts
   `widget_steps_*`). `Frame.now(sample = true)` gives example numbers for previews.
4. `StepRefreshWorker` (unique periodic "steps_refresh", 15 min) runs while a widget is placed (scheduled in
   `onUpdate`/`onEnabled`, cancelled in `onDisabled`); `MainActivity.onStart` refreshes too, because background reads
   need "Access data in the background" (Android 14+).
5. The page asks with `PermissionController.createRequestPermissionResultContract`; `HealthRationaleActivity` (and the
   `ViewPermissionUsageActivity` alias) is the explanation Health Connect insists on before it shows its dialog.

## Permissions (`ui/PermissionsScreen.kt`)

Settings › Permissions is app-common's layout (`PermissionsGroup`, the same page in every app) filled by
`ToolkitPermissions`: each `PermissionItem` has a stable key, what it's for, whether Android allows it now, and where a
tap goes (Android's dialog for notifications, otherwise that permission's settings screen). "Turned off" comes from
app-common's `PermissionMemory`, which remembers keys it has seen allowed. The page reads everything again on each
resume (`rememberResumeTick`). Health Connect appears only on phones that have it. A new permission: add it to the manifest, then a `PermissionItem` in `needsOk` or
`atInstall`, and say it in README's privacy part.

## Community recap

`links/CommunityRecap.kt` builds one report per month from `counts` (the opt-in sheet shows this exact JSON) and
`CommunityUploadWorker` sends last month's once a day until it goes through. The server's address is
`BuildConfig.COMMUNITY_URL`, from the `communityUrl` Gradle property; empty hides the feature. Server details:
[server/README.md](../server/README.md).

## Tests and checks

- `app/src/test/…/LinkCleanerTest.kt`: JUnit tests of the cleaner against the real bundled rules;
  `video/SplitPlanTest.kt`: cuts, parts, typed times and part names; `ui/video/DeleteWordsTest.kt`: the countdown's
  wording; `video/SizePlanTest.kt`: parts under the limit, shorter in busy scenes, fast cuts on keyframes;
  `music/MusicWidgetTest.kt`: widget sizes and album-art colours. `./gradlew testDebugUnitTest`.
- `tools/emulator-smoke.sh`: in suites (`links`, `app`, `video`, `music`; `all` locally) that CI runs at the same time, each on
  its own emulator, beside the build and the unit tests. CI installs the app on an emulator, shares tracked links to it, taps through every
  screen, splits `tools/smoke-video.mp4` twice (exact at a marker, fast into equal parts; steps.txt lists the files
  saved) and pushes screenshots to the `ci-screenshots` branch. Keep its tap labels in step with the UI text.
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
`LinkRemovedScreen`, `LinkChangeScreen`, `LinkRulesScreen`, `LinkKeptScreen` and `LinkAfterScreen`), Permissions,
Localization (`LocalizationScreen` = app-common's `LocalizationTiles`), Updates, About.

**Localization (1.5.0)**: `ToolkitApp` calls `Localization.init` with the "toolkit" prefs; `MainActivity.onStart` calls
`SharedSettings.pull` (never the Application: reading another app starts it); the manifest declares app-common's
`SharedSettingsProvider` (read-only, harmless choices only). Every full date people see goes through `Dates.show(date)`
(recap period and week titles, history, rules updated, split schedule); weekdays, clock times, month names and stored keys
(`LinkStore` days, the community report) stay as they are. Sheets are app-common's `AppSheet`, and the update download
has `DownloadHaptics` (progress, READY, REJECT) on the Updates page and in the sheet. A new
tool with settings gets a `section(…)` in `SettingsScreen`, or a new `section(…)` with its own `Page` in `MainActivity`; never as a tile on the first page.

## Picture picker (`picker/`, `ui/picker/`, 1.6.0; Google Images 1.7.0)

Toolkit as a picture picker for other apps; no tool on Home (owner, 2026-12-31). In order:
1. `PickerSettings` (prefs "picker": `enabled`, off by default; `tried`) enables or disables `PickActivity` as a component with
   `setComponentEnabledSetting(DONT_KILL_APP)`, so Android lists Toolkit only while the switch is on. `init` re-applies it at
   every start. UI: `ui/picker/PickerSettingsScreen.kt` (`Page.Picker`, key "picker"; a drawn preview, the switch, "What it
   offers"); its row in `SettingsScreen` uses `pickerSummary`.
2. `PickActivity` (exported, GET_CONTENT + PICK image/*, translucent): `SourcesSheet` (an `AppSheet` of SettingRow tiles):
   camera and Android's photo picker through app-common's `rememberPhotos(maxSide = 4096)` (camera app via its own
   FileProvider, no CAMERA permission; picture upright by `uprightPicture`), and Google Images through app-common's
   `ImageSearchPage(null, …)` shown full screen (a search bar, nothing sent until a search; press and hold a picture →
   bitmap + host). The page stays under the crop sheet, so "Another one" goes back to the results.
3. Then
   app-common's `PictureCropSheet` fits it (frame from the caller's `aspectX`/`aspectY`, size from `outputX`/`outputY`,
   clamped; else the frames in `FRAMES`, longest side 1440).
4. `PickedPicture.save` writes a JPEG to `cache/picked/` (no EXIF) and the result is its `${applicationId}.picker` FileProvider
   URI with `FLAG_GRANT_READ_URI_PERMISSION` and ClipData. Back = RESULT_CANCELED. Each save schedules `PickedCleanupWorker` (WorkManager, 61 min) to delete files over an hour old; also done each
   time the picker opens.
Untrusted input: only the caller's int extras are read (clamped); pictures come only from pickers Toolkit opened. Debug builds
take `debug_picture` (a file name inside Toolkit's own files) and `image_search` (sets `ImageSearch.api` to the smoke test's
stand-in, `tools/fake_image_search.py` on the host at 10.0.2.2; plain http is allowed in debug builds only) for the smoke test,
and have `DebugPickCaller` (src/debug), a
stand-in app that asks and logs what comes back. Smoke suite `picker`.


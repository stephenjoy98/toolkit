# Toolkit

An Android toolbox by [@stephenjoy98](https://github.com/stephenjoy98): small, private tools in one Material 3 app.
Tools arrive one at a time, each finished before the next: the **link cleaner**, the **video splitter** and two
**widgets** (a YouTube Music player and a step counter) so far.
Measuring, unit conversion, light and signal, time tools and the phone's sensors come next.

No account, no ads, no analytics. Toolkit has the internet permission only to update the tracker rules, check
GitHub for app updates, list my other apps, and search Google Images when you choose that in the picture picker. Videos are split on the phone and never uploaded. The music widget
reads only the music player's controls (through notification access, which it asks for once) and sends nothing anywhere.
The step counter reads only today's totals from Health Connect, only for what it shows, writes nothing there, and keeps
the numbers on the phone.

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

## Video splitter

Pick a video (Android's photo picker, so Toolkit sees only that video), or send one to Toolkit with **Split video**
in the Share menu or **Open with** (of several shared videos the first is taken), and split it into parts.

- **Markers**: play or scrub the video and tap **Add marker** where a part should end. Pinch the timeline to zoom in
  (down to about 5 seconds across the screen). Tap a flag to fine-tune it: **−** and **+** move it a second at a time
  (hold to keep going), or type its time as `1:35`, `1:35.25` or `95`. Arrows jump between flags, Undo takes back the
  last change, and the parts list plays any part on its own.
- **Equal parts**: type a length in seconds or minutes, or pick 10 s, 15 s, 30 s, 1 min, 2 min, 5 min or 10 min. The
  line under the timeline says what you'll get ("7 parts: six of 0:30, last one 0:10"); a short last part can be
  added to the one before.
- **By size**: every part under a size you type in MB or GB, or pick 10, 16, 25, 50, 100 or 500 MB (for apps and
  mail with a file limit). Cuts land where the file actually reaches that size, measured from the video's own sample
  sizes, so a busy scene gets a shorter part. Fast cuts land on keyframes and fit exactly; exact cuts aim 8% under,
  because their first frames are re-encoded. (Android 8 and 8.1 can't read sample sizes, so there the size is spread
  evenly by length.)
- **Exact cuts** (on by default): each part starts on the very frame you marked. Only the few frames up to the next
  keyframe are re-encoded (Media3 Transformer's trim optimisation), the rest is copied. Off: parts are copied
  untouched and start at the keyframe just before your mark (usually under 2 seconds early), which is much faster.
- **Where parts go**: Movies › VideoSplits (default, no permission needed from Android 10), Movies, or any folder you
  pick; optionally a folder for each video. Android 8 and 9 ask for the storage permission once.
- **Names**: after the video, numbered `-1`, `-01` (default; grows to `-001` past 99 parts) or `-001`, with a dash,
  underscore or space. A name that's taken gets " (2)"; nothing is ever replaced.
- Splitting keeps going in the background with a notification. The ring shows the progress to two decimals and you
  can feel it fill (a light tick each 1%, a firmer one per saved part). Then share or play each part, share them all,
  or open the folder.
- **Share all and delete**: shares every part, then deletes them after 5 minutes, 1 hour, 1 day (default) or 1 week
  (Settings › Video splitter › After sharing), so they don't fill the phone. The countdown starts only once you pick
  an app; backing out of the share sheet deletes nothing. Each part shows when it goes, and **Keep them** cancels it.
  No extra permission is needed because Toolkit made the files (after a reinstall Android no longer counts it as their
  owner, and those parts simply stay).

## Widgets

One **Widgets** tile on the home screen lists Toolkit's home screen widgets, each with a live preview.

### YouTube Music widget

A home screen player for YouTube Music (or whichever app is playing), in Toolkit's Material 3 Expressive look.

- Album art, song, artist, a progress bar, and play/pause, previous and next. The song name stays on one line. Tap anywhere but the buttons to open the player (YouTube Music when nothing plays).
- **Resizable from 2×1 to 5×2**: 2×1 is the art and play/pause; 3×1 adds the song; 4×1 the bar and skip buttons; 5×1
  the times; two rows give bigger art, a bigger progress bar, the app's name, like and repeat. Layouts switch at
  widths in dp, so each launcher's grid gets the one that fits.
- **Colours**: from the album art while a song plays (can be turned off); Toolkit's theme (and your wallpaper colours,
  if that's on) when nothing plays.
- **Like** and **repeat** on two rows (4×2 and bigger). Repeat goes off → the whole queue → this song, like the player's
  own button; it lights up while on. Both show only when the player offers them to other apps (there's no standard way
  to like a song on Android, so like depends on the player).
- **Setup**: the Music widget page asks for notification access once, because Android hands music controls only to
  apps that have it. Toolkit reads no notifications, only the player's song, picture, position and buttons. The page
  shows the widget live and has **Add to home screen**.
- The time counts every second and the progress bar moves every second while the screen is on. The bar only shows
  where the song is; home screen widgets can't be dragged, so it isn't a seek bar.

### Step counter widget

Today's activity from **Health Connect** (where your phone, watch and fitness apps put it), in your colours.

- Pick **one to three** of steps, distance, calories burned, floors climbed and active minutes, in the order you like,
  each with its own colour (12 to choose from) and daily goal. Defaults: steps in blue (8,000), distance in green.
- **2×2** is round: one metric gets a ring with its name curved along the top; two get a ring each, the first outside.
  **4×2** is the ring plus a tile per metric; **4×1** is a tile per metric side by side. Resizable from 2×1 to 5×2.
- **Past the goal** the ring keeps going as a lighter second lap, and the tiles say "127% ✓".
- It refreshes every 15 minutes when Health Connect allows background reading (Android 14+), and whenever you open
  Toolkit. Distances follow your region (miles in the US).
- **Tap** it to open the app your steps come from (the one that recorded the most today; Google Health in place of
  Google Fit), or Health Connect.
- On the round 2×2 with two rings, small curved labels say what each number is: the top one with its unit
  ("Distance · km"), the bottom one by name; steps are never labelled "steps" twice.
- **Setup**: the Step counter page asks Health Connect for what the widget shows, previews it at three sizes and has
  **Add to home screen**.

## Picture picker for other apps

Toolkit has no picture tool of its own; it helps your other apps when they ask you for a picture. Turn it on in
**Settings › Picture picker** (off until you do; the page shows what it offers). Then, when an app asks for a picture:

- Choose **Toolkit** in Android's list, then **Take a photo** (your camera app takes it, so Toolkit needs no camera
  permission), **Find on Google Images** (a search in Toolkit: type what you want, then press and hold a picture) or
  **Choose from gallery** (Android's photo picker, so Toolkit needs no storage permission and sees only the picture you
  pick).
- Fit it in a frame by pinching and dragging, then **Send to** the app. If the app asked for a shape or size, Toolkit
  uses it.
- **Privacy**: the app gets only the cropped picture, re-encoded as a JPEG, so the photo's location, camera and time are
  left out. Toolkit keeps its copy for an hour, for the app to read, then deletes it, even if you don't open Toolkit again.
  Only when you search Google Images does anything go to Google: it gets what you search for, as in a browser (the
  address, the browser's name and Google's cookies in Toolkit), and the site a picture comes from gets asked for it.
- **Frames**: square, circle, 4:3, 3:4 or 16:9; the picture always fills the frame. A circle comes back as the square around
  it, as Android's contacts and round profile pictures expect, so an app that doesn't round it shows a square.
- **Limits**: one picture is returned each time, even when an app asks for several. Apps that open Android's own photo picker never
  offer Toolkit, and on some newer phones Android may send picture requests straight to it.

## Everything else

- Home screen with every tool in a grid or a list, grouped by kind or A to Z, with search.
- Light, dark or system theme; colours from your wallpaper (Android 12+); Material expressive.
- Vibration: a different buzz for each kind of action (tap, choose, switch on or off, link copied, nothing to
  clean, clear history), from app-common's haptics engine; it follows your phone's touch feedback setting.
- Updates from GitHub releases (stable, stable features only, or beta), and a list of my other apps on the About
  page.
- **Settings**: one short page of sections, each with a page of its own, in the same order in all my apps: Look and feel,
  Link cleaner, Video splitter, Picture picker, Permissions, Localization, Updates, About. Each widget's settings are on its own page under Widgets.
- **Localization** (Settings › Localization): how dates are written, 2028-01-31 by default. "Same in all my apps" makes my
  other apps on this phone use the same format: each lets the others read that choice and nothing else.
- **Permissions** (Settings › Permissions): every permission Toolkit has, what it's for, and whether it's allowed, not
  allowed yet, or turned off after being allowed; a tap opens Android's dialog or settings for it.
- **Dock**: a floating dock at the bottom, the same in all my apps: Tools · Settings.
- **Winter**: from December to February snow falls over the pages and piles up slowly on the cards. It
  follows the phone's tilt, and slides and tumbles off past 60° (Settings → Look and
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

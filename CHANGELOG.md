# Changelog

Everything that changes in Toolkit, newest first. Versions follow [Semantic Versioning](https://semver.org): the
first number goes up when something you rely on stops working the same way, the second for new features, the
third for fixes. This file is shown in the app as "What's new" and under About › Changelog.

## [1.7.0] - 2026-12-31

### Changed

- Picture picker: **Find on Google Images** in place of Google Photos. Type what you want a picture of, press and hold
  the one you like, then fit it in a frame as before. Google gets what you search for, as in a browser, and only when
  you search.

## [1.6.0] - 2026-12-31

### Added

- Picture picker for your other apps: when an app asks you for a picture, choose Toolkit, then take a photo, find one on
  Google Photos or choose one from your gallery, and fit it in a frame. The app gets only the cropped picture, without its
  location or camera details, and Toolkit deletes its own copy after an hour. Off until you turn it on in Settings › Picture picker, which also
  shows what it offers.

## [1.5.0] - 2026-12-30

### Added

- Settings › Localization: choose how dates are written (2028-01-31 by default, or 31 January, 2028 and four more). With
  "Same in all my apps" on, my other apps on this phone write dates the same way, without an account.

### Changed

- Vibrations are stronger, and you feel a sheet as it slides up.
- An update you download is felt all the way through, then once more when it's ready, or if it fails.
- Swiping back: the page stays solid under your finger, smaller, over the darkened page you're going back to.
- Dates in your recap, the link history, the rules' last update and the video splitter follow the date format.

## [1.4.2] - 2026-12-29

### Fixed

- A tap right after going back no longer presses something on the page you just left.
- The search box lets go when the keyboard is hidden, so the keyboard doesn't come back by itself.
- "Clear history and counts" gives one warning buzz instead of two.

## [1.4.1] - 2026-12-28

### Changed

- **Downloading an update ticks** as the bar fills, on the Updates page and the update card.
- Video splitter: holding **−1 s** or **+1 s** gives a soft tick each step instead of a firmer one.

## [1.4.0] - 2026-12-28

### Added

- **A timeline you can feel** in Video splitter: soft ticks as you drag along it, and a click when you pick up a marker and let
  it go.
- **More to feel**: choosing which updates to get, keeping a site's parameters, and a video that can't be opened.

### Changed

- **The winter snow behaves like snow**: it falls where the phone tilts and piles up slowly on the cards. Tilt the phone far and
  part of it slides along the card while part crumbles and falls; tilt the other way and it all turns round.
- **What's new in an update is easier to read**: the notes have a box of their own with a scrollbar.
- **Vibrations feel clearer**: good news rises, bad news is heavy, and phones without fine vibration get short clicks instead of a
  buzz.

### Fixed

- **A page opened from a widget or a notification** opens even when Android restarts Toolkit's screen while it's still starting.

## [1.3.4] - 2026-12-28

### Changed

- **Text boxes have a background** now, the same in all my apps.

## [1.3.3]

### Changed

- Step counter widget: steps recorded by Google Fit now open **Google Health** (the renamed Fitbit app) when it's
  installed, since Fit is being retired. With no app named by Health Connect it opens Google Health too, then Health
  Connect.

## [1.3.2] - 2026-12-27

### Fixed

- **App icons in About are up to date**: when one of my apps gets a new icon, the list shows it the next time you open About. It
  could take a week.

### Removed

- Cookbook Recipes from the list of my apps, while it's still work in progress.

## [1.3.1]

### Changed

- Step counter widget: tapping it opens the app your steps come from (the one that recorded the most today), or
  Health Connect, instead of Toolkit. Until Health Connect is allowed it still opens Toolkit to set it up.
- YouTube Music widget: tapping anywhere but its buttons opens the player (YouTube Music when nothing plays).
- Step counter widget, round with two rings: small curved labels say what the numbers are, the top one with its
  unit ("Distance · km", "Calories · kcal") and the bottom one by name. Steps never say "steps" twice.
- Widgets page: a new widget's card is a lighter grey than the others, and its description is readable again (it was
  light grey on near-white in the dark theme).

## [1.3.0]

### Added

- **Step counter widget**: today's steps from Health Connect on your home screen, with up to two more of distance,
  calories burned, floors climbed and active minutes, each in a colour you pick and with its own daily goal. 2×2 is
  round (one ring, or a ring each for two), 4×2 adds a tile per item, 4×1 is tiles side by side. Past a goal the ring
  keeps going as a lighter second lap and the tiles show how far over you are ("127%"). Set it up on the new Step
  counter page.
- **Widgets**: one home tile for Toolkit's widgets (the YouTube Music player and the step counter), each with a live
  preview. It replaces the Music widget tile.

### Changed

- YouTube Music widget: **repeat** in place of dislike: off → the whole queue → this song, like the player's own
  button, lit while on. The progress bar is a plain line now (it can't be dragged, so the wave suggested something it
  couldn't do), and a long song name stays on one line so "YouTube Music" under it isn't cut off.
- Settings › Permissions lists Health Connect on phones that have it.

## [1.2.0]

### Added

- **Settings › Permissions**: everything Toolkit can be allowed to do, what each is for, and where it stands:
  **Allowed**, **Not allowed yet**, or **Turned off** (allowed once, then taken back). Notifications, accessibility
  (the link cleaner's clean as you copy), notification access (the music widget) and installing apps (updates), plus
  the ones Android gives at install. Tap one to allow it or change it in Android's settings. The Settings row sums it
  up ("4 allowed · 1 not yet"). It's the same page my other apps will use.

## [1.1.2]

### Changed

- Music widget: the time now counts every second, and the progress bar moves every second instead of every five. On
  two rows the wave in the bar travels as the song plays. Times are written 00:05 · 02:34, Android's own clock style
  that home screens count by themselves. It still stops when the screen is off, and only runs while a widget is placed.
- Music widget buttons ripple when pressed and buzz like the rest of Toolkit: a firmer buzz to play, a softer one to
  pause, a light click to skip, a confirming one for like.

## [1.1.1]

### Changed

- Music widget at 5×1: no like and dislike buttons any more, so the song, the artist and the progress bar with its
  times have room. Like and dislike stay on the two-row sizes (4×2 and bigger).

## [1.1.0]

### Added

- **Music widget**: a home screen player for YouTube Music, in Toolkit's Material 3 Expressive look. It shows the album
  art, the song and the artist, a progress bar, and play/pause, previous and next; tap the art to open YouTube Music.
  Resize it from 2×1 to 5×2 and it changes layout to fit: the bigger sizes add the times and, if YouTube Music offers
  them, like and dislike buttons. While a song plays it takes its colours from the album art; with nothing playing it
  follows Toolkit's theme. Find it under **Music widget** on the home screen, which asks once for notification access
  (Android shows music controls only to apps that have it), shows a live preview and has **Add to home screen**.
  Toolkit reads nothing but the music player's controls, and nothing leaves your phone. It can also follow whichever
  app is playing instead of YouTube Music.

## [1.0.0] - 2026-12-26

Toolkit 1.0: the first two tools are finished and polished.

- **Link cleaner**: strips trackers from links you copy, share or open, with your own rules, a weekly rules update,
  "Remove every parameter", a recap of what was removed, and the optional Community recap.
- **Video splitter**: cut a video at markers, into equal parts or by size, saved to Movies › VideoSplits or a folder
  you choose, with Share all and delete.

### Changed

- Updates now come from **stable** releases unless you pick another channel in Settings › Updates. Before 1.0 Toolkit
  followed betas by default; if you chose Beta yourself, you stay on it.

## [0.11.1] - 2026-12-24

### Fixed

- Video splitter: typing a marker's time, a part length or a size no longer hides the box behind the keyboard. The
  page moves up above the keyboard, and the Split button steps aside while you type.

## [0.11.0] - 2026-12-24

### Added

- **Share all and delete** in the Video splitter: share every part, and Toolkit deletes them a while later so they
  don't fill your phone. Choose 5 minutes, 1 hour, 1 day or 1 week in Settings › Video splitter › After sharing
  (1 day to start). The countdown starts only once you pick an app; back out of the share sheet and nothing is
  deleted. Each part shows when it goes, and **Keep them** cancels it.
- **Split by size** in the Video splitter, beside Markers and Equal parts: every part stays under a size you type in
  MB or GB, or pick 10, 16, 25, 50, 100 or 500 MB, handy for apps and mail with a file limit. Toolkit measures the
  video itself, so a busy scene gets a shorter part.
- Toolkit now also appears in **Open with** for videos, and takes the first video when you share several, so you
  can send a video to the Video splitter from more apps.

### Fixed

- Video splitter: flags on the timeline no longer change size when you tap a different one; the selected flag is
  ringed in white instead.
- Video splitter: a tall (portrait) video no longer pushes the timeline and the marker controls under the Split
  button. The player takes at most about a third of the screen, and Split sits on its own bar.

## [0.10.1] - 2026-12-24

### Fixed

- A new tool's highlighted tile on the home screen is readable again. With colours from your wallpaper its background
  could turn light while its name stayed light, so the text all but disappeared. It now uses dark text on a light
  highlight, like the settings tiles.

## [0.10.0] - 2026-12-24

### Added

- **Video splitter**, Toolkit's second tool. Pick a video and split it two ways:
  - **Markers**: play the video and drop a flag wherever a part should end. Tap a flag to move it a second at a time
    with − and +, or type its time (1:35, or 95). Pinch the timeline to zoom in. Undo takes back the last change.
  - **Equal parts**: type a length in seconds or minutes, or pick 10 s, 15 s, 30 s, 1 min, 2 min, 5 min or 10 min.
    A short last part can be added to the one before.
- Parts are saved to Movies › VideoSplits, or to Movies, or a folder you pick, optionally in a folder for each video.
  They're named after the video: Hike to the lake-1, -01 or -001, with a dash, underscore or space.
- **Exact cuts** (on by default) start each part on the very frame you marked. Off, parts start at the keyframe just
  before your mark: much faster and with no change in quality.
- Splitting keeps going when you leave the app, with a progress ring to two decimals that you can feel fill, and a
  firmer buzz as each part is saved. Share or play each part, share them all, or open their folder.
- "Split video" in the Share menu sends a video straight to the splitter.

Everything happens on your phone; videos are never uploaded.

## [0.9.0] - 2026-12-23

### Removed

- The Vibration switch in Look and feel. Buttons and switches always give their buzz now, unless touch feedback is off in your
  phone's own settings.

## [0.8.0] - 2026-12-23

### Changed

- **Settings is one short page** of sections instead of a long list, in the same order in all my apps: Look and feel first, then
  Link cleaner, and Updates and About last. Nothing was removed.
- Link cleaner's own settings are five short pages: What gets removed, Change links, Rules, History and recap, and When
  a link is cleaned.

## [0.7.0] - 2026-12-22

### Added

- A winter theme: snow falls slowly in front of the pages and settles in a drift of its own on top of every card,
  chip and button. It's on by itself from December to February; Settings → Appearance → Winter turns it off or on.

### Changed

- A floating dock at the bottom, the same in all my apps: Tools · Settings, with Tools always on the left and Settings
  always on the right. Settings moved there from the top bar.
- What's new after an update is short: each change in a few words, newest first; All the notes shows them in full.

## [0.6.0] - 2026-12-15

### Changed

- **Material 3 expressive everywhere**: single choices (Theme and the recap periods) are connected button groups: separate
  buttons, the chosen one filled and fully round, corners that morph with a little bounce. Pages and other moving
  parts animate on Material 3 expressive springs, and colours fade without bouncing.
- **Predictive back, Material 3 expressive style**: swiping back from a page shrinks it, rounds its corners and leans
  it with your finger, with the page you're going back to already showing behind it. Let go and it finishes from
  there; change your mind and it springs back.
- **Stronger vibration**: every kind of haptic now plays at full strength; taps are a light click rather than a
  faint tick.

## [0.5.0] - 2026-12-15

### Added

- Vibration: every button, switch, tab and list row now buzzes, and each kind of action has its own feel: a light
  tick for a tap, a softer one for picking from a list, a click for switching on and a low tick for switching off,
  a double click when something worked, a rising buzz before something you can't undo, and a double thud when
  something failed or was deleted. A cleaned link that's copied clicks twice and "nothing to clean" thuds (also from
  the Quick Settings tile, share and the text menu); Clear history warns first. Settings → Feel → Vibration turns it
  off (it also follows the phone's own touch feedback setting).

## [0.4.1] - 2026-12-13

### Changed

- The list of my other apps on the About page shows straight away, even offline on a new install. It now comes from
  the same shared library as the rest of the look.

## [0.4.0] - 2026-12-13

### Changed
- **Settings look like Gmail's**: every setting is its own rounded tile, grouped under small headings, the same in
  all my apps. Theme buttons are now in the order Light, Dark, System.
- New features stand out in the theme's own colour (your wallpaper's, with "Colours from wallpaper" on) with a
  NEW badge, until you've tried them. "Remove every parameter" is the first.
- **Filled icons** with rounded corners everywhere, instead of outlines, the same in all my apps.
- Under the hood: the look all my apps share (theme, settings tiles, About page, icons) now comes from one shared
  library, app-common, so they stay alike.

## [0.3.0] - 2026-12-13

### Added
- **Community recap**: see which sites and trackers people using Toolkit clean most, by month, quarter or year
  (Your recap › Community recap). To add your own counts, turn on "Add to the community recap" in Link cleaner
  settings: it shows exactly what would be sent first. Once a month Toolkit sends only links per site, trackers
  removed per name and the totals, with a random ID made new each month. Never links, never anything about you.
  A site or tracker only appears once 20 or more people's reports include it, so the lists fill in as people join.

## [0.2.1] - 2026-12-13

### Changed
- **Remove every parameter** now also trims Amazon, Best Buy and Walmart product links to the product ID
  (`amazon.ca/dp/B0CHX1W1XY`), and keeps what a few more sites need (Webtoons episodes, Xiaohongshu, Apple Weather
  alerts, Reddit media, Lenovo bundles). Both ideas come from link-cleaner-js, the engine behind linkcleaner.app.
- Compared side by side on 17 real links, Toolkit's strict mode matched linkcleaner.app on 12 and kept what the
  page needed on 4 more (Zoom passcode, Google Sheets tab, hotel dates, product variant).

## [0.2.0] - 2026-12-13

### Added
- **Remove every parameter** (Link cleaner settings, off by default): works like linkcleaner.app, taking out every
  part of a link after the `?` except what the page needs, such as which video, which search, product variants,
  dates and meeting passwords. It catches trackers no list knows yet.
- If a link breaks with it on, **"Link broken? Keep parameters on example.com"** on the result card keeps that
  site's parameters from then on and copies the link again. The list is under Your own rules.

### Fixed
- More trackers removed in the usual mode too: TikTok `web_id`, Google Docs `usp`, CBC `cmp` and others.

## [0.1.2] - 2026-12-13

### Fixed
- **Removes many more trackers.** Links from ads (Instagram, Facebook, TikTok) kept trackers the ClearURLs list
  doesn't know, such as `nbt`, `nb_placement`, `wm_source`, `campaign_id` and `ad_id`. Toolkit now has its own list
  of about 90 ad, email and analytics tracker names on top of ClearURLs, used on every site.

## [0.1.1] - 2026-12-12

### Changed
- **Clean as you copy no longer flickers.** Toolkit used to open an invisible screen for a split second after each
  copy, which looked like a glitch. It now cleans from a 1-pixel window that never leaves the app you're in: no
  screen switch, nothing in Recents. (If a phone won't allow that, it falls back to the old way.)

## [0.1.0] - 2026-12-11

The first version of Toolkit, with its first tool: the link cleaner.

### Added
- **Link cleaner**: removes trackers from links (utm_ tags, fbclid, gclid, YouTube and Instagram share IDs,
  affiliate tags and more, using the ClearURLs list of about 200 sites), so what you paste is clean.
- **Clean as you copy**: turn on Toolkit in Accessibility settings and links are cleaned the moment you copy them,
  with a short "Link cleaned" pop-up.
- Also from a **Quick Settings tile**, **"Clean link"** in the menu when you select text, the **Share** menu, and
  when you open Toolkit.
- Unwraps redirect links (Google, Facebook…) and can **expand short links** (bit.ly and others; off by default).
- **Change links**: FxBluesky and FxTwitter for previews in chat apps, short youtu.be links, Shorts as normal
  videos, YouTube Music to YouTube, readable letters (%C3%A9 to é) and your own Amazon tag. All off by default.
- **Your own rules**: extra parameters to remove and sites to leave alone.
- **History**: keep everything, the last 50 or 100 links, or the past week, 14, 30 or 90 days, or nothing.
- **Your recap**: links cleaned by week, month, quarter or year, links per day, top sites, top trackers compared
  with the period before, and the **kinds of trackers** (campaign tags, share IDs, ad click IDs, affiliate tags,
  email tracking, analytics), each with its own page.
- Home screen with every tool in a **grid or a list**, grouped or A to Z, with search.
- Light and dark themes, colours from your wallpaper, Material expressive; updates from GitHub; About with my other
  apps.

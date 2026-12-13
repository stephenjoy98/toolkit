# Contributing

Thanks for helping. A few house rules keep Toolkit consistent with the owner's other apps.

- **Design first.** For a new or changed screen, open an issue with a sketch or mockup before writing code.
- **Material 3, Material icons.** No emoji in the interface. Icons are vector drawables made from the Round set (filled, rounded corners)
  of `@material-design-icons/svg`, kept in [app-common](https://github.com/stephenjoy98/app-common) with its
  `tools/make_icons.py`. Shared look (theme, settings tiles, About parts) is changed there too, not copied here. Icon buttons get a tooltip (`TipIconButton`), every
  dialog is wide (`WideAlertDialog`).
- **Private by default.** Nothing leaves the phone unless the user turns it on, and the app says exactly what.
- **Versions.** The version lives only in `gradle.properties` (`appVersion`, SemVer). Every user-visible change
  bumps it and adds a `## [x.y.z]` entry to CHANGELOG.md, written for users; the build fails without one. Major =
  breaks saved data or settings, minor = features, patch = fixes. Keep README.md, the About page's `FEATURES`
  list and THIRD_PARTY_NOTICES.md in step.
- **Comments.** Explain why, and anything Android makes surprising (see the comments in `links/CleanActivity.kt`).
  Public classes and functions get a KDoc line.
- **Checks.** `./gradlew assembleDebug testDebugUnitTest` before a pull request; for the server,
  `npm run check && npm test` in `server/`. CI also runs an emulator smoke test; update `tools/emulator-smoke.sh`
  when you rename something it taps.

How the code is laid out: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

By contributing you agree that your work is licensed under GPL-3.0-or-later.

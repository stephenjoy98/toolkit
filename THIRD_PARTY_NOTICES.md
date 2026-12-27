# Third-party notices

Toolkit is licensed under GPL-3.0-or-later (see LICENSE and NOTICE). It includes or links the following.

| Component | Licence | Use |
| --- | --- | --- |
| [app-common](https://github.com/stephenjoy98/app-common) (the owner's shared theme, settings tiles, About parts, apps list, haptics engine and icons; a git submodule) | GPL-3.0-or-later | Shared look of every app by @stephenjoy98 |
| [multihaptic](https://github.com/xfqwdsj/multihaptic) 0.2.2 (core, dsl-utilities, platform-dsl), via app-common | MIT | Vibration patterns (composed primitives with waveform fallbacks) |
| [ClearURLs rules](https://github.com/ClearURLs/Rules) (`data.min.json`) | LGPL-3.0 | The list of tracking parameters and redirects per site, bundled as `assets/links/clearurls.json` and refreshed weekly |
| [link-cleaner-js](https://github.com/corbindavenport/link-cleaner-js) (Corbin Davenport, the engine of linkcleaner.app) | MIT | Ideas and site rules adapted for "Remove every parameter": product-link shortening and per-site parameters to keep (`KeepParams`, `ProductPaths`) |
| AndroidX: Core, Activity, Lifecycle, WorkManager, Compose (UI, Foundation, Material 3) | Apache-2.0 | App framework and interface |
| Kotlin standard library, kotlinx.coroutines | Apache-2.0 | Language runtime |
| [AndroidX Media3](https://github.com/androidx/media) 1.11.2 (ExoPlayer, Transformer, Effect, Muxer, and their Guava dependency) | Apache-2.0 | Video splitter: playing the video while you place markers, and exact cuts |
| [AndroidX Media](https://developer.android.com/jetpack/androidx/releases/media) 1.7.0 (`MediaControllerCompat`) | Apache-2.0 | YouTube Music widget: reading and setting the player's repeat mode |
| [AndroidX Health Connect client](https://developer.android.com/jetpack/androidx/releases/health-connect) 1.1.0 | Apache-2.0 | Step counter widget: reading today's totals from Health Connect |
| [JoyPixels](https://www.joypixels.com) emoji artwork (Canadian flag, from the `emoji-assets` package) | [JoyPixels Free License](https://www.joypixels.com/licenses/free) | Flag on the About page |
| [Material Symbols / Material Icons](https://github.com/google/material-design-icons) via `@material-design-icons/svg` | Apache-2.0 | Icons (converted to vector drawables), including the launcher icon |

Tests only (not in the app): JUnit 4 (EPL-1.0), org.json (Public Domain).

Community recap server (`server/`, not in the app): Cloudflare Wrangler and workers-types (Apache-2.0 / MIT),
TypeScript (Apache-2.0).

The idea and option names of the link cleaner follow [linkcleaner.app](https://linkcleaner.app/). Its rules come
from link-cleaner-js (MIT), adapted in Kotlin as noted above.

The Apache License 2.0 is available at <https://www.apache.org/licenses/LICENSE-2.0>.

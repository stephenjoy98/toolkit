package io.github.stephenjoy98.toolkit.ui

import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.changelog.ReleaseNotes
import io.github.stephenjoy98.common.haptics.*
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.toolkit.BuildConfig
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.links.CommunityRecap
import io.github.stephenjoy98.common.changelog.Changelog
import io.github.stephenjoy98.common.changelog.Release
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import io.github.stephenjoy98.common.apps.*
import io.github.stephenjoy98.common.about.*

/**
 * Everything Toolkit currently does, most important first (About shows the first three, the rest are on the
 * Features page). Keep this in step with every release (see CLAUDE.md).
 */
private val FEATURES = listOf(
    R.drawable.ic_cleaning_services to "Link cleaner: removes trackers from links as you copy them (utm_ tags, fbclid, share IDs, affiliate tags), so what you paste is clean",
    R.drawable.ic_content_cut to "Video splitter: split a video at markers you place on its timeline, or into equal parts of any length, on the phone",
    R.drawable.ic_add_photo_alternate to "Picture picker for your other apps: take a photo, find one on Google Photos or choose from your gallery, fit it in a frame, and the app gets only that, without its location",
    R.drawable.ic_lock to "Permissions page: what Toolkit is allowed to do, what for, and what you turned off",
    R.drawable.ic_directions_walk to "Step counter widget: steps, distance, calories, floors or active minutes from Health Connect, up to three at once, each in your colour, with rings that keep going past the goal",
    R.drawable.ic_library_music to "YouTube Music widget: a home screen player with like and repeat, resizable from 2×1 to 5×2, coloured from the album art",
    R.drawable.ic_insights to "Your recap of links cleaned by week, month, quarter or year: top sites, top trackers and the kinds of trackers",
    R.drawable.ic_link_off to "Unwraps redirect links (Google, Facebook…) and can expand short links",
    R.drawable.ic_rule to "Optional strict mode that removes every parameter a page doesn't need, like linkcleaner.app",
    R.drawable.ic_smart_display to "Optional link changes: FxTwitter and FxBluesky previews, short YouTube links, Shorts as normal videos, YouTube Music to YouTube, readable letters, your own Amazon tag",
    R.drawable.ic_content_paste to "Clean links from a Quick Settings tile, the Share menu, or \"Clean link\" when you select text",
    R.drawable.ic_language to "Localization: dates written your way, the same in all my apps if you like",
    R.drawable.ic_history to "History of cleaned links, kept as long as you choose, and your own rules",
    R.drawable.ic_storage to "Split by size: every part under 10 MB, 25 MB or any size you type, measured from the video itself",
    R.drawable.ic_auto_delete to "Share all and delete: shares the parts, then deletes them after 5 minutes, an hour, a day or a week; keep them any time",
    R.drawable.ic_share to "Send a video to Toolkit from any app with Split video in the Share menu or Open with",
    R.drawable.ic_folder to "Parts saved to Movies › VideoSplits or a folder you pick, named VideoName-1, -01 or -001, with exact cuts or fast keyframe cuts",
    R.drawable.ic_grid_view to "Every tool in a grid or a list, grouped or A to Z, with search",
    R.drawable.ic_touch_app to "A different vibration for each kind of action: tap, choose, switch, done, warning, failed, finished",
    R.drawable.ic_palette to "Light and dark themes, colours from your wallpaper, and Material expressive",
    R.drawable.ic_open_in_new to "Lists my other apps: open the ones you have, read about and install the others",
    R.drawable.ic_system_update to "Updates itself from GitHub releases: stable, new features only, or beta, by hand or automatically",
    R.drawable.ic_ac_unit to "A winter theme from December to February: snow follows the phone's tilt and piles up on the cards",
) + if (CommunityRecap.available) {
    // Listed only in builds with a community recap server (gradle property communityUrl).
    listOf(R.drawable.ic_groups to "An opt-in community recap from anonymous counts, with you compared to everyone")
} else emptyList()

@Composable
fun AboutScreen(onBack: () -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    fun browse(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    PageScaffold("About", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Icon at the side, as in every app by @stephenjoy98 (see CLAUDE.md, "About page").
            Row(verticalAlignment = Alignment.CenterVertically) {
                // painterResource can't draw adaptive icons, so the launcher icon's two layers are drawn here.
                androidx.compose.foundation.layout.Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                        .then(Modifier.background(androidx.compose.ui.res.colorResource(R.color.icon_background))),
                ) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(64.dp))
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text("Toolkit", style = MaterialTheme.typography.headlineSmall)
                    val channel = when (BuildConfig.CHANNEL) {
                        "beta" -> " · beta ${BuildConfig.BUILD_NUMBER}"
                        "dev" -> " · development build"
                        else -> ""
                    }
                    Text(
                        "Version ${BuildConfig.VERSION_NAME}$channel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                "Toolkit is a growing set of small, private tools for your phone: a link cleaner that takes the " +
                    "trackers out of links before you share them, and a video splitter.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FeaturesCard(FEATURES, onSeeAll = { open(Page.Features) })

            // Links: icon, title, grey line; GitHub, Changelog, the app's own links, Licence. Same in every app.
            AboutCard(padding = 0.dp) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    LinkRow(R.drawable.ic_code, "GitHub", "@$GITHUB_USER") { browse(GITHUB_PROFILE) }
                    LinkRow(R.drawable.ic_history, "Changelog", "Everything that changed, version by version") { open(Page.Changelog) }
                    LinkRow(R.drawable.ic_code, "Source code", "github.com/$GITHUB_USER/toolkit") {
                        browse("https://github.com/$GITHUB_USER/toolkit")
                    }
                    LinkRow(R.drawable.ic_rule, "ClearURLs rules", "The tracker list the link cleaner uses") {
                        browse("https://github.com/ClearURLs/Rules")
                    }
                    LinkRow(R.drawable.ic_description, "Licence", "GNU GPL 3.0 or later") {
                        browse("https://github.com/$GITHUB_USER/toolkit/blob/main/LICENSE")
                    }
                }
            }

            AboutCard {
                Text("Open source", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Toolkit is free software under the GNU GPL 3.0 or later. The link cleaner uses the ClearURLs rule " +
                        "list (LGPL 3.0). Every file is commented for the next developer: see the repository's docs folder.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            CreditsCard("Open-source libraries", LIBRARIES) { browse(it) }

            AppsSection(Modifier.fillMaxWidth())
            // Privacy line, then the credit: the same order and look in every app.
            Text(
                "Your links and videos are handled on your phone and never leave it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            MadeWith(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)) { browse(GITHUB_PROFILE) }
        }
    }
}


/** Everything Toolkit is built with or draws on, with its licence (see THIRD_PARTY_NOTICES.md). */
private val LIBRARIES = listOf(
    Credit("app-common (shared look of @stephenjoy98's apps)", "GNU GPL 3.0 or later", "https://github.com/stephenjoy98/app-common"),
    Credit("Jetpack Compose, Material 3 and AndroidX (incl. WorkManager)", "Apache License 2.0", "https://developer.android.com/jetpack/androidx"),
    Credit("Kotlin and kotlinx.coroutines", "Apache License 2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
    Credit("AndroidX Media3 (ExoPlayer, Transformer) and Guava", "Apache License 2.0", "https://github.com/androidx/media"),
    Credit("AndroidX Media (media session compat)", "Apache License 2.0", "https://developer.android.com/jetpack/androidx/releases/media"),
    Credit("AndroidX Health Connect client", "Apache License 2.0", "https://developer.android.com/jetpack/androidx/releases/health-connect"),
    Credit("ClearURLs rules (tracker list)", "GNU LGPL 3.0", "https://github.com/ClearURLs/Rules"),
    Credit("link-cleaner-js (linkcleaner.app's rules, adapted)", "MIT License", "https://github.com/corbindavenport/link-cleaner-js"),
    Credit("Material icons", "Apache License 2.0", "https://github.com/google/material-design-icons"),
    Credit("JoyPixels emoji artwork (flag)", "JoyPixels Free License, with attribution", "https://www.joypixels.com/licenses"),
)

/** Every feature on its own page (opened from "See all" on About), so the About page itself never shifts. */
@Composable
fun FeaturesScreen(onBack: () -> Unit) {
    PageScaffold("What it does", onBack) { padding ->
        LazyColumn(
            contentPadding = padding,
            modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp),
        ) {
            item {
                Text(
                    "${FEATURES.size} features",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            items(FEATURES) { (icon, text) -> FeatureRow(icon, text) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val releases = remember { Changelog.load(context) }
    PageScaffold("Changelog", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
        ) {
            releases.forEach { ReleaseNotes(it) }
            Spacer(Modifier.height(24.dp))
        }
    }
}


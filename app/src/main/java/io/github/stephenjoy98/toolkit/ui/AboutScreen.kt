package io.github.stephenjoy98.toolkit.ui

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
import io.github.stephenjoy98.toolkit.apps.AppsSection
import io.github.stephenjoy98.toolkit.data.Changelog
import io.github.stephenjoy98.toolkit.data.Release
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Everything Toolkit currently does, most important first (About shows the first three, the rest are on the
 * Features page). Keep this in step with every release (see CLAUDE.md).
 */
private val FEATURES = listOf(
    R.drawable.ic_cleaning_services to "Link cleaner: removes trackers from links as you copy them (utm_ tags, fbclid, share IDs, affiliate tags), so what you paste is clean",
    R.drawable.ic_insights to "Your recap of links cleaned by week, month, quarter or year: top sites, top trackers and the kinds of trackers",
    R.drawable.ic_link_off to "Unwraps redirect links (Google, Facebook…) and can expand short links",
    R.drawable.ic_rule to "Optional strict mode that removes every parameter a page doesn't need, like linkcleaner.app",
    R.drawable.ic_smart_display to "Optional link changes: FxTwitter and FxBluesky previews, short YouTube links, Shorts as normal videos, YouTube Music to YouTube, readable letters, your own Amazon tag",
    R.drawable.ic_content_paste to "Clean links from a Quick Settings tile, the Share menu, or \"Clean link\" when you select text",
    R.drawable.ic_history to "History of cleaned links, kept as long as you choose, and your own rules",
    R.drawable.ic_grid_view to "Every tool in a grid or a list, grouped or A to Z, with search",
    R.drawable.ic_palette to "Light and dark themes, colours from your wallpaper, and Material expressive",
    R.drawable.ic_open_in_new to "Lists my other apps: open the ones you have, read about and install the others",
    R.drawable.ic_system_update to "Updates itself from GitHub releases: stable, new features only, or beta, by hand or automatically",
) + if (CommunityRecap.available) {
    // Listed only in builds with a community recap server (gradle property communityUrl).
    listOf(R.drawable.ic_groups to "An opt-in community recap from anonymous counts, with you compared to everyone")
} else emptyList()

private fun Release.dateLabel(): String? =
    date?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault(it) }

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
                "Toolkit is a growing set of small, private tools for your phone. It starts with a link cleaner " +
                    "that takes the trackers out of links before you share them.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FeaturesCard(onSeeAll = { open(Page.Features) })

            // Links: icon, title, grey line; GitHub, Changelog, the app's own links, Licence. Same in every app.
            Card(padding = 0.dp) {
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

            Card {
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
                "Your links are cleaned on your phone and never leave it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            MadeWith(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp)) { browse(GITHUB_PROFILE) }
        }
    }
}

private const val GITHUB_USER = "stephenjoy98"
private const val GITHUB_PROFILE = "https://github.com/$GITHUB_USER"

/** "Made with ♥ by @stephenjoy98 / with the help of ✳ Claude by Anthropic / in 🇨🇦 Canada", as in heat-map. */
@Composable
private fun MadeWith(modifier: Modifier = Modifier, onProfile: () -> Unit) {
    val inline = mapOf(
        "heart" to inlineIcon { MaterialIcon(R.drawable.ic_favorite, null, Modifier.size(20.dp), Color(0xFFE53935)) },
        "claude" to inlineIcon { ClaudeMark(Modifier.size(20.dp)) },
        "canada" to inlineIcon { Image(painterResource(R.drawable.joy_flag_ca), null, Modifier.size(20.dp)) },
    )
    val accent = MaterialTheme.colorScheme.primary
    val text = buildAnnotatedString {
        append("Made with ")
        appendInlineContent("heart", "love")
        append(" by ")
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append("@$GITHUB_USER") }
        append("\nwith the help of ")
        appendInlineContent("claude", "Claude logo")
        append(" ")
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("Claude") }
        append(" by Anthropic\nin ")
        appendInlineContent("canada", "Canadian flag")
        append(" Canada")
    }
    Text(
        text,
        inlineContent = inline,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = modifier.clickable(onClick = onProfile),
    )
}

// Centred on the middle of the letters, so each picture sits level with the words around it.
private fun inlineIcon(content: @Composable () -> Unit) = InlineTextContent(
    Placeholder(width = 1.3.em, height = 1.3.em, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter),
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

/** A simplified drawing of Claude's spark mark (as in heat-map): tapered rays of uneven length in Claude's orange. */
@Composable
private fun ClaudeMark(modifier: Modifier = Modifier) {
    val orange = Color(0xFFD97757)
    val rays = floatArrayOf(1f, 0.78f, 0.92f, 0.7f, 1f, 0.82f, 0.9f, 0.74f, 0.96f, 0.8f, 0.88f, 0.72f)
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val max = size.minDimension / 2
        val base = max * 0.12f
        rays.forEachIndexed { i, len ->
            val a = (i * 2 * PI / rays.size - PI / 2).toFloat()
            val tip = Offset(c.x + cos(a) * max * len, c.y + sin(a) * max * len)
            val side = Offset(-sin(a) * base, cos(a) * base)
            drawPath(
                Path().apply {
                    moveTo(c.x + side.x, c.y + side.y)
                    lineTo(tip.x + side.x * 0.35f, tip.y + side.y * 0.35f)
                    lineTo(tip.x - side.x * 0.35f, tip.y - side.y * 0.35f)
                    lineTo(c.x - side.x, c.y - side.y)
                    close()
                },
                orange,
            )
        }
        drawCircle(orange, radius = base * 1.4f, center = c)
    }
}

@Composable
private fun Card(padding: androidx.compose.ui.unit.Dp = 20.dp, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(padding)) { content() }
    }
}

@Composable
private fun LinkRow(@DrawableRes icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MaterialIcon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private class Credit(val name: String, val licence: String, val url: String)

/** Everything Toolkit is built with or draws on, with its licence (see THIRD_PARTY_NOTICES.md). */
private val LIBRARIES = listOf(
    Credit("Jetpack Compose, Material 3 and AndroidX (incl. WorkManager)", "Apache License 2.0", "https://developer.android.com/jetpack/androidx"),
    Credit("Kotlin and kotlinx.coroutines", "Apache License 2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
    Credit("ClearURLs rules (tracker list)", "GNU LGPL 3.0", "https://github.com/ClearURLs/Rules"),
    Credit("link-cleaner-js (linkcleaner.app's rules, adapted)", "MIT License", "https://github.com/corbindavenport/link-cleaner-js"),
    Credit("Material icons", "Apache License 2.0", "https://github.com/google/material-design-icons"),
    Credit("JoyPixels emoji artwork (flag)", "JoyPixels Free License, with attribution", "https://www.joypixels.com/licenses"),
)

@Composable
private fun CreditsCard(title: String, credits: List<Credit>, open: (String) -> Unit) {
    Card(padding = 0.dp) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            for (c in credits) {
                Column(Modifier.fillMaxWidth().clickable { open(c.url) }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text(c.name, style = MaterialTheme.typography.bodyLarge)
                    Text(c.licence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FeatureRow(@DrawableRes icon: Int, text: String) {
    Row(Modifier.padding(vertical = 6.dp)) {
        MaterialIcon(icon, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 14.dp))
    }
}

/** "What it does": the first three features, then "See all", which slides up [FeaturesSheet]. Same in every app. */
@Composable
private fun FeaturesCard(onSeeAll: () -> Unit) {
    Card(padding = 0.dp) {
        Column(Modifier.padding(top = 20.dp)) {
            Text("What it does", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp)) {
                FEATURES.take(3).forEach { (icon, text) -> FeatureRow(icon, text) }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onSeeAll).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "See all ${FEATURES.size} features",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                MaterialIcon(R.drawable.ic_chevron_right, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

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

@Composable
private fun ReleaseNotes(release: Release) {
    Text(
        "Version ${release.version}" + (release.dateLabel()?.let { " · $it" } ?: ""),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
    )
    release.sections.forEach { section ->
        Text(section.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
        section.items.forEach { item ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("•", modifier = Modifier.padding(end = 10.dp))
                Text(item, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** "What's new" after an update, as a sheet sliding up from the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(releases: List<Release>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).verticalScroll(rememberScrollState())) {
            Text("What's new", style = MaterialTheme.typography.headlineSmall)
            releases.forEach { ReleaseNotes(it) }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)) { Text("Got it") }
        }
    }
}

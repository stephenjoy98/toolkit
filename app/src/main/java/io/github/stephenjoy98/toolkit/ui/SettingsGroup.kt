package io.github.stephenjoy98.toolkit.ui

// Gmail-style settings tiles (approved from a mockup, 2026-12-13). The same file is used in every app (Toolkit,
// Mycopi, heat-map): copy it verbatim and change only the package line. It needs LocalExpressive from the app's
// own Theme.kt and nothing else from the app.

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Collects the tiles of one [SettingsGroup]. The block runs while the group is composed, so it may read state and
 * skip tiles with plain `if`s; the group needs the whole list up front to know which tile is first and last.
 */
class SettingsGroupScope internal constructor() {
    internal class Tile(val highlight: Boolean, val content: @Composable () -> Unit)

    internal val tiles = mutableListOf<Tile>()

    /**
     * Adds one tile. [highlight] paints it in the theme's `primaryContainer` (the wallpaper's accent with
     * "Colours from wallpaper" on, a lighter grey with our neutral theme) to point out a new feature; pair it with
     * `SettingRow(new = true)` for the NEW badge.
     */
    fun tile(highlight: Boolean = false, content: @Composable () -> Unit) {
        tiles += Tile(highlight, content)
    }
}

/** True inside a highlighted tile, so rows pick text colours that read on `primaryContainer`. */
val LocalTileHighlighted = compositionLocalOf { false }

/**
 * One group of settings drawn the Gmail way: a small grey [title], then each row as its own tile with a 2 dp gap.
 * The group's first and last tiles get large outer corners and the ones between small corners, so the rows read as
 * one block without dividers. Tiles use `surfaceContainer` (white cards on the grey page in light themes).
 */
@Composable
fun SettingsGroup(title: String?, modifier: Modifier = Modifier, content: SettingsGroupScope.() -> Unit) {
    val scope = SettingsGroupScope().apply(content)
    if (scope.tiles.isEmpty()) return
    val outer = if (LocalExpressive.current) 24.dp else 16.dp
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            scope.tiles.forEachIndexed { i, tile ->
                val scheme = MaterialTheme.colorScheme
                Surface(
                    shape = tileShape(i, scope.tiles.size, outer),
                    color = if (tile.highlight) scheme.primaryContainer else scheme.surfaceContainer,
                    contentColor = if (tile.highlight) scheme.onPrimaryContainer else scheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CompositionLocalProvider(LocalTileHighlighted provides tile.highlight) { tile.content() }
                }
            }
        }
    }
}

/** Corners for tile [index] of [count]: [outer] where the group starts and ends, 4 dp between tiles. */
fun tileShape(index: Int, count: Int, outer: Dp): RoundedCornerShape {
    val inner = 4.dp
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/** The "NEW" pill beside a new feature's title, in the theme's primary colour (follows the wallpaper). */
@Composable
fun NewBadge(modifier: Modifier = Modifier) {
    Text(
        "NEW",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

/** Grey text colour for subtitles, readable on normal and highlighted tiles. */
@Composable
fun tileSubtitleColor(): Color =
    if (LocalTileHighlighted.current) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
    else MaterialTheme.colorScheme.onSurfaceVariant

/**
 * A settings row for use inside a tile: icon, title (with a NEW badge when [new]), optional subtitle, and a switch
 * or a click. With [checked] the whole row toggles, so the switch never needs its own precise tap. [dot] shows a
 * red dot for something waiting (e.g. an update).
 */
@Composable
fun SettingRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String? = null,
    checked: Boolean? = null,
    enabled: Boolean = true,
    onChecked: (Boolean) -> Unit = {},
    onClick: (() -> Unit)? = null,
    dot: Boolean = false,
    new: Boolean = false,
) {
    val click: (() -> Unit)? = when {
        !enabled -> null
        checked != null -> ({ onChecked(!checked) })
        else -> onClick
    }
    val sub = tileSubtitleColor()
    Row(
        Modifier.fillMaxWidth().let { if (click != null) it.clickable(onClick = click) else it }
            .padding(horizontal = 16.dp, vertical = if (subtitle == null) 16.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = sub, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Color.Unspecified else sub,
                    modifier = Modifier.weight(1f, fill = false))
                if (new) NewBadge(Modifier.padding(start = 8.dp))
            }
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = sub)
        }
        if (dot) Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.error, CircleShape))
        if (checked != null) Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

/** The colour of the enclosing [TiledCard], which [TileGap] needs to round the tiles' inner corners. */
val LocalTileCardColor = compositionLocalOf { Color.Unspecified }

/**
 * For pages written as one block of rows rather than a list of tiles (heat-map's settings sections): a card with
 * the group's outer corners whose rows are split by [TileGap], so it looks exactly like a [SettingsGroup].
 */
@Composable
fun TiledCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val color = MaterialTheme.colorScheme.surfaceContainer
    Surface(
        shape = RoundedCornerShape(if (LocalExpressive.current) 24.dp else 16.dp),
        color = color,
        modifier = modifier.fillMaxWidth(),
    ) {
        CompositionLocalProvider(LocalTileCardColor provides color) { Column(content = content) }
    }
}

/**
 * The 2 dp break between two rows of a [TiledCard], in the page colour, with the 4 dp inner corners of the tiles
 * above and below drawn in. Drawing just outside its own 2 dp is fine: the card clips to its shape.
 */
@Composable
fun TileGap() {
    val page = MaterialTheme.colorScheme.background
    val card = LocalTileCardColor.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.surfaceContainer
    Spacer(
        Modifier.fillMaxWidth().height(2.dp).drawBehind {
            val r = 4.dp.toPx()
            val w = size.width
            val g = size.height
            drawRect(page)
            for ((left, centre) in listOf(0f to r, (w - r) to (w - r))) {
                drawRect(page, Offset(left, -r), Size(r, r))
                drawRect(page, Offset(left, g), Size(r, r))
                drawCircle(card, r, Offset(centre, -r))
                drawCircle(card, r, Offset(centre, g + r))
            }
        },
    )
}

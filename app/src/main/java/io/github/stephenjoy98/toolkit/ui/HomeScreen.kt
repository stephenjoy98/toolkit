package io.github.stephenjoy98.toolkit.ui

import io.github.stephenjoy98.common.settings.NewBadge
import io.github.stephenjoy98.common.ui.LocalDockInset
import io.github.stephenjoy98.common.haptics.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.data.HomeLayout
import io.github.stephenjoy98.toolkit.data.Prefs
import io.github.stephenjoy98.toolkit.tools.Tool
import io.github.stephenjoy98.toolkit.tools.ToolGroup
import io.github.stephenjoy98.toolkit.tools.Tools

/**
 * The home screen (mockups 20-22): a large "Toolkit" title, search, group chips, and every tool as a grid of
 * tiles or a list of rows. The view button in the top bar opens a menu: Grid, List, and "Group by kind".
 * Grouped: groups A to Z with their tools A to Z. Not grouped: one A-to-Z list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(open: (Page) -> Unit) {
    val layout by Prefs.homeLayout.collectAsStateWithLifecycle()
    val grouped by Prefs.homeGrouped.collectAsStateWithLifecycle()
    // Read so tiles recompose when a new tool has been tried and loses its NEW badge.
    val videoTried by io.github.stephenjoy98.toolkit.video.VideoSettings.tried.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var groupFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var viewMenu by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val groupsPresent = Tools.grouped(Tools.ALL).map { it.first }
    val shown = Tools.search(query).filter { groupFilter == null || it.group.name == groupFilter }
    // A single group chosen with the chips, or a search, reads best as one list without headings.
    val showHeadings = grouped && groupFilter == null && query.isBlank()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Toolkit") },
                actions = {
                    Box {
                        TipIconButton(
                            if (layout == HomeLayout.GRID) R.drawable.ic_view_list else R.drawable.ic_grid_view,
                            "View: grid or list",
                            { viewMenu = true },
                        )
                        DropdownMenu(viewMenu, onDismissRequest = { viewMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Grid") },
                                leadingIcon = { MaterialIcon(R.drawable.ic_grid_view, null) },
                                trailingIcon = { if (layout == HomeLayout.GRID) MaterialIcon(R.drawable.ic_check, null) },
                                onClick = tapped { Prefs.setHomeLayout(HomeLayout.GRID); viewMenu = false },
                            )
                            DropdownMenuItem(
                                text = { Text("List") },
                                leadingIcon = { MaterialIcon(R.drawable.ic_view_list, null) },
                                trailingIcon = { if (layout == HomeLayout.LIST) MaterialIcon(R.drawable.ic_check, null) },
                                onClick = tapped { Prefs.setHomeLayout(HomeLayout.LIST); viewMenu = false },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Group by kind") },
                                trailingIcon = { Checkbox(checked = grouped, onCheckedChange = null) },
                                onClick = tapped { Prefs.setHomeGrouped(!grouped) },
                            )
                        }
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        val columns = if (layout == HomeLayout.GRID) GridCells.Adaptive(88.dp) else GridCells.Fixed(1)
        LazyVerticalGrid(
            columns = columns,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp + LocalDockInset.current),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SearchField(query) { query = it }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(groupFilter == null, onClick = tapped(Haptic.SELECT) { groupFilter = null }, label = { Text("All") })
                        groupsPresent.forEach { g ->
                            FilterChip(groupFilter == g.name, onClick = tapped(Haptic.SELECT) { groupFilter = if (groupFilter == g.name) null else g.name }, label = { Text(g.label) })
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "No tools match \"$query\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
            val sections: List<Pair<ToolGroup?, List<Tool>>> =
                if (showHeadings) Tools.grouped(shown) else listOf(null to Tools.sorted(shown))
            sections.forEach { (group, tools) ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    val heading = group?.label ?: if (shown.isNotEmpty() && query.isBlank() && groupFilter == null) "All tools · A to Z" else null
                    if (heading != null) {
                        Text(heading, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                    }
                }
                items(tools, key = { it.id }) { tool ->
                    val new = videoTried.let { tool.isNew() }
                    if (layout == HomeLayout.GRID) ToolTile(tool, new) { open(tool.page) }
                    else ToolRow(tool, showGroup = !showHeadings, new) { open(tool.page) }
                }
            }
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text("Search tools") },
        leadingIcon = { MaterialIcon(R.drawable.ic_search, null) },
        trailingIcon = { if (value.isNotEmpty()) TipIconButton(R.drawable.ic_close, "Clear", { onChange("") }) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * A grid tile: icon on a rounded square, name underneath. A tool that's [new] to this person is highlighted in
 * primaryContainer with app-common's NEW badge (the settings tiles' rule), until they've used it.
 */
@Composable
private fun ToolTile(tool: Tool, new: Boolean, onClick: () -> Unit) {
    // Text on the highlight takes onPrimaryContainer, as app-common's settings tiles do: with colours from the
    // wallpaper the container can be light in the dark theme, and onSurface text vanished on it.
    val scheme = MaterialTheme.colorScheme
    Box {
    CompositionLocalProvider(LocalContentColor provides if (new) scheme.onPrimaryContainer else scheme.onSurface) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(if (new) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = tapped(onClick = onClick))
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) { MaterialIcon(tool.icon, null, tint = scheme.onSurface) }
        Spacer(Modifier.height(8.dp))
        Text(
            tool.name, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    }
    if (new) NewBadge(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp))
    }
}

/** A list row: icon, name, one-line summary, and the group on the right when there are no headings. */
@Composable
private fun ToolRow(tool: Tool, showGroup: Boolean, new: Boolean, onClick: () -> Unit) {
    // See ToolTile: text on the highlight takes onPrimaryContainer, grey lines the same at 80%.
    val scheme = MaterialTheme.colorScheme
    val quiet = if (new) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant
    CompositionLocalProvider(LocalContentColor provides if (new) scheme.onPrimaryContainer else scheme.onSurface) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (new) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = tapped(onClick = onClick)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) { MaterialIcon(tool.icon, null, tint = scheme.onSurface) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(tool.name, style = MaterialTheme.typography.bodyLarge)
            Text(tool.summary, style = MaterialTheme.typography.bodyMedium, color = quiet,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (new) NewBadge(Modifier.padding(end = if (showGroup) 8.dp else 0.dp))
        if (showGroup) Text(tool.group.label, style = MaterialTheme.typography.bodySmall, color = quiet)
    }
    }
}

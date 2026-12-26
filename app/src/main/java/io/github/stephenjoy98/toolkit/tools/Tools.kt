package io.github.stephenjoy98.toolkit.tools

import androidx.annotation.DrawableRes
import io.github.stephenjoy98.toolkit.R
import io.github.stephenjoy98.toolkit.ui.Page

/** The groups on the home screen (the filter chips). Shown in alphabetical order, like the tools in them. */
enum class ToolGroup(val label: String) {
    CONVERT("Convert"),
    LIGHT("Light"),
    LINKS("Links"),
    MEASURE("Measure"),
    MUSIC("Music"),
    SENSORS("Sensors"),
    TIME("Time"),
    VIDEO("Video"),
}

/** One tool on the home screen. [page] is what opens when it's tapped. */
data class Tool(
    val id: String,
    val name: String,
    val group: ToolGroup,
    @DrawableRes val icon: Int,
    /** One line under the name in list view. */
    val summary: String,
    val page: Page,
    /** Extra words that should find this tool in search, besides its name, summary and group. */
    val keywords: List<String> = emptyList(),
    /** True while the tool is new to this person: its tile is highlighted with a NEW badge until they've used it. */
    val isNew: () -> Boolean = { false },
)

/**
 * Every tool in the app. To add one: create its screen, add a [Page] for it in ui/MainActivity.kt, and add a
 * [Tool] here. Order doesn't matter: the home screen sorts tools (and groups) alphabetically by name.
 */
object Tools {
    val ALL: List<Tool> = listOf(
        Tool(
            id = "link_cleaner",
            name = "Link cleaner",
            group = ToolGroup.LINKS,
            icon = R.drawable.ic_cleaning_services,
            summary = "Removes trackers from copied links",
            page = Page.LinkCleaner,
            keywords = listOf("url", "clipboard", "utm", "tracking", "privacy", "clean"),
        ),
        Tool(
            id = "video_splitter",
            name = "Video splitter",
            group = ToolGroup.VIDEO,
            icon = R.drawable.ic_content_cut,
            summary = "Splits a video at markers or into equal parts",
            page = Page.VideoSplitter,
            keywords = listOf("cut", "trim", "split", "clip", "chunks", "parts", "movie", "segment"),
            isNew = { !io.github.stephenjoy98.toolkit.video.VideoSettings.tried.value },
        ),
        Tool(
            id = "music_widget",
            name = "Music widget",
            group = ToolGroup.MUSIC,
            icon = R.drawable.ic_library_music,
            summary = "A home screen player for YouTube Music",
            page = Page.MusicWidget,
            keywords = listOf("youtube", "music", "player", "widget", "song", "play", "pause", "skip", "home screen"),
            isNew = { !io.github.stephenjoy98.toolkit.music.MusicSettings.tried.value },
        ),
    )

    /** [tools] in alphabetical order by name, ignoring case and accents' effect on order as Android sorts them. */
    fun sorted(tools: List<Tool>): List<Tool> {
        val collator = java.text.Collator.getInstance()
        return tools.sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    /** Groups that have at least one of [tools], A to Z, each with its tools A to Z. */
    fun grouped(tools: List<Tool>): List<Pair<ToolGroup, List<Tool>>> {
        val collator = java.text.Collator.getInstance()
        return tools.groupBy { it.group }
            .toList()
            .sortedWith { a, b -> collator.compare(a.first.label, b.first.label) }
            .map { (group, list) -> group to sorted(list) }
    }

    /** Tools whose name, summary, group or keywords contain [query] (case-insensitive). */
    fun search(query: String, tools: List<Tool> = ALL): List<Tool> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return tools
        return tools.filter { t ->
            t.name.lowercase().contains(q) || t.summary.lowercase().contains(q) || t.group.label.lowercase().contains(q) ||
                t.keywords.any { it.contains(q) }
        }
    }
}

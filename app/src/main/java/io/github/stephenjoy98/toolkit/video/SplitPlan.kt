package io.github.stephenjoy98.toolkit.video

import kotlin.math.roundToLong

/**
 * The pure arithmetic of the Video splitter, kept free of Android so it can be unit-tested (SplitPlanTest): where the
 * cuts fall, what the parts are, how times are written and read, and what each part is called.
 *
 * Times are milliseconds throughout. A "cut" is a point inside the video where one part ends and the next starts;
 * n cuts make n + 1 parts.
 */
object SplitPlan {
    /** Parts shorter than this are never made: a marker this close to another (or to an end) is ignored. */
    const val MIN_PART_MS = 100L

    /**
     * Cuts every [chunkMs] through a video [durationMs] long. When [mergeShortLast] is on, a last part shorter than half
     * a chunk is joined to the one before it ("Short last part? Add it to the one before").
     */
    fun equalCuts(durationMs: Long, chunkMs: Long, mergeShortLast: Boolean): List<Long> {
        if (chunkMs <= 0 || durationMs <= chunkMs) return emptyList()
        val cuts = generateSequence(chunkMs) { it + chunkMs }.takeWhile { it < durationMs - MIN_PART_MS }.toMutableList()
        if (mergeShortLast && cuts.isNotEmpty() && durationMs - cuts.last() < chunkMs / 2) cuts.removeAt(cuts.lastIndex)
        return cuts
    }

    /** [cuts] sorted, inside the video, with any closer than [MIN_PART_MS] to each other or to an end dropped. */
    fun clean(cuts: List<Long>, durationMs: Long): List<Long> {
        val out = mutableListOf<Long>()
        for (c in cuts.sorted()) {
            if (c < MIN_PART_MS || c > durationMs - MIN_PART_MS) continue
            if (out.isNotEmpty() && c - out.last() < MIN_PART_MS) continue
            out += c
        }
        return out
    }

    /** The parts that [cuts] make in a video [durationMs] long: (start, end) pairs, end exclusive. */
    fun parts(cuts: List<Long>, durationMs: Long): List<Part> {
        val edges = listOf(0L) + clean(cuts, durationMs) + durationMs
        return edges.zipWithNext().mapIndexed { i, (a, b) -> Part(i + 1, a, b) }
    }

    /** One part to save: its 1-based [number] and where it starts and ends in the original. */
    data class Part(val number: Int, val startMs: Long, val endMs: Long) {
        val durationMs: Long get() = endMs - startMs
    }

    /**
     * "Six of 0:30, last one 0:10": the line under Equal parts. Groups equal lengths so a long list stays readable.
     */
    fun summary(parts: List<Part>): String {
        if (parts.isEmpty()) return ""
        if (parts.size == 1) return "1 part: the whole video"
        // Compared as shown (m:ss): a video that's really 20.01 s long still makes "2 parts of 0:10".
        val first = clock(parts.first().durationMs)
        val sameButLast = parts.dropLast(1).all { clock(it.durationMs) == first }
        val last = clock(parts.last().durationMs)
        return when {
            sameButLast && last == first -> "${parts.size} parts of $first"
            sameButLast -> "${parts.size} parts: ${count(parts.size - 1)} of $first, last one $last"
            else -> "${parts.size} parts"
        }
    }

    private fun count(n: Int) = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten").getOrElse(n) { n.toString() }

    /** A time as the timeline shows it: m:ss, or h:mm:ss from an hour up. */
    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0) + 500) / 1000
        val h = s / 3600
        return if (h > 0) "%d:%02d:%02d".format(h, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    /** A time with hundredths, for the marker's time box: 1:35.00. */
    fun precise(ms: Long): String {
        val cs = (ms.coerceAtLeast(0) + 5) / 10
        val s = cs / 100
        val h = s / 3600
        val head = if (h > 0) "%d:%02d:%02d".format(h, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        return "%s.%02d".format(head, cs % 100)
    }

    /**
     * Reads a typed time: "95" or "95.5" (seconds), "1:35", "1:35.25", "1:02:03". Commas count as decimal points.
     * Null if it isn't a time.
     */
    fun parse(text: String): Long? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return null
        val fields = t.split(':')
        if (fields.size > 3 || fields.any { it.isEmpty() }) return null
        val secs = fields.last().toDoubleOrNull() ?: return null
        if (secs < 0) return null
        var total = secs
        val whole = fields.dropLast(1).reversed()
        for ((i, f) in whole.withIndex()) {
            val n = f.toIntOrNull() ?: return null
            if (n < 0) return null
            if (fields.size > 1 && secs >= 60) return null
            total += n * (if (i == 0) 60.0 else 3600.0)
        }
        return (total * 1000).roundToLong()
    }
}

/** How parts are numbered (Settings › Video splitter › Part names). */
enum class Numbering(val label: String, val digits: Int) {
    PLAIN("VideoName-1", 1),
    TWO("VideoName-01", 2),
    THREE("VideoName-001", 3),
}

/** What goes between the video's name and the part's number. */
enum class Separator(val label: String, val text: String) {
    DASH("-  dash", "-"),
    UNDERSCORE("_  underscore", "_"),
    SPACE("space", " "),
}

/**
 * File names for parts: "Hike to the lake-01.mp4". Numbers are padded to [Numbering.digits], growing when there are
 * more parts than that many digits hold (100 parts with -01 become -001 … -100), so the files always sort in order.
 */
object PartNames {
    fun name(video: String, number: Int, total: Int, numbering: Numbering, separator: Separator): String {
        val digits = maxOf(numbering.digits, total.toString().length)
        return safe(video) + separator.text + number.toString().padStart(digits, '0') + ".mp4"
    }

    /** The original's name without its extension, with characters file systems refuse replaced; "Video" if empty. */
    fun base(displayName: String?): String {
        val n = displayName.orEmpty().substringBeforeLast('.', displayName.orEmpty()).trim()
        return safe(n).ifEmpty { "Video" }
    }

    /** Replaces the characters FAT and Android's storage refuse in names: \ / : * ? " < > | and control characters. */
    fun safe(s: String): String = s.map { if (it in "\\/:*?\"<>|" || it.code < 32) '_' else it }.joinToString("").trim()

    /** [name] with " (2)", " (3)"… before the extension until it isn't in [taken]: saving never replaces a file. */
    fun unique(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val stem = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var i = 2
        while (true) {
            val candidate = "$stem ($i)" + if (ext.isEmpty()) "" else ".$ext"
            if (candidate !in taken) return candidate
            i++
        }
    }
}

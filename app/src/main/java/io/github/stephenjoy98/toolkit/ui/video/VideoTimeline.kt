package io.github.stephenjoy98.toolkit.ui.video

import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.rememberNotches
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.stephenjoy98.toolkit.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** The marker colour: amber, readable on the dark page and on any video frame (approved mockup). */
val MarkerColor = Color(0xFFFFB74D)

/** Part colours for the bars under the timeline and the numbered circles in the parts list, in turn. */
val PartColors = listOf(
    Color(0xFF4FC3F7), Color(0xFF81C784), Color(0xFFFF8A65), Color(0xFFBA68C8), Color(0xFFFFD54F), Color(0xFF4DB6AC),
)

fun partColor(number: Int) = PartColors[(number - 1).mod(PartColors.size)]

/**
 * How far the timeline is zoomed in and which stretch it shows: [scale] 1 = the whole video across the width; [start]
 * is the visible window's start as a fraction of the video. Saved, so rotating the phone keeps the view.
 */
@Stable
class TimelineZoom(scale: Float = 1f, start: Float = 0f) {
    var scale by mutableFloatStateOf(scale)
    var start by mutableFloatStateOf(start)

    /** Zooms by [factor] around [focus] (0..1 across the view), staying inside the video and [max]. */
    fun zoom(factor: Float, focus: Float, max: Float) {
        val at = start + focus / scale
        scale = (scale * factor).coerceIn(1f, max.coerceAtLeast(1f))
        start = (at - focus / scale).coerceIn(0f, 1f - 1f / scale)
    }

    /** Moves the window by [dx] of the view's width. */
    fun pan(dx: Float) { start = (start - dx / scale).coerceIn(0f, 1f - 1f / scale) }
}

@Composable
fun rememberTimelineZoom(): TimelineZoom = rememberSaveable(
    saver = androidx.compose.runtime.saveable.listSaver(save = { listOf(it.scale, it.start) }, restore = { TimelineZoom(it[0], it[1]) }),
) { TimelineZoom() }

/**
 * The filmstrip timeline of the approved mockup (screens 3, 3b and 5): thumbnails, a flag on a line for each cut, a
 * coloured, numbered bar under each part, and the white playhead.
 *
 * Gestures, all on one surface:
 * - one finger tapping a flag selects it ([onSelect]); tapping elsewhere moves the playhead there ([onSeek]);
 * - one finger dragging moves the playhead, or the selected flag if the drag starts on it ([onMoveCut]);
 * - two fingers pinch to zoom in on a stretch, and pan along it.
 *
 * [interactive] off (Equal parts) keeps only the playhead taps: the flags there come from the length you typed.
 */
@Composable
fun VideoTimeline(
    durationMs: Long,
    cuts: List<Long>,
    frames: List<Bitmap?>,
    playheadMs: Long?,
    selected: Int?,
    zoom: TimelineZoom,
    onSeek: (Long) -> Unit,
    onSelect: (Int?) -> Unit,
    onMoveCut: (Int, Long) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    stripHeight: androidx.compose.ui.unit.Dp = 64.dp,
) {
    val images = remember(frames) { frames.map { it?.asImageBitmap() } }
    val flag = rememberVectorPainter(ImageVector.vectorResource(R.drawable.ic_flag))
    val text = rememberTextMeasurer()
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val cutsNow by rememberUpdatedState(cuts)
    val selectedNow by rememberUpdatedState(selected)
    val dur = durationMs.coerceAtLeast(1)
    // Haptics (app-common docs/HAPTICS.md): a soft tick every twentieth of the strip while scrubbing or moving a marker, a
    // knock at either end; a moved marker is picked up (GRAB) and let go (DROP).
    val notches = rememberNotches(20)
    val haptic = rememberHaptic()
    // Zoom far enough that about 5 seconds fill the width, so a marker can be put on the second.
    val maxScale = (dur / 5000f).coerceAtLeast(1f)

    Canvas(
        modifier.fillMaxWidth().height(stripHeight + 46.dp).pointerInput(dur, interactive) {
            val flagTop = 20.dp.toPx()
            val touch = 24.dp.toPx()
            fun timeAt(x: Float) = ((zoom.start + x / size.width / zoom.scale) * dur).toLong().coerceIn(0, dur)
            fun xOf(t: Long) = ((t.toFloat() / dur - zoom.start) * zoom.scale * size.width)
            fun cutNear(x: Float): Int? = cutsNow.indices.minByOrNull { abs(xOf(cutsNow[it]) - x) }?.takeIf { abs(xOf(cutsNow[it]) - x) < touch }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                val grabbed = if (interactive) selectedNow?.takeIf { s -> cutsNow.getOrNull(s)?.let { abs(xOf(it) - startX) < touch } == true } else null
                var moved = false
                var multi = false
                notches.reset()
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        multi = true
                        val z = event.calculateZoom()
                        val c = event.calculateCentroid(useCurrent = true)
                        val prev = event.calculateCentroid(useCurrent = false)
                        if (z != 1f) zoom.zoom(z, (c.x / size.width).coerceIn(0f, 1f), maxScale)
                        if (c.isSpecified && prev.isSpecified) zoom.pan((c.x - prev.x) / size.width)
                        event.changes.forEach { it.consume() }
                    } else if (!multi) {
                        val ch = pressed.first()
                        if (!moved && abs(ch.position.x - startX) > viewConfiguration.touchSlop) {
                            moved = true
                            if (grabbed != null) haptic(Haptic.GRAB)
                        }
                        if (moved && ch.positionChanged()) {
                            // Dragging past an edge while zoomed scrolls the window along.
                            if (zoom.scale > 1f) {
                                val edge = size.width * 0.06f
                                if (ch.position.x < edge) zoom.pan(0.01f) else if (ch.position.x > size.width - edge) zoom.pan(-0.01f)
                            }
                            val t = timeAt(ch.position.x)
                            notches.at(t.toFloat() / dur)
                            if (grabbed != null) onMoveCut(grabbed, t) else onSeek(t)
                            ch.consume()
                        }
                    }
                }
                if (moved && !multi && grabbed != null) haptic(Haptic.DROP)
                if (!moved && !multi) {
                    val near = if (interactive && down.position.y < flagTop + stripHeight.toPx()) cutNear(startX) else null
                    if (near != null) onSelect(if (near == selectedNow) null else near)
                    else { if (selectedNow != null) onSelect(null); onSeek(timeAt(startX)) }
                }
            }
        },
    ) {
        val flagTop = 20.dp.toPx()
        val h = stripHeight.toPx()
        val w = size.width
        fun xOf(t: Long) = ((t.toFloat() / dur - zoom.start) * zoom.scale * w)
        val radius = CornerRadius(14.dp.toPx())

        // Filmstrip, stretched across the zoomed width and clipped to a rounded strip.
        val strip = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, flagTop, w, flagTop + h, radius)) }
        clipPath(strip) {
            drawRect(track, Offset(0f, flagTop), Size(w, h))
            if (images.isNotEmpty()) {
                val each = w * zoom.scale / images.size
                images.forEachIndexed { i, img ->
                    val x = -zoom.start * zoom.scale * w + i * each
                    if (img != null && x + each > 0 && x < w) drawFrame(img, x, flagTop, each, h)
                }
            }
        }

        // Coloured bars and part numbers under the strip.
        val edges = listOf(0L) + cuts + dur
        for (i in 0 until edges.size - 1) {
            val a = xOf(edges[i]).coerceIn(0f, w)
            val b = xOf(edges[i + 1]).coerceIn(0f, w)
            if (b - a < 1f) continue
            drawRoundRect(partColor(i + 1), Offset(a + 1.dp.toPx(), flagTop + h + 6.dp.toPx()), Size((b - a - 2.dp.toPx()).coerceAtLeast(1f), 6.dp.toPx()), CornerRadius(3.dp.toPx()))
            if (b - a > 18.dp.toPx()) {
                val m = text.measure((i + 1).toString(), TextStyle(fontSize = 12.sp, color = label))
                drawText(m, topLeft = Offset((a + b) / 2 - m.size.width / 2f, flagTop + h + 15.dp.toPx()))
            }
        }

        // Flags: an amber line through the strip with a round flag on top. Every flag is the same size (the user saw them
        // jump when the selected one grew); the selected one is ringed in white inside that size.
        cuts.forEachIndexed { i, t ->
            val x = xOf(t)
            if (x < -20f || x > w + 20f) return@forEachIndexed
            val sel = i == selected
            drawRoundRect(MarkerColor, Offset(x - 1.5.dp.toPx(), flagTop - 6.dp.toPx()), Size(3.dp.toPx(), h + 12.dp.toPx()), CornerRadius(1.5.dp.toPx()))
            val r = 11.dp.toPx()
            val cy = flagTop - 10.dp.toPx()
            if (sel) { drawCircle(Color.White, r, Offset(x, cy)); drawCircle(MarkerColor, r - 2.5.dp.toPx(), Offset(x, cy)) }
            else drawCircle(MarkerColor, r, Offset(x, cy))
            val s = 9.dp.toPx() * 1.3f
            translate(x - s / 2, cy - s / 2) {
                with(flag) { draw(Size(s, s), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF3A2200))) }
            }
        }

        // The playhead.
        if (playheadMs != null) {
            val x = xOf(playheadMs)
            if (x in -4f..w + 4f) {
                drawRoundRect(Color.White, Offset(x - 2.dp.toPx(), flagTop - 4.dp.toPx()), Size(4.dp.toPx(), h + 8.dp.toPx()), CornerRadius(2.dp.toPx()))
                drawRoundRect(Color.White, Offset(x - 7.dp.toPx(), flagTop - 10.dp.toPx()), Size(14.dp.toPx(), 10.dp.toPx()), CornerRadius(4.dp.toPx()))
            }
        }
    }
}

/** Draws [img] filling x..x+w × y..y+h, cropped to keep its shape (centre crop). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFrame(img: ImageBitmap, x: Float, y: Float, w: Float, h: Float) {
    val ratio = w / h
    val iw = img.width.toFloat()
    val ih = img.height.toFloat()
    val (sw, sh) = if (iw / ih > ratio) (ih * ratio) to ih else iw to (iw / ratio)
    drawImage(
        img,
        srcOffset = IntOffset(((iw - sw) / 2).roundToInt(), ((ih - sh) / 2).roundToInt()),
        srcSize = IntSize(sw.roundToInt().coerceAtLeast(1), sh.roundToInt().coerceAtLeast(1)),
        dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
        dstSize = IntSize((w + 1).roundToInt(), h.roundToInt()),
    )
}

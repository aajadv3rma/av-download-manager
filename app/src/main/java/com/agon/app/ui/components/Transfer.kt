package com.agon.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.agon.app.data.DownloadItem
import com.agon.app.data.DownloadStatus
import com.agon.app.data.Traffic
import kotlin.math.ceil

/** Eases every part toward its latest fill so twice-a-second updates look continuous. */
@Composable
private fun smoothFills(item: DownloadItem): FloatArray {
    val target = remember(item.parts) { FloatArray(item.parts.size) { item.parts[it].fraction } }
    val latest by rememberUpdatedState(target)
    var shown by remember(item.id, item.parts.size) { mutableStateOf(target) }
    val running = item.status == DownloadStatus.DOWNLOADING
    LaunchedEffect(running, item.parts.size) {
        while (running) {
            withFrameNanos {
                val goal = latest
                if (goal.size == shown.size && goal.indices.any { goal[it] != shown[it] }) {
                    shown = FloatArray(goal.size) { i ->
                        val gap = goal[i] - shown[i]
                        if (gap < 0.002f) goal[i] else shown[i] + gap * 0.14f
                    }
                }
            }
        }
    }
    return if (running && shown.size == target.size) shown else target
}

@Composable
private fun pulse(active: Boolean): Float {
    if (!active) return 1f
    val value by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.55f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse",
    )
    return value
}

/** One bar for the whole file, with each part filling at its real position. */
@Composable
fun SegmentedBar(item: DownloadItem, modifier: Modifier = Modifier) {
    val fills = smoothFills(item)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val done = MaterialTheme.colorScheme.primary
    val live = MaterialTheme.colorScheme.tertiary
    val failed = MaterialTheme.colorScheme.error
    val sweeping = item.status == DownloadStatus.CONNECTING || item.status == DownloadStatus.SAVING ||
        (item.status == DownloadStatus.DOWNLOADING && item.totalBytes <= 0)
    val sweep = if (sweeping) {
        rememberInfiniteTransition(label = "sweep").animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "sweep").value
    } else 0f
    Canvas(
        modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraSmall)
            .semantics { contentDescription = "${(item.progress * 100).toInt()} percent downloaded" },
    ) {
        drawRect(track)
        val total = item.totalBytes.toFloat()
        if (total > 0) {
            item.parts.forEachIndexed { i, part ->
                val x = part.start / total * size.width
                val w = part.length / total * size.width * fills.getOrElse(i) { 0f }
                val color = when {
                    item.status == DownloadStatus.FAILED -> failed
                    i in item.activeParts -> live
                    else -> done
                }
                if (w > 0) drawRect(color, Offset(x, 0f), Size(w + 0.5f, size.height))
            }
        }
        if (sweeping) {
            val w = size.width * 0.3f
            drawRect(live, Offset(-w + (size.width + w) * sweep, 0f), Size(w, size.height))
        }
    }
}

/** Every part of the file as a cell that fills as its bytes arrive. */
@Composable
fun PartMap(item: DownloadItem, modifier: Modifier = Modifier) {
    val fills = smoothFills(item)
    val glow = pulse(item.activeParts.isNotEmpty())
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val done = MaterialTheme.colorScheme.primary
    val live = MaterialTheme.colorScheme.tertiary
    val count = item.parts.size.coerceAtLeast(1)
    val columns = when {
        count <= 12 -> count.coerceAtLeast(6)
        count <= 60 -> 12
        else -> 16
    }
    val rows = ceil(count / columns.toFloat()).toInt()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 4.dp
        val cell = (maxWidth - gap * (columns - 1)) / columns
        val cellHeight = cell.coerceAtMost(30.dp)
        Canvas(
            Modifier.fillMaxWidth().height(cellHeight * rows + gap * (rows - 1)).semantics {
                contentDescription = "${item.parts.count { it.fraction >= 1f }} of ${item.parts.size} parts finished"
            },
        ) {
            val g = gap.toPx()
            val w = (size.width - g * (columns - 1)) / columns
            val h = cellHeight.toPx()
            val radius = CornerRadius(5.dp.toPx())
            for (i in 0 until count) {
                val at = Offset((i % columns) * (w + g), (i / columns) * (h + g))
                val fill = if (item.status == DownloadStatus.COMPLETED) 1f else fills.getOrElse(i) { 0f }
                val active = i in item.activeParts
                drawRoundRect(if (active) live.copy(alpha = 0.22f * glow) else track, at, Size(w, h), radius)
                if (fill > 0f) {
                    clipRect(at.x, at.y + h * (1 - fill), at.x + w, at.y + h) {
                        drawRoundRect(if (active) live.copy(alpha = glow) else done, at, Size(w, h), radius)
                    }
                }
            }
        }
    }
}

/** Scrolling speed curve. New samples slide in from the right. */
@Composable
fun SpeedGraph(traffic: Traffic, color: Color, modifier: Modifier = Modifier) {
    val slide = remember { Animatable(1f) }
    LaunchedEffect(traffic.tick) {
        slide.snapTo(0f)
        slide.animateTo(1f, tween(500, easing = LinearEasing))
    }
    val peak by animateFloatAsState((traffic.history.maxOrNull() ?: 0L).coerceAtLeast(1).toFloat() * 1.12f, tween(500), label = "peak")
    Canvas(modifier) {
        val points = traffic.history
        if (points.size < 2) {
            drawLine(color.copy(alpha = 0.35f), Offset(0f, size.height - 2.dp.toPx()), Offset(size.width, size.height - 2.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            return@Canvas
        }
        val step = size.width / 38f
        val top = 4.dp.toPx()
        val shift = step * (1f - slide.value)
        fun x(i: Int) = size.width - (points.lastIndex - i) * step + shift
        fun y(i: Int) = size.height - 2.dp.toPx() - (points[i] / peak).coerceIn(0f, 1f) * (size.height - top)
        val line = Path().apply {
            moveTo(x(0), y(0))
            for (i in 1..points.lastIndex) {
                val mid = (x(i - 1) + x(i)) / 2
                cubicTo(mid, y(i - 1), mid, y(i), x(i), y(i))
            }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(x(points.lastIndex), size.height)
            lineTo(x(0), size.height)
            close()
        }
        clipRect {
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0f))))
            drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

package com.prof18.feedflow.android.readingstats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.prof18.feedflow.shared.domain.readingstats.ReadingStatsReport
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDate
import java.time.Month
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Shades of the text color, with the theme's accent for what stands out. */
@Immutable
internal data class StatsColors(
    val background: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
) {
    fun shade(strength: Float): Color = lerp(background, ink, strength)

    fun heat(level: Int): Color =
        if (level == 0) shade(strength = 0.08f) else lerp(background, accent, HEAT_SHADES[level - 1])
}

@Composable
@ReadOnlyComposable
internal fun statsColors() = StatsColors(
    background = MaterialTheme.colorScheme.surface,
    ink = MaterialTheme.colorScheme.onSurface,
    muted = MaterialTheme.colorScheme.onSurfaceVariant,
    line = MaterialTheme.colorScheme.outlineVariant,
    accent = MaterialTheme.colorScheme.primary,
)

/** The words as books on a shelf. The last one is only partly filled. */
@Suppress("MagicNumber")
@Composable
internal fun BookShelf(books: Float, modifier: Modifier = Modifier) {
    val colors = statsColors()
    Canvas(modifier.fillMaxWidth().height(124.dp)) {
        val gap = 4.dp.toPx()
        val bottom = size.height - 2.dp.toPx()
        val count = min(MAX_BOOKS, floor(books).toInt() + 1)
        val width = min(44.dp.toPx(), (size.width + gap) / count - gap)
        val radius = CornerRadius(min(3.dp.toPx(), width / 4))

        repeat(count) { index ->
            val left = index * (width + gap)
            val height = bottom * BOOK_HEIGHTS[index % BOOK_HEIGHTS.size]
            val topLeft = Offset(left, bottom - height)
            val bookSize = Size(width, height)
            val shade = BOOK_SHADES[index % BOOK_SHADES.size]

            if (index < count - 1 || count == MAX_BOOKS) {
                drawRoundRect(colors.shade(shade), topLeft, bookSize, radius)
                drawRect(
                    color = colors.shade(shade + 0.2f),
                    topLeft = Offset(left, topLeft.y + 14.dp.toPx()),
                    size = Size(width, 1.5.dp.toPx()),
                )
            } else {
                drawRoundRect(colors.shade(0.06f), topLeft, bookSize, radius)
                val filled = height * (books - floor(books))
                clipPath(Path().apply { addRoundRect(RoundRect(Rect(topLeft, bookSize), radius)) }) {
                    drawRect(colors.accent, Offset(left, bottom - filled), Size(width, filled))
                }
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = colors.accent,
                    topLeft = topLeft + Offset(stroke / 2, stroke / 2),
                    size = Size(width - stroke, height - stroke),
                    cornerRadius = radius,
                    style = Stroke(stroke),
                )
            }
        }
        drawRect(colors.line, Offset(0f, bottom), Size(size.width, 1.dp.toPx()))
    }
}

/** Columns with the number on top. An empty label is left out. */
@Suppress("MagicNumber")
@Composable
internal fun ArticleColumns(
    values: ImmutableList<Int>,
    labels: ImmutableList<String>,
    current: Int?,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = statsColors()
    val textMeasurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    Canvas(modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = description }) {
        val textHeight = textMeasurer.measure("0", style).size.height
        val highest = max(1, values.max())
        val slot = size.width / values.size
        val width = min(24.dp.toPx(), slot - 2.dp.toPx())
        val base = size.height - textHeight - 6.dp.toPx()
        val room = base - textHeight - 4.dp.toPx()
        // A number on each of 31 columns is too much, so only the highest gets one
        val labelAll = values.size <= 12
        val firstHighest = values.indexOf(highest)

        values.forEachIndexed { index, value ->
            val center = (index + 0.5f) * slot
            if (value > 0) {
                val top = base - room * value / highest
                val radius = CornerRadius(min(4.dp.toPx(), width / 2))
                val column = Rect(center - width / 2, top, center + width / 2, base)
                drawPath(
                    path = Path().apply { addRoundRect(RoundRect(column, topLeft = radius, topRight = radius)) },
                    color = if (index == current) colors.accent else colors.shade(0.5f),
                )
                if (labelAll || index == firstHighest) {
                    val y = top - textHeight - 2.dp.toPx()
                    drawCentered(textMeasurer, value.toString(), style.copy(color = colors.ink), center, y)
                }
            }
            drawCentered(
                textMeasurer = textMeasurer,
                text = labels[index],
                style = style.copy(color = if (index == current) colors.ink else colors.muted),
                center = center,
                top = base + 6.dp.toPx(),
                // Months are down to their first letter on a phone
                maxWidth = if (labelAll) slot - 2.dp.toPx() else Float.MAX_VALUE,
            )
        }
        drawRect(colors.line, Offset(0f, base), Size(size.width, 1.dp.toPx()))
    }
}

private fun DrawScope.drawCentered(
    textMeasurer: TextMeasurer,
    text: String,
    style: TextStyle,
    center: Float,
    top: Float,
    maxWidth: Float = Float.MAX_VALUE,
) {
    var layout = textMeasurer.measure(text, style, softWrap = false)
    if (layout.size.width > maxWidth) layout = textMeasurer.measure(text.take(1), style, softWrap = false)
    drawText(layout, topLeft = Offset(center - layout.size.width / 2f, top))
}

/** One square per day, one column per week. Split into two halves where a year is too wide. */
@Suppress("MagicNumber")
@Composable
internal fun HeatMap(
    report: ReadingStatsReport,
    monthLabels: ImmutableList<String>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = statsColors()
    val textMeasurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.copy(color = colors.muted)
    val currentOnSelect by rememberUpdatedState(onSelect)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth.toFloat()
        val isSplit = maxWidth < 560.dp
        val grid = remember(report, widthPx, isSplit, density, style) {
            with(density) {
                HeatMapGrid(
                    report = report,
                    cell = widthPx / if (isSplit) 27.5f else 54f,
                    labelHeight = textMeasurer.measure("J", style).size.height + 4.dp.toPx(),
                    halfGap = 14.dp.toPx(),
                    isSplit = isSplit,
                )
            }
        }

        Canvas(
            Modifier
                .fillMaxWidth()
                .height(with(density) { grid.height.toDp() })
                .semantics { contentDescription = description }
                .pointerInput(grid) {
                    detectTapGestures { position -> grid.dayAt(position)?.let(currentOnSelect) }
                },
        ) {
            val gap = max(1f, grid.cell * 0.09f)
            val radius = CornerRadius(grid.cell * 0.16f)
            grid.squares.forEachIndexed { index, square ->
                val isFuture = report.firstDay + index > report.today
                val inner = square.deflate(gap)
                drawRoundRect(
                    color = if (isFuture) colors.shade(0.035f) else colors.heat(heatLevel(report.days[index].minutes)),
                    topLeft = inner.topLeft,
                    size = inner.size,
                    cornerRadius = radius,
                )
                if (index == selected) {
                    drawRoundRect(colors.ink, square.topLeft, square.size, radius, Stroke(1.5.dp.toPx()))
                }
            }
            grid.monthPositions.forEachIndexed { month, position ->
                drawText(textMeasurer.measure(monthLabels[month], style, softWrap = false), topLeft = position)
            }
        }
    }
}

@Suppress("MagicNumber")
private class HeatMapGrid(
    private val report: ReadingStatsReport,
    val cell: Float,
    private val labelHeight: Float,
    private val halfGap: Float,
    isSplit: Boolean,
) {
    private val firstDate = LocalDate.ofEpochDay(report.firstDay.toLong())
    private val july = if (isSplit) firstDate.withMonth(Month.JULY.value).dayOfYear - 1 else Int.MAX_VALUE
    private val halfHeight = labelHeight + 7 * cell

    val height: Float = if (isSplit) 2 * halfHeight + halfGap else halfHeight
    val squares: List<Rect> = report.days.indices.map(::locate)
    val monthPositions: List<Offset> = Month.entries.map { month ->
        val index = firstDate.withMonth(month.value).dayOfYear - 1
        val square = squares[index]
        // Above its first full week
        val isPartialWeek = weekday(index) > 0 && index != 0 && index != july
        Offset(
            x = square.left + if (isPartialWeek) cell else 0f,
            y = square.top - weekday(index) * cell - labelHeight,
        )
    }

    fun dayAt(position: Offset): Int? = squares.indexOfFirst { it.contains(position) }
        .takeIf { it >= 0 && report.firstDay + it <= report.today }

    /** The first day of a week is on top. */
    private fun locate(index: Int): Rect {
        val isSecondHalf = index >= july
        val start = if (isSecondHalf) july else 0
        val week = (index - start + weekday(start)) / 7
        val top = (if (isSecondHalf) halfHeight + halfGap else 0f) + labelHeight + weekday(index) * cell
        return Rect(Offset(week * cell, top), Size(cell, cell))
    }

    private fun weekday(index: Int): Int =
        (firstDate.plusDays(index.toLong()).dayOfWeek.value - report.firstDayOfWeek).mod(7)
}

/** The shades of the heat map from left to right. */
@Composable
internal fun HeatMapLegend(modifier: Modifier = Modifier) {
    val colors = statsColors()
    Canvas(modifier) {
        repeat(HEAT_SHADES.size + 1) { level ->
            drawRoundRect(
                color = colors.heat(level),
                topLeft = Offset(level * (size.height + 4.dp.toPx()), 0f),
                size = Size(size.height, size.height),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}

@Composable
internal fun ShareBar(part: Float, isTop: Boolean, modifier: Modifier = Modifier) {
    val colors = statsColors()
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val radius = CornerRadius(4.dp.toPx())
        val bar = Rect(Offset.Zero, Size(max(radius.x, size.width * part), size.height))
        drawPath(
            path = Path().apply { addRoundRect(RoundRect(bar, topRight = radius, bottomRight = radius)) },
            color = if (isTop) colors.accent else colors.shade(strength = 0.55f),
        )
    }
}

internal fun heatLevel(minutes: Int): Int = HEAT_LEVELS.count { minutes >= it }

/** Minutes from which a day gets the next shade. */
private val HEAT_LEVELS = listOf(1, 15, 30, 60)
private val HEAT_SHADES = listOf(0.28f, 0.5f, 0.74f, 1f)

private val BOOK_HEIGHTS = listOf(0.94f, 0.84f, 1f, 0.88f, 0.79f, 0.97f, 0.86f, 0.92f)
private val BOOK_SHADES = listOf(0.34f, 0.24f, 0.42f, 0.28f, 0.5f, 0.2f, 0.38f, 0.3f)
private const val MAX_BOOKS = 60

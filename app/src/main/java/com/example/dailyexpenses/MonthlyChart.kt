package com.example.dailyexpenses

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val LEFT_GUTTER = 52.dp   // room for the amount labels
private val RIGHT_PAD = 12.dp
private val monthFmt = DateTimeFormatter.ofPattern("MMM")
private val monthYearFmt = DateTimeFormatter.ofPattern("MMM yy")
private val fullFmt = DateTimeFormatter.ofPattern("MMMM yyyy")

/** Line of monthly totals. The month on screen gets a bigger dot; tapping near a point opens that month. */
@Composable
fun MonthlyChart(
    points: List<Pair<YearMonth, Double>>,
    current: YearMonth,
    currency: CurrencyOption,
    onMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val max = points.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
    val labelEvery = ((points.size + 5) / 6).coerceAtLeast(1)  // at most ~6 month names, so they don't overlap
    val spoken = points.joinToString(", ") { (m, v) -> "${m.format(fullFmt)} ${formatMoney(v, currency)}" }

    Canvas(
        modifier.fillMaxWidth().height(240.dp)
            .semantics { contentDescription = "Spending by month: $spoken" }
            .pointerInput(points) {
                detectTapGestures { pos ->
                    val left = LEFT_GUTTER.toPx()
                    val right = size.width - RIGHT_PAD.toPx()
                    val i = if (points.size == 1) 0
                    else ((pos.x - left) / (right - left) * points.lastIndex).roundToInt().coerceIn(0, points.lastIndex)
                    onMonth(points[i].first)
                }
            }
    ) {
        val left = LEFT_GUTTER.toPx()
        val right = size.width - RIGHT_PAD.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        fun x(i: Int) = if (points.size == 1) (left + right) / 2 else left + (right - left) * i / points.lastIndex
        fun y(v: Double) = bottom - (bottom - top) * (v / max).toFloat()

        // Gridlines with amounts at 0, half and the highest month
        for (f in listOf(0.0, 0.5, 1.0)) {
            val gy = y(max * f)
            drawLine(gridColor, Offset(left, gy), Offset(right, gy), strokeWidth = 1.dp.toPx())
            val t = measurer.measure(compactMoney(max * f, currency), labelStyle)
            drawText(t, topLeft = Offset((left - t.size.width - 6.dp.toPx()).coerceAtLeast(0f), gy - t.size.height / 2))
        }

        val path = Path()
        points.forEachIndexed { i, (_, v) -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
        drawPath(path, lineColor, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        points.forEachIndexed { i, (m, v) ->
            drawCircle(lineColor, radius = (if (m == current) 6.0 else 3.5).dp.toPx(), center = Offset(x(i), y(v)))
            if (i % labelEvery == 0) {
                // Show the year on the first label and on every January
                val t = measurer.measure(m.format(if (i == 0 || m.monthValue == 1) monthYearFmt else monthFmt), labelStyle)
                val lx = (x(i) - t.size.width / 2).coerceIn(0f, size.width - t.size.width)
                drawText(t, topLeft = Offset(lx, bottom + 6.dp.toPx()))
            }
        }
    }
}

/** "₹12k", "RM1.2M": short enough for the chart's side labels. */
private fun compactMoney(v: Double, c: CurrencyOption): String = c.symbol.trim() + when {
    v >= 1_000_000 -> String.format(Locale.US, "%.1fM", v / 1_000_000)
    v >= 1_000 -> String.format(Locale.US, "%.0fk", v / 1_000)
    else -> String.format(Locale.US, "%.0f", v)
}

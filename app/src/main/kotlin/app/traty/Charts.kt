package app.traty

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Кольцевая диаграмма долей категорий. */
@Composable
fun Donut(slices: List<Pair<Color, Double>>, title: String, subtitle: String, size: Dp = 200.dp) {
    val total = slices.sumOf { it.second }
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = this.size.minDimension * 0.16f
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            if (total <= 0) {
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                return@Canvas
            }
            var start = -90f
            val gap = if (slices.size > 1) 1.2f else 0f
            slices.forEach { (c, v) ->
                val sweep = (v / total * 360f).toFloat()
                if (sweep > gap) drawArc(c, start + gap / 2, sweep - gap, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun niceStep(maxV: Double, ticks: Int = 4): Double {
    if (maxV <= 0) return 1.0
    val raw = maxV / ticks
    val mag = 10.0.pow(floor(log10(raw)))
    val n = raw / mag
    val nice = when { n <= 1 -> 1.0; n <= 2 -> 2.0; n <= 2.5 -> 2.5; n <= 5 -> 5.0; else -> 10.0 }
    return nice * mag
}

/**
 * Столбчатая диаграмма. Каждый столбец — список сегментов (цвет, значение).
 * grouped = false: сегменты стопкой; grouped = true: рядом (доход vs расход).
 * Тап по столбцу показывает его сумму; пунктир — среднее.
 */
@Composable
fun BarChart(
    labels: List<String>,
    bars: List<List<Pair<Color, Double>>>,
    grouped: Boolean = false,
    showAverage: Boolean = true,
    height: Dp = 220.dp,
    valueFmt: (Double) -> String = ::short,
) {
    val tm = rememberTextMeasurer()
    val onVar = MaterialTheme.colorScheme.onSurfaceVariant
    val onSurf = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val hl = MaterialTheme.colorScheme.primary
    var sel by remember(labels) { mutableIntStateOf(-1) }
    val n = labels.size
    val totals = bars.map { b -> if (grouped) b.maxOfOrNull { it.second } ?: 0.0 else b.sumOf { it.second } }
    val maxV = max(totals.maxOrNull() ?: 0.0, 1.0)
    val step = niceStep(maxV)
    val top = ceil(maxV / step) * step
    val avg = if (n > 0) bars.sumOf { b -> if (grouped) 0.0 else b.sumOf { it.second } } / n else 0.0
    val small = TextStyle(fontSize = 10.sp, color = onVar)

    Canvas(
        Modifier.fillMaxWidth().height(height).pointerInput(labels, bars) {
            detectTapGestures { p ->
                val left = 40.dp.toPx()
                val w = (size.width - left) / max(n, 1)
                val i = ((p.x - left) / w).toInt()
                sel = if (i in 0 until n && i != sel) i else -1
            }
        }
    ) {
        if (n == 0) return@Canvas
        val left = 40.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        val topPad = 18.dp.toPx()
        val ch = bottom - topPad
        val w = (size.width - left) / n
        fun y(v: Double) = (bottom - v / top * ch).toFloat()

        // сетка и подписи оси Y
        var g = 0.0
        while (g <= top + 1e-6) {
            val yy = y(g)
            drawLine(grid, Offset(left, yy), Offset(size.width, yy), strokeWidth = 1f)
            val r = tm.measure(short(g), small)
            drawText(r, topLeft = Offset(left - r.size.width - 6.dp.toPx(), yy - r.size.height / 2))
            g += step
        }

        val labelEvery = ceil(n / 12.0).toInt().coerceAtLeast(1)
        val barW = w * if (n > 20) 0.7f else 0.6f
        bars.forEachIndexed { i, segs ->
            val x0 = left + i * w + (w - barW) / 2
            if (i == sel) drawRect(hl.copy(alpha = 0.08f), Offset(left + i * w, topPad), Size(w, ch))
            if (grouped) {
                val sw = barW / max(segs.size, 1)
                segs.forEachIndexed { k, (c, v) ->
                    if (v > 0) drawRoundRect(c, Offset(x0 + k * sw, y(v)), Size(sw * 0.92f, bottom - y(v)), CornerRadius(3.dp.toPx()))
                }
            } else {
                var acc = 0.0
                segs.forEach { (c, v) ->
                    if (v > 0) {
                        drawRect(c, Offset(x0, y(acc + v)), Size(barW, y(acc) - y(acc + v)))
                        acc += v
                    }
                }
            }
            if (i % labelEvery == 0 || i == sel) {
                val r = tm.measure(labels[i], if (i == sel) small.copy(color = hl, fontWeight = FontWeight.Bold) else small)
                drawText(r, topLeft = Offset(left + i * w + w / 2 - r.size.width / 2, bottom + 3.dp.toPx()))
            }
        }

        if (showAverage && !grouped && avg > 0) {
            val ya = y(avg)
            drawLine(onSurf.copy(alpha = 0.6f), Offset(left, ya), Offset(size.width, ya), 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            val r = tm.measure("ср. " + short(avg), small.copy(color = onSurf))
            drawText(r, topLeft = Offset(size.width - r.size.width, ya - r.size.height - 2))
        }

        if (sel in 0 until n) {
            val segs = bars[sel]
            val txt = if (grouped) segs.joinToString(" / ") { valueFmt(it.second) } else valueFmt(totals[sel])
            val r = tm.measure(txt, TextStyle(fontSize = 12.sp, color = hl, fontWeight = FontWeight.Bold))
            val cx = (left + sel * w + w / 2 - r.size.width / 2).coerceIn(left, size.width - r.size.width)
            drawText(r, topLeft = Offset(cx, (y(totals[sel]) - r.size.height - 2).coerceAtLeast(0f)))
        }
    }
}

/** Линия остатка («ликвидность») по дням. */
@Composable
fun LineChart(values: List<Double>, startLabel: String, endLabel: String, height: Dp = 160.dp) {
    val tm = rememberTextMeasurer()
    val line = MaterialTheme.colorScheme.primary
    val onVar = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val small = TextStyle(fontSize = 10.sp, color = onVar)
    Canvas(Modifier.fillMaxWidth().height(height)) {
        if (values.size < 2) return@Canvas
        val left = 40.dp.toPx()
        val bottom = size.height - 16.dp.toPx()
        val topPad = 8.dp.toPx()
        val mn = values.min(); val mx = values.max()
        val span = (mx - mn).takeIf { it > 0 } ?: 1.0
        val lo = mn - span * 0.08; val hi = mx + span * 0.08
        fun y(v: Double) = (bottom - (v - lo) / (hi - lo) * (bottom - topPad)).toFloat()
        fun x(i: Int) = left + (size.width - left) * i / (values.size - 1)
        listOf(mx, mn).forEach { v ->
            drawLine(grid, Offset(left, y(v)), Offset(size.width, y(v)), 1f)
            val r = tm.measure(short(v), small)
            drawText(r, topLeft = Offset(left - r.size.width - 6.dp.toPx(), y(v) - r.size.height / 2))
        }
        val p = Path()
        values.forEachIndexed { i, v -> if (i == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v)) }
        val fill = Path().apply { addPath(p); lineTo(x(values.size - 1), bottom); lineTo(left, bottom); close() }
        drawPath(fill, line.copy(alpha = 0.12f))
        drawPath(p, line, style = Stroke(2.5.dp.toPx()))
        val r1 = tm.measure(startLabel, small); val r2 = tm.measure(endLabel, small)
        drawText(r1, topLeft = Offset(left, bottom + 2.dp.toPx()))
        drawText(r2, topLeft = Offset(size.width - r2.size.width, bottom + 2.dp.toPx()))
    }
}

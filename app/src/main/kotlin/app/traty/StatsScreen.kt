@file:OptIn(ExperimentalMaterial3Api::class)

package app.traty

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class PMode(val label: String) { Week("Неделя"), Month("Месяц"), Quarter("Квартал"), Year("Год"), All("Всё"), Custom("Период") }

data class Period(val mode: PMode, val start: LocalDate, val end: LocalDate)

private fun periodFor(mode: PMode, a: LocalDate, d: AppData): Period = when (mode) {
    PMode.Week -> a.with(DayOfWeek.MONDAY).let { Period(mode, it, it.plusDays(6)) }
    PMode.Month -> a.withDayOfMonth(1).let { Period(mode, it, it.plusMonths(1).minusDays(1)) }
    PMode.Quarter -> LocalDate.of(a.year, (a.monthValue - 1) / 3 * 3 + 1, 1).let { Period(mode, it, it.plusMonths(3).minusDays(1)) }
    PMode.Year -> Period(mode, LocalDate.of(a.year, 1, 1), LocalDate.of(a.year, 12, 31))
    PMode.All, PMode.Custom -> {
        val mn = d.txs.minOfOrNull { it.day } ?: LocalDate.now().ed()
        val mx = maxOf(d.txs.maxOfOrNull { it.day } ?: 0, LocalDate.now().ed())
        Period(mode, day(mn), day(mx))
    }
}

private fun shift(p: Period, dir: Long, d: AppData): Period = when (p.mode) {
    PMode.Week -> periodFor(p.mode, p.start.plusWeeks(dir), d)
    PMode.Month -> periodFor(p.mode, p.start.plusMonths(dir), d)
    PMode.Quarter -> periodFor(p.mode, p.start.plusMonths(3 * dir), d)
    PMode.Year -> periodFor(p.mode, p.start.plusYears(dir), d)
    else -> p
}

private fun title(p: Period): String = when (p.mode) {
    PMode.Week -> "${fmtDayShort.format(p.start)} – ${fmtDayShort.format(p.end)}"
    PMode.Month -> fmtMonthYear.format(p.start).cap()
    PMode.Quarter -> "${listOf("I", "II", "III", "IV")[(p.start.monthValue - 1) / 3]} квартал ${p.start.year}"
    PMode.Year -> p.start.year.toString()
    else -> "${fmtDate.format(p.start)} – ${fmtDate.format(p.end)}"
}

private data class Bucket(val start: Int, val end: Int, val label: String)

private fun granWord(s: LocalDate, e: LocalDate): String {
    val days = ChronoUnit.DAYS.between(s, e) + 1
    return if (days <= 31) "дням" else if (days <= 120) "неделям" else "месяцам"
}

private fun buckets(s: LocalDate, e: LocalDate): List<Bucket> {
    val days = ChronoUnit.DAYS.between(s, e) + 1
    val out = mutableListOf<Bucket>()
    when {
        days <= 31 -> {
            var x = s
            while (!x.isAfter(e)) { out += Bucket(x.ed(), x.ed(), x.dayOfMonth.toString()); x = x.plusDays(1) }
        }
        days <= 120 -> {
            var x = s.with(DayOfWeek.MONDAY)
            while (!x.isAfter(e)) {
                val st = maxOf(x, s); val en = minOf(x.plusDays(6), e)
                out += Bucket(st.ed(), en.ed(), "%02d.%02d".format(st.dayOfMonth, st.monthValue))
                x = x.plusWeeks(1)
            }
        }
        else -> {
            var x = s.withDayOfMonth(1)
            val multiYear = s.year != e.year
            while (!x.isAfter(e)) {
                val st = maxOf(x, s); val en = minOf(x.plusMonths(1).minusDays(1), e)
                val m = fmtMonthShort.format(x).trimEnd('.')
                out += Bucket(st.ed(), en.ed(), if (multiYear && x.monthValue == 1) "${x.year % 100}" else m)
                x = x.plusMonths(1)
            }
        }
    }
    return out
}

@Composable
fun StatsScreen(store: Store, pad: PaddingValues) {
    val d = store.data
    var period by remember { mutableStateOf(periodFor(PMode.Year, LocalDate.now(), d)) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) } // пусто = все
    var pickRange by remember { mutableStateOf(false) }

    val s = period.start.ed(); val e = period.end.ed()
    val inc = d.incomeIds
    val inP = remember(d, period) { d.txs.filter { it.day in s..e } }
    val byCat = remember(inP) {
        inP.filter { it.catId !in inc }.groupBy { it.catId }.mapValues { (_, l) -> l.sumOf { it.amount } }
    }
    val order = d.categories.map { it.id }
    val catsSorted = byCat.entries.sortedByDescending { it.value }.map { it.key }
    val active: Set<String> = if (selected.isEmpty()) byCat.keys else selected
    val spentAll = byCat.values.sum()
    val spentSel = byCat.filterKeys { it in active }.values.sum()
    val earned = inP.filter { it.catId in inc }.sumOf { it.amount }
    val bks = remember(period) { buckets(period.start, period.end) }
    val months = (ChronoUnit.DAYS.between(period.start, minOf(period.end, LocalDate.now())) + 1).coerceAtLeast(1) / 30.44

    Column(
        Modifier.verticalScroll(rememberScrollState())
            .padding(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 16.dp)
    ) {
        // --- выбор периода ---
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PMode.entries.forEach { m ->
                FilterChip(
                    selected = period.mode == m,
                    onClick = {
                        if (m == PMode.Custom) pickRange = true
                        else period = periodFor(m, if (period.mode in setOf(PMode.All, PMode.Custom)) LocalDate.now() else minOf(period.end, LocalDate.now()), d)
                    },
                    label = { Text(m.label) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val nav = period.mode !in setOf(PMode.All, PMode.Custom)
            TextButton(onClick = { period = shift(period, -1, d) }, enabled = nav) { Text("◀", fontSize = 18.sp) }
            Text(title(period), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = { period = shift(period, 1, d) }, enabled = nav) { Text("▶", fontSize = 18.sp) }
        }

        // --- итоги ---
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Total("Потратил", money(spentAll, d.currency), MaterialTheme.colorScheme.error)
            Total("Заработал", money(earned, d.currency), IncomeColor)
            Total("Разница", (if (earned - spentAll >= 0) "+" else "−") + money(kotlin.math.abs(earned - spentAll), d.currency), MaterialTheme.colorScheme.onSurface)
        }

        // --- кольцо по категориям ---
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Donut(
                slices = catsSorted.filter { it in active }.map { Color(d.cat(it).color) to (byCat[it] ?: 0.0) },
                title = money(spentSel, d.currency),
                subtitle = if (selected.isEmpty()) "все категории" else if (active.size == 1) d.cat(active.first()).name else "${active.size} категорий",
            )
        }

        // --- категории: тап = только эта, галочка = добавить/убрать ---
        Section("Категории") {
            if (catsSorted.isEmpty()) Text("Нет трат за этот период", color = MaterialTheme.colorScheme.onSurfaceVariant)
            catsSorted.forEach { id ->
                val c = d.cat(id); val v = byCat[id] ?: 0.0
                val on = id in active
                Row(
                    Modifier.fillMaxWidth().clickable {
                        selected = if (selected == setOf(id)) emptySet() else setOf(id)
                    }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = {
                        val cur = if (selected.isEmpty()) byCat.keys else selected
                        val nxt = if (on) cur - id else cur + id
                        selected = if (nxt.isEmpty() || nxt == byCat.keys) emptySet() else nxt
                    })
                    Box(Modifier.size(10.dp).background(Color(c.color), CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${c.emoji} ${c.name}", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(money(v, d.currency), fontWeight = FontWeight.Medium)
                        }
                        LinearProgressIndicator(
                            progress = { if (spentAll > 0) (v / spentAll).toFloat() else 0f },
                            color = Color(c.color).copy(alpha = if (on) 1f else 0.35f),
                            drawStopIndicator = {},
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        )
                        Row {
                            Text("${"%.1f".format(if (spentAll > 0) v / spentAll * 100 else 0.0)}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            if (months >= 1.5) Text("≈ ${money(v / months, d.currency)} / мес", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // --- динамика трат по выбранным категориям ---
        val ids = order.filter { it in active } + active.filter { it !in order }
        val bars = remember(inP, active, bks) {
            bks.map { b ->
                ids.map { id -> Color(d.cat(id).color) to inP.filter { it.catId == id && it.day in b.start..b.end }.sumOf { it.amount } }
            }
        }
        Section(
            "Траты по " + granWord(period.start, period.end) +
                if (selected.isEmpty()) "" else " · " + (if (active.size == 1) d.cat(active.first()).name else "${active.size} кат.")
        ) {
            BarChart(bks.map { it.label }, bars)
        }

        // --- доход vs расход ---
        if (bks.size > 1) {
            val ie = remember(inP, bks) {
                bks.map { b ->
                    val l = inP.filter { it.day in b.start..b.end }
                    listOf(IncomeColor to l.filter { it.catId in inc }.sumOf { it.amount }, Color(0xFFE53935) to l.filter { it.catId !in inc }.sumOf { it.amount })
                }
            }
            Section("Заработал / потратил") {
                BarChart(bks.map { it.label }, ie, grouped = true, height = 180.dp)
            }
        }

        // --- ликвидность ---
        val bal = remember(d, period) {
            val end = minOf(e, LocalDate.now().ed())
            if (end <= s) emptyList() else {
                var b = d.balanceThrough(s - 1)
                val perDay = DoubleArray(end - s + 1)
                d.txs.forEach { t -> if (t.day in s..end && t.day >= d.startDay) perDay[t.day - s] += if (t.catId in inc) t.amount else -t.amount }
                perDay.map { b += it; b }
            }
        }
        if (bal.size > 1) Section("Ликвидность") {
            LineChart(bal, fmtDate.format(period.start), fmtDate.format(minOf(period.end, LocalDate.now())))
            Text("на конец: ${money(bal.last(), d.currency)}  (${if (bal.last() - bal.first() >= 0) "+" else "−"}${money(kotlin.math.abs(bal.last() - bal.first()), d.currency)})",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (pickRange) {
        val st = rememberDateRangePickerState(
            initialSelectedStartDateMillis = period.start.ed() * 86_400_000L,
            initialSelectedEndDateMillis = period.end.ed() * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { pickRange = false },
            confirmButton = {
                TextButton(onClick = {
                    val a = st.selectedStartDateMillis; val b = st.selectedEndDateMillis ?: a
                    if (a != null && b != null) period = Period(PMode.Custom, day((a / 86_400_000L).toInt()), day((b / 86_400_000L).toInt()))
                    pickRange = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickRange = false }) { Text("Отмена") } },
        ) { DateRangePicker(st, modifier = Modifier.height(520.dp), title = null) }
    }
}

@Composable
private fun Total(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            content()
        }
    }
}

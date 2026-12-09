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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import java.time.LocalDate

val IncomeColor = Color(0xFF2E7D32)

@Composable
fun JournalScreen(store: Store, pad: PaddingValues, onEdit: (Tx) -> Unit) {
    val d = store.data
    val today = LocalDate.now()
    val monthStart = today.withDayOfMonth(1).ed()
    val inc = d.incomeIds
    var filter by remember { mutableStateOf<String?>(null) }

    val balance = remember(d) { d.balanceThrough(Int.MAX_VALUE) }
    val monthTx = remember(d) { d.txs.filter { it.day >= monthStart && it.day <= today.ed() } }
    val spent = monthTx.filter { it.catId !in inc }.sumOf { it.amount }
    val earned = monthTx.filter { it.catId in inc }.sumOf { it.amount }
    val todaySpent = monthTx.filter { it.day == today.ed() && it.catId !in inc }.sumOf { it.amount }

    val groups = remember(d, filter) {
        d.txs.filter { filter == null || it.catId == filter }
            .sortedWith(compareByDescending<Tx> { it.day }.thenByDescending { it.id })
            .groupBy { it.day }
    }

    LazyColumn(contentPadding = PaddingValues(top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 88.dp)) {
        item {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Ликвидность", style = MaterialTheme.typography.labelLarge)
                    Text(money(balance, d.currency, true), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("Сегодня", money(todaySpent, d.currency))
                        Stat(fmtMonthYear.format(today).cap().substringBefore(' '), "−" + money(spent, d.currency))
                        Stat("Доход", "+" + money(earned, d.currency))
                    }
                    val days = today.dayOfMonth
                    Text(
                        "в среднем ${money(spent / days, d.currency)} в день",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("Все") })
                d.categories.filter { !it.archived }.forEach { c ->
                    FilterChip(
                        selected = filter == c.id,
                        onClick = { filter = if (filter == c.id) null else c.id },
                        label = { Text("${c.emoji} ${c.name}") },
                    )
                }
            }
        }
        groups.forEach { (dayN, list) ->
            item(key = "h$dayN") {
                val total = list.filter { it.catId !in inc }.sumOf { it.amount }
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val date = day(dayN)
                    val label = when (date) {
                        today -> "Сегодня"
                        today.minusDays(1) -> "Вчера"
                        else -> fmtDayHeader.format(date).cap() + if (date.year != today.year) " ${date.year}" else ""
                    }
                    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    if (total > 0) Text("−" + money(total, d.currency), style = MaterialTheme.typography.titleSmall)
                }
            }
            items(list, key = { it.id }) { t -> TxRow(d, t) { onEdit(t) } }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun TxRow(d: AppData, t: Tx, onClick: () -> Unit) {
    val c = d.cat(t.catId)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).background(Color(c.color).copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(c.emoji, fontSize = 18.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge)
            val sub = listOf(t.note, if (t.expr.isNotEmpty()) "=" + t.expr else "").filter { it.isNotEmpty() }.joinToString("  ·  ")
            if (sub.isNotEmpty()) Text(
                sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            (if (c.income) "+" else "−") + money(t.amount, d.currency, true),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = if (c.income) IncomeColor else MaterialTheme.colorScheme.onSurface,
        )
    }
}

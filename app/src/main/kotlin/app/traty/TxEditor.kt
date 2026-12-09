@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.traty

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

private const val DAY_MS = 86_400_000L

@Composable
fun TxEditor(store: Store, initial: Tx?, onDone: () -> Unit) {
    val d = store.data
    val today = LocalDate.now().ed()
    val lastCat = remember { d.txs.maxByOrNull { it.id }?.catId ?: "food" }
    var expr by remember { mutableStateOf(initial?.let { if (it.expr.isNotEmpty()) it.expr else plainNumber(it.amount) } ?: "") }
    var catId by remember { mutableStateOf(initial?.catId ?: lastCat) }
    var dayN by remember { mutableIntStateOf(initial?.day ?: today) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val value = Expr.eval(expr)
    val cat = d.cat(catId)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun save() {
        val v = value ?: return
        if (v <= 0) return
        store.saveTx(
            Tx(
                id = initial?.id ?: -1, day = dayN, catId = catId, amount = v,
                expr = if (Expr.hasOps(expr)) Expr.normalize(expr) else "", note = note.trim(),
            )
        )
        onDone()
    }

    ModalBottomSheet(onDismissRequest = onDone, sheetState = sheet) {
        Column(
            Modifier.padding(horizontal = 16.dp).navigationBarsPadding().verticalScroll(rememberScrollState())
        ) {
            // --- сумма ---
            Text(
                pretty(expr).ifEmpty { "0" },
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(cat.color),
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 2,
            )
            Text(
                when {
                    expr.isEmpty() -> d.currency
                    value == null -> "…"
                    Expr.hasOps(expr) -> "= " + money(value, d.currency, true)
                    else -> d.currency
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            // --- категории ---
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                d.categories.filter { !it.archived || it.id == catId }.forEach { c ->
                    FilterChip(
                        selected = c.id == catId,
                        onClick = { catId = c.id },
                        label = { Text("${c.emoji} ${c.name}") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(c.color).copy(alpha = 0.25f)),
                    )
                }
            }

            // --- дата и заметка ---
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = dayN == today, onClick = { dayN = today }, label = { Text("Сегодня") })
                FilterChip(selected = dayN == today - 1, onClick = { dayN = today - 1 }, label = { Text("Вчера") })
                AssistChip(onClick = { pickDate = true }, label = { Text("📅 " + fmtDayShort.format(day(dayN)) + if (day(dayN).year != LocalDate.now().year) " ${day(dayN).year}" else "") })
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it },
                placeholder = { Text("Заметка (что купил, где)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))

            // --- клавиатура-калькулятор ---
            val rows = listOf(
                listOf("7", "8", "9", "⌫"),
                listOf("4", "5", "6", "+"),
                listOf("1", "2", "3", "−"),
                listOf(",", "0", "×", "C"),
            )
            rows.forEach { r ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.forEach { k ->
                        FilledTonalButton(
                            onClick = {
                                expr = when (k) {
                                    "⌫" -> expr.dropLast(1)
                                    "C" -> ""
                                    "+" -> expr.trimOp() + "+"
                                    "−" -> expr.trimOp() + "-"
                                    "×" -> if (expr.isEmpty()) expr else expr.trimOp() + "*"
                                    "," -> if (expr.takeLastWhile { it.isDigit() || it == '.' }.contains('.')) expr else expr + "."
                                    else -> expr + k
                                }
                            },
                            modifier = Modifier.weight(1f).height(54.dp),
                        ) { Text(k, fontSize = 22.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { save() },
                    enabled = value != null && value > 0,
                    modifier = Modifier.height(54.dp),
                ) { Text(if (initial == null) "Добавить" else "Сохранить", fontSize = 18.sp) }
            }
        }
    }

    if (pickDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = dayN * DAY_MS)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { dayN = (it / DAY_MS).toInt() }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Отмена") } },
        ) { DatePicker(st) }
    }

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить запись?") },
            text = { Text("${cat.emoji} ${cat.name}: ${money(initial.amount, d.currency, true)}") },
            confirmButton = { TextButton(onClick = { store.deleteTx(initial.id); confirmDelete = false; onDone() }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

private fun String.trimOp(): String = trimEnd('+', '-', '*', '/', '.')
private fun pretty(e: String) = e.replace("*", " × ").replace("+", " + ").replace("-", " − ").replace('.', ',')

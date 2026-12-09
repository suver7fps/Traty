package app.traty

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.LocalDate

@Composable
fun SettingsScreen(store: Store, pad: PaddingValues) {
    val ctx = LocalContext.current
    val d = store.data
    var start by remember(d.startBalance) { mutableStateOf(plainNumber(d.startBalance)) }
    var startDate by remember(d.startDay) { mutableStateOf(day(d.startDay).toString()) }
    var cur by remember(d.currency) { mutableStateOf(d.currency) }
    var pendingRestore by remember { mutableStateOf<AppData?>(null) }

    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportCsv().toByteArray()) }
        toast("CSV сохранён")
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.data.toJson().toString(1).toByteArray()) }
        toast("Резервная копия сохранена")
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        try {
            val txt = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            pendingRestore = appDataFromJson(JSONObject(txt))
        } catch (e: Exception) { toast("Не удалось прочитать файл: ${e.message}") }
    }

    Column(
        Modifier.verticalScroll(rememberScrollState())
            .padding(top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp),
    ) {
        Section("Ликвидность") {
            Text("Остаток на дату начала учёта. Дальше он считается сам: + доходы − расходы.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedTextField(start, { start = it }, label = { Text("Остаток") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                OutlinedTextField(startDate, { startDate = it }, label = { Text("Дата (ГГГГ-ММ-ДД)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(cur, { cur = it.take(4) }, label = { Text("Валюта (₽, Kč, € … или пусто)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            FilledTonalButton(onClick = {
                val v = Expr.eval(start)
                val dt = runCatching { LocalDate.parse(startDate.trim()) }.getOrNull()
                if (v == null || dt == null) toast("Проверьте сумму и дату")
                else { store.update { it.copy(startBalance = v, startDay = dt.ed(), currency = cur.trim()) }; toast("Сохранено") }
            }, modifier = Modifier.padding(top = 8.dp)) { Text("Сохранить") }
        }

        Section("Данные") {
            Text("Записей: ${d.txs.size}. Хранятся только на телефоне — делайте резервную копию (например, в Google Drive).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                FilledTonalButton(onClick = { backup.launch("traty-backup-${LocalDate.now()}.json") }, modifier = Modifier.fillMaxWidth()) { Text("Сохранить резервную копию") }
                OutlinedButton(onClick = { restore.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Восстановить из копии…") }
                OutlinedButton(onClick = { csv.launch("traty-${LocalDate.now()}.csv") }, modifier = Modifier.fillMaxWidth()) { Text("Экспорт в CSV (для Google Таблиц)") }
            }
        }

        Text("Traty 0.1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp))
    }

    pendingRestore?.let { nd ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Заменить данные?") },
            text = { Text("Текущие ${d.txs.size} записей будут заменены на ${nd.txs.size} из файла.") },
            confirmButton = { TextButton(onClick = { store.replaceAll(nd); pendingRestore = null; toast("Восстановлено") }) { Text("Заменить") } },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Отмена") } },
        )
    }
}

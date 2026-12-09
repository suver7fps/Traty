@file:OptIn(ExperimentalLayoutApi::class)

package app.traty

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CategoriesScreen(store: Store, pad: PaddingValues) {
    val d = store.data
    var editing by remember { mutableStateOf<Category?>(null) }
    val counts = remember(d) { d.txs.groupingBy { it.catId }.eachCount() }

    LazyColumn(contentPadding = PaddingValues(top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp)) {
        item {
            Text("Тап — изменить. Стрелки — порядок (он же порядок в форме добавления).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        items(d.categories, key = { it.id }) { c ->
            Row(
                Modifier.fillMaxWidth().clickable { editing = c }.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).background(Color(c.color).copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                    Text(c.emoji, fontSize = 18.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.name + if (c.archived) "  (скрыта)" else "", color = if (c.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    Text((if (c.income) "доход · " else "") + "${counts[c.id] ?: 0} записей",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { store.moveCategory(c.id, -1) }) { Text("▲") }
                TextButton(onClick = { store.moveCategory(c.id, 1) }) { Text("▼") }
            }
        }
        item {
            FilledTonalButton(
                onClick = { editing = Category("c" + System.currentTimeMillis(), "", "🏷️", Palette[d.categories.size % Palette.size]) },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) { Text("＋ Новая категория") }
        }
    }

    editing?.let { c0 ->
        val isNew = d.categories.none { it.id == c0.id }
        val used = (counts[c0.id] ?: 0) > 0
        var name by remember(c0.id) { mutableStateOf(c0.name) }
        var emoji by remember(c0.id) { mutableStateOf(c0.emoji) }
        var color by remember(c0.id) { mutableStateOf(c0.color) }
        var income by remember(c0.id) { mutableStateOf(c0.income) }
        var archived by remember(c0.id) { mutableStateOf(c0.archived) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isNew) "Новая категория" else "Категория") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(emoji, { emoji = it.take(4) }, label = { Text("Значок") }, singleLine = true, modifier = Modifier.width(84.dp))
                        OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Palette.forEach { p ->
                            Box(
                                Modifier.size(30.dp).background(Color(p), CircleShape)
                                    .then(if (p == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                    .clickable { color = p }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Это доход", Modifier.weight(1f)); Switch(income, { income = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Скрыть из формы", Modifier.weight(1f)); Switch(archived, { archived = it })
                    }
                    if (!isNew) {
                        if (used) Text("Удалить нельзя — есть записи. Можно скрыть.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else TextButton(onClick = { store.deleteCategory(c0.id); editing = null }) { Text("Удалить категорию", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    store.saveCategory(c0.copy(name = name.trim(), emoji = emoji.ifBlank { "•" }, color = color, income = income, archived = archived))
                    editing = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } },
        )
    }
}

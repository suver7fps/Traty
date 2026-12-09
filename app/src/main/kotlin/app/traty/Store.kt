package app.traty

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File

/** Все данные — один JSON-файл во внутренней памяти приложения. Объёмы маленькие (тысячи строк). */
class Store(private val ctx: Context) {
    private val file = File(ctx.filesDir, "data.json")

    var data by mutableStateOf(load())
        private set

    private fun load(): AppData {
        if (file.exists()) {
            try {
                return appDataFromJson(JSONObject(file.readText()))
            } catch (e: Exception) {
                // не затираем испорченный файл — откладываем его в сторону
                file.renameTo(File(ctx.filesDir, "data.corrupt-${System.currentTimeMillis()}.json"))
            }
        }
        // seed.json — личная история из таблицы; не хранится в публичном репозитории.
        // Без него приложение стартует с пустым журналом.
        val seed = runCatching { ctx.assets.open("seed.json").bufferedReader().use { it.readText() } }.getOrNull()
        return (if (seed != null) appDataFromJson(JSONObject(seed)) else AppData()).also { write(it) }
    }

    private fun write(d: AppData) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(d.toJson().toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    fun update(f: (AppData) -> AppData) {
        data = f(data)
        write(data)
    }

    fun replaceAll(d: AppData) = update { d }

    fun saveTx(tx: Tx) = update { d ->
        if (d.txs.any { it.id == tx.id }) d.copy(txs = d.txs.map { if (it.id == tx.id) tx else it })
        else d.copy(txs = d.txs + tx.copy(id = d.nextId), nextId = d.nextId + 1)
    }

    fun deleteTx(id: Long) = update { d -> d.copy(txs = d.txs.filterNot { it.id == id }) }

    fun saveCategory(c: Category) = update { d ->
        if (d.categories.any { it.id == c.id }) d.copy(categories = d.categories.map { if (it.id == c.id) c else it })
        else d.copy(categories = d.categories + c)
    }

    fun deleteCategory(id: String) = update { d -> d.copy(categories = d.categories.filterNot { it.id == id }) }

    fun moveCategory(id: String, delta: Int) = update { d ->
        val l = d.categories.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in l.indices) d else {
            val x = l[i]; l[i] = l[j]; l[j] = x
            d.copy(categories = l)
        }
    }

    fun exportCsv(): String = buildString {
        append('﻿')
        append("Дата;Категория;Тип;Сумма;Формула;Заметка\n")
        val d = data
        d.txs.sortedWith(compareBy<Tx> { it.day }.thenBy { it.id }).forEach { t ->
            val c = d.cat(t.catId)
            append(java.time.LocalDate.ofEpochDay(t.day.toLong()).toString()).append(';')
            append(c.name.csv()).append(';')
            append(if (c.income) "доход" else "расход").append(';')
            append(t.amount.toString().replace('.', ',')).append(';')
            append(t.expr.csv()).append(';')
            append(t.note.csv()).append('\n')
        }
    }

    private fun String.csv() = if (any { it == ';' || it == '"' || it == '\n' }) "\"" + replace("\"", "\"\"") + "\"" else this
}

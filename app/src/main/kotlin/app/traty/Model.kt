package app.traty

import org.json.JSONArray
import org.json.JSONObject

data class Category(
    val id: String,
    val name: String,
    val emoji: String,
    val color: Long,
    val income: Boolean = false,
    val archived: Boolean = false,
)

/** day = LocalDate.toEpochDay(). expr = формула, из которой получена сумма (например "70+1356.2"). */
data class Tx(
    val id: Long,
    val day: Int,
    val catId: String,
    val amount: Double,
    val expr: String = "",
    val note: String = "",
)

data class AppData(
    val startBalance: Double = 0.0,
    val startDay: Int = 20454, // 2026-01-01
    val currency: String = "",
    val categories: List<Category> = DefaultCategories,
    val txs: List<Tx> = emptyList(),
    val nextId: Long = 1,
) {
    val incomeIds: Set<String> get() = categories.filter { it.income }.map { it.id }.toSet()

    fun cat(id: String): Category =
        categories.firstOrNull { it.id == id } ?: Category(id, id, "❓", 0xFF9E9E9E)

    /** «Ликвидность»: стартовый остаток + доходы − расходы с даты старта по day включительно. */
    fun balanceThrough(day: Int): Double {
        val inc = incomeIds
        var b = startBalance
        for (t in txs) if (t.day in startDay..day) b += if (t.catId in inc) t.amount else -t.amount
        return b
    }
}

val Palette = listOf(
    0xFF43A047, 0xFFF9A825, 0xFF8E24AA, 0xFFFB8C00, 0xFF1E88E5, 0xFF00ACC1,
    0xFF6D4C41, 0xFF3949AB, 0xFFD81B60, 0xFFE53935, 0xFF2E7D32, 0xFF00897B,
    0xFF7CB342, 0xFF5E35B1, 0xFFF4511E, 0xFF546E7A, 0xFFC0CA33, 0xFF039BE5,
)

val DefaultCategories = listOf(
    Category("food", "Продукты", "🛒", 0xFF43A047),
    Category("lunch", "Ланч", "🥪", 0xFFF9A825),
    Category("extra", "Доп. траты", "✨", 0xFF8E24AA),
    Category("optional", "Необязательное", "🎁", 0xFFFB8C00),
    Category("flat", "Квартира", "🏠", 0xFF1E88E5),
    Category("phone", "Связь", "📱", 0xFF00ACC1),
    Category("tax", "Налог", "🧾", 0xFF6D4C41),
    Category("transport", "Транспорт", "🚆", 0xFF3949AB),
    Category("clothes", "Одежда", "👕", 0xFFD81B60),
    Category("big", "Крупные / стоматолог", "🦷", 0xFFE53935),
    Category("income", "Заработал", "💰", 0xFF2E7D32, income = true),
)

// ---------- JSON ----------

fun AppData.toJson(): JSONObject = JSONObject().apply {
    put("version", 1)
    put("startBalance", startBalance)
    put("startDay", startDay)
    put("currency", currency)
    put("nextId", nextId)
    put("categories", JSONArray().apply {
        categories.forEach { c ->
            put(JSONObject().apply {
                put("id", c.id); put("name", c.name); put("emoji", c.emoji)
                put("color", c.color); put("income", c.income); put("archived", c.archived)
            })
        }
    })
    put("txs", JSONArray().apply {
        txs.forEach { t ->
            put(JSONObject().apply {
                put("id", t.id); put("d", t.day); put("c", t.catId); put("a", t.amount)
                if (t.expr.isNotEmpty()) put("e", t.expr)
                if (t.note.isNotEmpty()) put("n", t.note)
            })
        }
    })
}

fun appDataFromJson(o: JSONObject): AppData {
    val cats = o.optJSONArray("categories")?.let { a ->
        (0 until a.length()).map { i ->
            val c = a.getJSONObject(i)
            Category(
                c.getString("id"), c.getString("name"), c.optString("emoji", "•"),
                c.getLong("color"), c.optBoolean("income"), c.optBoolean("archived"),
            )
        }
    } ?: DefaultCategories
    val arr = o.optJSONArray("txs") ?: o.optJSONArray("transactions") ?: JSONArray()
    var maxId = 0L
    val txs = (0 until arr.length()).map { i ->
        val t = arr.getJSONObject(i)
        var expr = t.optString("e", "")
        var note = t.optString("n", "")
        if (expr.isEmpty() && note.startsWith("=")) { expr = note.drop(1); note = "" }
        val id = if (t.has("id")) t.getLong("id") else (i + 1).toLong()
        if (id > maxId) maxId = id
        Tx(id, t.getInt("d"), t.getString("c"), t.getDouble("a"), expr, note)
    }
    return AppData(
        startBalance = o.optDouble("startBalance", 0.0),
        startDay = o.optInt("startDay", 20454),
        currency = o.optString("currency", ""),
        categories = cats,
        txs = txs,
        nextId = maxOf(o.optLong("nextId", 1), maxId + 1),
    )
}

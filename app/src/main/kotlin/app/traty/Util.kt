package app.traty

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

val RU: Locale = Locale.forLanguageTag("ru-RU")

private val sym = DecimalFormatSymbols(RU).apply { groupingSeparator = ' '; decimalSeparator = ',' }
private val f2 = DecimalFormat("#,##0.##", sym)
private val f0 = DecimalFormat("#,##0", sym)

fun money(v: Double, cur: String = "", decimals: Boolean = false): String {
    val s = (if (decimals) f2 else f0).format(v)
    return if (cur.isBlank()) s else "$s $cur"
}

fun short(v: Double): String {
    val a = abs(v)
    return when {
        a >= 1_000_000 -> String.format(RU, "%.1fм", v / 1_000_000).replace(",0м", "м")
        a >= 10_000 -> "${(v / 1000).roundToLong()}к"
        a >= 1_000 -> String.format(RU, "%.1fк", v / 1000).replace(",0к", "к")
        else -> v.roundToLong().toString()
    }
}

fun String.cap() = replaceFirstChar { it.titlecase(RU) }

fun day(d: Int): LocalDate = LocalDate.ofEpochDay(d.toLong())
fun LocalDate.ed(): Int = toEpochDay().toInt()

val fmtDayHeader: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM, EEEE", RU)
val fmtDayShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", RU)
val fmtDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy", RU)
val fmtMonthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL yyyy", RU)
val fmtMonthShort: DateTimeFormatter = DateTimeFormatter.ofPattern("LLL", RU)

/** Калькулятор для поля суммы: + − × / и скобки, как формулы в таблице (=70+1356.2-350). */
object Expr {
    fun eval(src: String): Double? {
        val s = normalize(src)
        if (s.isEmpty()) return null
        return try {
            val p = P(s)
            val v = p.expr()
            if (p.i != s.length || v.isNaN() || v.isInfinite()) null else Math.round(v * 100) / 100.0
        } catch (e: Exception) { null }
    }

    fun normalize(s: String) = s.replace(" ", "").replace(',', '.').replace('×', '*').replace('−', '-').replace('÷', '/').removePrefix("=")

    fun hasOps(s: String) = normalize(s).drop(1).any { it in "+-*/" }

    private class P(val s: String) {
        var i = 0
        fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]; val t = term(); v = if (op == '+') v + t else v - t
            }
            return v
        }
        fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]; val f = factor(); v = if (op == '*') v * f else v / f
            }
            return v
        }
        fun factor(): Double {
            if (s[i] == '-') { i++; return -factor() }
            if (s[i] == '(') { i++; val v = expr(); require(s[i] == ')'); i++; return v }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(st, i).toDouble()
        }
    }
}

fun plainNumber(v: Double): String =
    if (v == Math.floor(v)) v.toLong().toString() else v.toBigDecimal().stripTrailingZeros().toPlainString()

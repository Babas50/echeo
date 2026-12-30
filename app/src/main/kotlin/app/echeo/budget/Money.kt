package app.echeo.budget

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object Money {
    fun format(cents: Long): String =
        NumberFormat.getCurrencyInstance(Locale.FRANCE).format(BigDecimal.valueOf(cents, 2))

    fun signed(cents: Long): String = (if (cents < 0) "−" else "+") + format(Math.abs(cents))

    /** Accepte « 1 234,56 », « 1234.5 » ou « -20 » ; null si la saisie n'est pas un montant. */
    fun parse(input: String): Long? {
        val clean = input.filterNot { it.isWhitespace() || it == '\u00a0' || it == '\u202f' || it == '€' }
            .replace(',', '.').replace('−', '-')
        if (!clean.matches(Regex("-?\\d{1,9}(\\.\\d{0,2})?"))) return null
        return BigDecimal(clean).setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong()
    }

    fun editable(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',')
}

fun YearMonth.title(): String =
    format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.FRANCE)).replaceFirstChar { it.uppercase() }

fun YearMonth.monthName(): String = format(DateTimeFormatter.ofPattern("LLLL", Locale.FRANCE))

/** Accepte « 05/01/2027 », « 5/1/2027 » ou « 05012027 » ; null si la date n'existe pas. */
fun parseDate(input: String): LocalDate? {
    val clean = input.trim()
    val match = Regex("(\\d{1,2})/(\\d{1,2})/(\\d{4})").matchEntire(clean)
        ?: Regex("(\\d{2})(\\d{2})(\\d{4})").matchEntire(clean)
        ?: return null
    val (day, month, year) = match.destructured
    if (year.toInt() !in 2000..2100) return null
    return runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull()
}

fun LocalDate.short(): String = format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))

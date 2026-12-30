package com.expensetracker.core.common

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formatters {

    /** "₹1,24,050.50" — deterministic formatting only, never arithmetic. */
    fun money(amount: Double, currency: String = "INR"): String = format(amount, currency, decimals = 2)

    /** "₹1,24,051" — for summaries, where paise are noise. */
    fun moneyWhole(amount: Double, currency: String = "INR"): String = format(amount, currency, decimals = 0)

    private fun format(amount: Double, currency: String, decimals: Int): String {
        val symbol = when (currency) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "INR" -> "₹"
            else -> "${currency} "
        }
        val plain = BigDecimal.valueOf(amount).setScale(decimals, RoundingMode.HALF_UP).toPlainString()
        val sign = if (plain.startsWith("-")) "-" else ""
        val digits = plain.removePrefix("-").substringBefore('.')
        val fraction = plain.substringAfter('.', "")
        val grouped = group(digits, laterGroups = if (currency == "INR") 2 else 3)
        return symbol + sign + grouped + if (fraction.isEmpty()) "" else ".$fraction"
    }

    /** Last three digits together, then groups of [laterGroups]: 2 for lakh and crore, 3 elsewhere. */
    private fun group(digits: String, laterGroups: Int): String {
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3).reversed().chunked(laterGroups).joinToString(",").reversed()
        return "$head,${digits.takeLast(3)}"
    }

    fun moneySigned(amount: Double, currency: String = "INR"): String =
        if (amount < 0) "-${money(-amount, currency)}" else money(amount, currency)

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val dayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

    fun timeOfDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        timeFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun fullDate(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dayFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(zone))

    fun dayGroupLabel(epochMillis: Long, nowEpochMillis: Long = System.currentTimeMillis()): String {
        val zone = ZoneId.systemDefault()
        val dayStart = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowEpochMillis).atZone(zone).toLocalDate()
        return when (dayStart) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> fullDate(epochMillis)
        }
    }
}

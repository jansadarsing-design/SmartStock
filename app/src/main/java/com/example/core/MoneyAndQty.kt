package com.example.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class CurrencyCode(val code: String, val symbol: String) {
    AFN("AFN", "؋"),
    USD("USD", "$");

    companion object {
        fun fromCode(code: String?): CurrencyCode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AFN
    }
}

/**
 * Exact monetary math using integer minor units (scale = 100, e.g., 1250 = 12.50).
 * Eliminates floating-point rounding drift across invoices, ledgers, and P&L reports.
 */
object MoneyMath {
    const val SCALE = 100L
    private val scaleBd = BigDecimal.valueOf(SCALE)

    fun parseToMinor(input: String): Long? {
        val cleaned = input.trim()
            .replace(",", "")
            .replace("؋", "")
            .replace("$", "")
            .replace("AFN", "", ignoreCase = true)
            .replace("USD", "", ignoreCase = true)
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP)
            if (bd < BigDecimal.ZERO) return null
            bd.multiply(scaleBd).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun parseToMinorOrZero(input: String): Long = parseToMinor(input) ?: 0L

    fun format(minor: Long, currency: String = "AFN", showSymbol: Boolean = true): String {
        val bd = BigDecimal.valueOf(minor).divide(scaleBd, 2, RoundingMode.HALF_UP)
        val symbols = DecimalFormatSymbols(Locale.US)
        val isWhole = bd.stripTrailingZeros().scale() <= 0
        val pattern = if (currency.equals("AFN", ignoreCase = true) && isWhole) {
            "#,##0"
        } else {
            "#,##0.00"
        }
        val formatted = DecimalFormat(pattern, symbols).format(bd)
        if (!showSymbol) return formatted
        return when (CurrencyCode.fromCode(currency)) {
            CurrencyCode.AFN -> "$formatted AFN"
            CurrencyCode.USD -> "$$formatted"
        }
    }

    fun formatEditable(minor: Long): String {
        val bd = BigDecimal.valueOf(minor).divide(scaleBd, 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (bd.scale() <= 0) bd.toPlainString() else bd.setScale(2, RoundingMode.HALF_UP).toPlainString()
    }

    /**
     * Exact line total: (quantityScaled / 1000) * unitPriceMinor, rounded HALF_UP to nearest minor unit.
     */
    fun lineTotalMinor(quantityScaled: Long, unitPriceMinor: Long): Long {
        if (quantityScaled == 0L || unitPriceMinor == 0L) return 0L
        return BigDecimal.valueOf(quantityScaled)
            .multiply(BigDecimal.valueOf(unitPriceMinor))
            .divide(BigDecimal.valueOf(QtyMath.SCALE), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun convertCurrency(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        afnPerUsdMinor: Long
    ): Long {
        if (fromCurrency.equals(toCurrency, ignoreCase = true)) return amountMinor
        val rate = if (afnPerUsdMinor > 0L) afnPerUsdMinor else 7000L // default 70.00 AFN per 1 USD
        return if (fromCurrency.equals("USD", ignoreCase = true)) {
            BigDecimal.valueOf(amountMinor)
                .multiply(BigDecimal.valueOf(rate))
                .divide(scaleBd, 0, RoundingMode.HALF_UP)
                .longValueExact()
        } else {
            BigDecimal.valueOf(amountMinor)
                .multiply(scaleBd)
                .divide(BigDecimal.valueOf(rate), 0, RoundingMode.HALF_UP)
                .longValueExact()
        }
    }
}

/**
 * Exact fixed-precision stock quantity math (scale = 1000, e.g., 1000 = 1.000, 50500 = 50.5).
 */
object QtyMath {
    const val SCALE = 1000L
    private val scaleBd = BigDecimal.valueOf(SCALE)

    fun parseToScaled(input: String): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned).setScale(3, RoundingMode.HALF_UP)
            if (bd < BigDecimal.ZERO) return null
            bd.multiply(scaleBd).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun fromWhole(units: Long): Long = units * SCALE

    fun format(scaled: Long, unitShort: String = ""): String {
        val bd = BigDecimal.valueOf(scaled).divide(scaleBd, 3, RoundingMode.HALF_UP).stripTrailingZeros()
        val num = if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
        return if (unitShort.isBlank()) num else "$num $unitShort"
    }

    fun formatEditable(scaled: Long): String {
        val bd = BigDecimal.valueOf(scaled).divide(scaleBd, 3, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (bd.compareTo(BigDecimal.ZERO) == 0) "0" else bd.toPlainString()
    }
}

object IdGen {
    fun uuid(): String = UUID.randomUUID().toString()

    fun docNumber(prefix: String): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val suffix = UUID.randomUUID().toString().replace("-", "").take(5).uppercase(Locale.US)
        return "$prefix-$datePart-$suffix"
    }
}

object DateFmt {
    private val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    private val dateOnlyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeOnlyFormat = SimpleDateFormat("HH:mm", Locale.US)

    fun dateTime(epochMillis: Long): String = dateTimeFormat.format(Date(epochMillis))
    fun dateOnly(epochMillis: Long): String = dateOnlyFormat.format(Date(epochMillis))
    fun timeOnly(epochMillis: Long): String = timeOnlyFormat.format(Date(epochMillis))

    fun startOfTodayMillis(): Long {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}

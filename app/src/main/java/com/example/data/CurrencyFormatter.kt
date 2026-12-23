package com.example.data

import com.example.data.local.CurrencyEntity
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

object CurrencyFormatter {

    fun convertFromUsd(amountUsd: Double, currency: CurrencyEntity): Double {
        return amountUsd * currency.ratePerUsd
    }

    fun convertToUsd(amountInCurrency: Double, currency: CurrencyEntity): Double {
        return if (currency.ratePerUsd > 0.0) amountInCurrency / currency.ratePerUsd else amountInCurrency
    }

    fun formatAmount(amountUsd: Double, currency: CurrencyEntity, includeSign: Boolean = false): String {
        val converted = convertFromUsd(amountUsd, currency)
        return formatRaw(converted, currency.symbol, includeSign)
    }

    fun formatRaw(value: Double, symbol: String, includeSign: Boolean = false): String {
        val isNegative = value < -0.004
        val absVal = abs(value)
        val symbols = DecimalFormatSymbols(Locale.US)
        val formatter = DecimalFormat("#,##0.00", symbols)
        val numberStr = formatter.format(absVal)
        val signPrefix = when {
            isNegative -> "-"
            includeSign && absVal > 0.004 -> "+"
            else -> ""
        }
        return "$signPrefix$symbol$numberStr"
    }

    fun formatWholeNumber(value: Double, includeSign: Boolean = false): String {
        val rounded = kotlin.math.round(value)
        val isNegative = rounded < -0.5
        val absVal = abs(rounded)
        val symbols = DecimalFormatSymbols(Locale.US)
        val formatter = DecimalFormat("#,##0", symbols)
        val numberStr = formatter.format(absVal)
        val signPrefix = when {
            isNegative -> "-"
            includeSign && absVal > 0.5 -> "+"
            else -> ""
        }
        return "$signPrefix$numberStr"
    }

    fun formatEditableAmount(amountUsd: Double, currency: CurrencyEntity): String {
        val converted = convertFromUsd(amountUsd, currency)
        val symbols = DecimalFormatSymbols(Locale.US)
        return DecimalFormat("0.00", symbols).format(abs(converted))
    }

    fun formatRate(ratePerUsd: Double): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        return when {
            ratePerUsd >= 100.0 -> DecimalFormat("#,##0.00", symbols).format(ratePerUsd)
            ratePerUsd >= 1.0 -> DecimalFormat("0.####", symbols).format(ratePerUsd)
            else -> DecimalFormat("0.######", symbols).format(ratePerUsd)
        }
    }

    fun parseNumericInput(input: String): Double? {
        val cleaned = input.trim().replace(",", ".")
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    }

    fun flagForCurrency(currency: CurrencyEntity): String? {
        return WorldCurrencies.flagForCode(currency.code)
    }
}

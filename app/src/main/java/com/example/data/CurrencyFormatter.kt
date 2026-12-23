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
        return when (currency.code.uppercase(Locale.US)) {
            "USD" -> "\uD83C\uDDFA\uD83C\uDDF8"
            "EUR" -> "\uD83C\uDDEA\uD83C\uDDFA"
            "GBP" -> "\uD83C\uDDEC\uD83C\uDDE7"
            "JPY" -> "\uD83C\uDDEF\uD83C\uDDF5"
            "MXN" -> "\uD83C\uDDF2\uD83C\uDDFD"
            "CAD" -> "\uD83C\uDDE8\uD83C\uDDE6"
            "AUD" -> "\uD83C\uDDE6\uD83C\uDDFA"
            "CHF" -> "\uD83C\uDDE8\uD83C\uDDED"
            "CNY" -> "\uD83C\uDDE8\uD83C\uDDF3"
            "KRW" -> "\uD83C\uDDF0\uD83C\uDDF7"
            "BRL" -> "\uD83C\uDDE7\uD83C\uDDF7"
            "INR" -> "\uD83C\uDDEE\uD83C\uDDF3"
            "NZD" -> "\uD83C\uDDF3\uD83C\uDDFF"
            "SEK" -> "\uD83C\uDDF8\uD83C\uDDEA"
            "NOK" -> "\uD83C\uDDF3\uD83C\uDDF4"
            "DKK" -> "\uD83C\uDDE9\uD83C\uDDF0"
            "PLN" -> "\uD83C\uDDF5\uD83C\uDDF1"
            "SGD" -> "\uD83C\uDDF8\uD83C\uDDEC"
            "HKD" -> "\uD83C\uDDED\uD83C\uDDF0"
            "ARS" -> "\uD83C\uDDE6\uD83C\uDDF7"
            "CLP" -> "\uD83C\uDDE8\uD83C\uDDF1"
            "COP" -> "\uD83C\uDDE8\uD83C\uDDF4"
            "PEN" -> "\uD83C\uDDF5\uD83C\uDDEA"
            "CRC" -> "\uD83C\uDDE8\uD83C\uDDF7"
            "DOP" -> "\uD83C\uDDE9\uD83C\uDDF4"
            "TRY" -> "\uD83C\uDDF9\uD83C\uDDF7"
            "ZAR" -> "\uD83C\uDDFF\uD83C\uDDE6"
            else -> null
        }
    }
}

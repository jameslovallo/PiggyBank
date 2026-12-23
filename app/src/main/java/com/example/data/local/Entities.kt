package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

object TransactionType {
    const val SPEND = "SPEND"
    const val SEND = "SEND"
}

@Entity(tableName = "currencies")
data class CurrencyEntity(
    @PrimaryKey val code: String,
    val name: String,
    val symbol: String,
    val ratePerUsd: Double,
    val isCustom: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(tableName = "spend_options")
data class SpendOptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val amountUsd: Double,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String, // TransactionType.SPEND or TransactionType.SEND
    val name: String,
    val amountUsd: Double,
    val isCustomSpend: Boolean = false,
    val originalCurrencySymbol: String = "$",
    val originalAmount: Double = amountUsd,
    val timestampMillis: Long = System.currentTimeMillis(),
)

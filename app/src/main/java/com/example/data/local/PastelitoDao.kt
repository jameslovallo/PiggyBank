package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PastelitoDao {

    // Currencies
    @Query("SELECT * FROM currencies ORDER BY sortOrder ASC, code ASC")
    fun observeCurrencies(): Flow<List<CurrencyEntity>>

    @Query("SELECT * FROM currencies ORDER BY sortOrder ASC, code ASC")
    suspend fun getCurrenciesSnapshot(): List<CurrencyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrency(currency: CurrencyEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCurrenciesIgnore(currencies: List<CurrencyEntity>)

    @Query("UPDATE currencies SET ratePerUsd = :rate WHERE code = :code AND isCustom = 0")
    suspend fun updateMarketRate(code: String, rate: Double)

    @Delete
    suspend fun deleteCurrency(currency: CurrencyEntity)

    @Query("DELETE FROM currencies")
    suspend fun clearCurrencies()

    // Spend options ordered from least to greatest value
    @Query("SELECT * FROM spend_options ORDER BY amountUsd ASC, name ASC")
    fun observeSpendOptions(): Flow<List<SpendOptionEntity>>

    @Query("SELECT * FROM spend_options ORDER BY amountUsd ASC, name ASC")
    suspend fun getSpendOptionsSnapshot(): List<SpendOptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpendOption(option: SpendOptionEntity): Long

    @Update
    suspend fun updateSpendOption(option: SpendOptionEntity)

    @Delete
    suspend fun deleteSpendOption(option: SpendOptionEntity)

    @Query("DELETE FROM spend_options")
    suspend fun clearSpendOptions()

    // Transactions
    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    fun observeAllTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE type = :type ORDER BY timestampMillis DESC, id DESC")
    fun observeTransactionsByType(type: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    suspend fun getTransactionsSnapshot(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)

    @Delete
    suspend fun deleteTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllCurrencies(currencies: List<CurrencyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSpendOptions(options: List<SpendOptionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTransactions(transactions: List<TransactionEntity>)

    @Transaction
    suspend fun replaceAllData(
        currencies: List<CurrencyEntity>,
        spendOptions: List<SpendOptionEntity>,
        transactions: List<TransactionEntity>,
    ) {
        clearCurrencies()
        clearSpendOptions()
        clearTransactions()
        if (currencies.isNotEmpty()) insertAllCurrencies(currencies)
        if (spendOptions.isNotEmpty()) insertAllSpendOptions(spendOptions)
        if (transactions.isNotEmpty()) insertAllTransactions(transactions)
    }
}

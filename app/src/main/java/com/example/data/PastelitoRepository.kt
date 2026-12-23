package com.example.data

import android.net.Uri
import com.example.data.backup.BackupSnapshot
import com.example.data.backup.EncryptedCsvBackupManager
import com.example.data.local.CurrencyEntity
import com.example.data.local.PastelitoDao
import com.example.data.local.PastelitoPrefs
import com.example.data.local.PreferencesRepository
import com.example.data.local.SpendOptionEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.remote.ExchangeRateService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class PastelitoRepository(
    private val dao: PastelitoDao,
    private val prefsRepo: PreferencesRepository,
    private val rateService: ExchangeRateService,
    private val backupManager: EncryptedCsvBackupManager,
) {
    val currenciesFlow: Flow<List<CurrencyEntity>> = dao.observeCurrencies()
    val spendOptionsFlow: Flow<List<SpendOptionEntity>> = dao.observeSpendOptions()
    val allTransactionsFlow: Flow<List<TransactionEntity>> = dao.observeAllTransactions()
    val sendTransactionsFlow: Flow<List<TransactionEntity>> =
        dao.observeTransactionsByType(TransactionType.SEND)
    val prefsFlow: Flow<PastelitoPrefs> = prefsRepo.prefsFlow

    suspend fun ensureSeeded() {
        // Always ensure the full world currency catalog exists (IGNORE skips existing rows,
        // preserving fetched market rates and user custom currencies).
        dao.insertCurrenciesIgnore(WorldCurrencies.allEntities)

        val prefs = prefsRepo.prefsFlow.first()
        if (!prefs.hasSeededDefaults) {
            if (dao.getSpendOptionsSnapshot().isEmpty()) {
                dao.insertSpendOption(SpendOptionEntity(name = "Transit", amountUsd = 2.75))
                dao.insertSpendOption(SpendOptionEntity(name = "Coffee", amountUsd = 4.50))
                dao.insertSpendOption(SpendOptionEntity(name = "Pastry", amountUsd = 6.25))
                dao.insertSpendOption(SpendOptionEntity(name = "Lunch", amountUsd = 14.50))
            }
            prefsRepo.setHasSeededDefaults(true)
        }
    }

    suspend fun refreshExchangeRates(): Result<Int> {
        val result = rateService.fetchUsdRates()
        result.onSuccess { rates ->
            val currentCurrencies = dao.getCurrenciesSnapshot()
            val existingCodes = currentCurrencies.map { it.code.uppercase() }.toMutableSet()
            var nextSortOrder = (currentCurrencies.maxOfOrNull { it.sortOrder } ?: 0) + 1
            var updatedCount = 0

            // Update existing non-custom currencies
            currentCurrencies.filter { !it.isCustom && it.code != "USD" }.forEach { currency ->
                val newRate = rates[currency.code.uppercase()]
                if (newRate != null && newRate > 0.0) {
                    dao.updateMarketRate(currency.code, newRate)
                    updatedCount++
                }
            }

            // Insert any additional currencies reported by the exchange-rate API
            val newEntities = mutableListOf<CurrencyEntity>()
            rates.forEach { (code, rate) ->
                val upper = code.uppercase()
                if (upper !in existingCodes && rate.isFinite() && rate > 0.0 && upper.length == 3) {
                    newEntities += WorldCurrencies.buildFallbackEntity(upper, rate, nextSortOrder++)
                    existingCodes += upper
                }
            }
            if (newEntities.isNotEmpty()) {
                dao.insertCurrenciesIgnore(newEntities)
                updatedCount += newEntities.size
            }

            prefsRepo.setLastRatesFetchMillis(System.currentTimeMillis())
            return Result.success(updatedCount)
        }
        return Result.failure(result.exceptionOrNull() ?: IllegalStateException("Rate fetch failed"))
    }

    suspend fun setSelectedCurrency(code: String) {
        prefsRepo.enableCurrencyCode(code)
        prefsRepo.setSelectedCurrencyCode(code)
    }

    suspend fun enableCurrency(code: String) {
        prefsRepo.enableCurrencyCode(code)
    }

    suspend fun disableCurrency(code: String) {
        prefsRepo.disableCurrencyCode(code)
    }

    suspend fun addCustomCurrency(name: String, symbol: String, ratePerUsd: Double): CurrencyEntity {
        val existing = dao.getCurrenciesSnapshot()
        val maxOrder = existing.maxOfOrNull { it.sortOrder } ?: 0
        val sanitizedCode = "CUST_${symbol.filter { it.isLetterOrDigit() }.uppercase().take(4)}_${System.currentTimeMillis() % 10000}"
        val entity = CurrencyEntity(
            code = sanitizedCode,
            name = name.trim().ifEmpty { symbol },
            symbol = symbol.trim(),
            ratePerUsd = ratePerUsd,
            isCustom = true,
            sortOrder = maxOrder + 1,
        )
        dao.upsertCurrency(entity)
        prefsRepo.enableCurrencyCode(entity.code)
        prefsRepo.setSelectedCurrencyCode(entity.code)
        autoSyncIfConfigured()
        return entity
    }

    suspend fun deleteCurrency(currency: CurrencyEntity) {
        if (currency.code == "USD") return
        dao.deleteCurrency(currency)
        prefsRepo.disableCurrencyCode(currency.code)
        autoSyncIfConfigured()
    }

    suspend fun addSpendOption(name: String, amountUsd: Double) {
        dao.insertSpendOption(SpendOptionEntity(name = name.trim(), amountUsd = amountUsd))
        autoSyncIfConfigured()
    }

    suspend fun updateSpendOption(option: SpendOptionEntity) {
        dao.updateSpendOption(option)
        autoSyncIfConfigured()
    }

    suspend fun deleteSpendOption(option: SpendOptionEntity) {
        dao.deleteSpendOption(option)
        autoSyncIfConfigured()
    }

    suspend fun recordSpend(
        name: String,
        amountUsd: Double,
        isCustomSpend: Boolean,
        currency: CurrencyEntity,
    ): Long {
        val tx = TransactionEntity(
            type = TransactionType.SPEND,
            name = name.trim(),
            amountUsd = amountUsd,
            isCustomSpend = isCustomSpend,
            originalCurrencySymbol = currency.symbol,
            originalAmount = CurrencyFormatter.convertFromUsd(amountUsd, currency),
            timestampMillis = System.currentTimeMillis(),
        )
        val id = dao.insertTransaction(tx)
        autoSyncIfConfigured()
        return id
    }

    suspend fun recordSend(
        name: String,
        amountUsd: Double,
        currency: CurrencyEntity,
    ): Long {
        val tx = TransactionEntity(
            type = TransactionType.SEND,
            name = name.trim(),
            amountUsd = amountUsd,
            isCustomSpend = false,
            originalCurrencySymbol = currency.symbol,
            originalAmount = CurrencyFormatter.convertFromUsd(amountUsd, currency),
            timestampMillis = System.currentTimeMillis(),
        )
        val id = dao.insertTransaction(tx)
        autoSyncIfConfigured()
        return id
    }

    suspend fun updateTransaction(tx: TransactionEntity) {
        dao.updateTransaction(tx)
        autoSyncIfConfigured()
    }

    suspend fun deleteTransaction(tx: TransactionEntity) {
        dao.deleteTransaction(tx)
        autoSyncIfConfigured()
    }

    suspend fun deleteTransactionById(id: Long) {
        dao.deleteTransactionById(id)
        autoSyncIfConfigured()
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        prefsRepo.setBiometricEnabled(enabled)
    }

    suspend fun configureAndSyncNewBackupFile(uri: Uri, passphrase: String): Result<String> {
        val displayName = backupManager.queryDisplayName(uri)
        val snapshot = createSnapshot()
        val writeRes = backupManager.writeBackup(uri, passphrase, snapshot)
        return writeRes.map {
            prefsRepo.setBackupFile(uri.toString(), displayName)
            prefsRepo.saveBackupPassphrase(passphrase)
            prefsRepo.setLastSyncMillis(System.currentTimeMillis())
            displayName
        }
    }

    suspend fun restoreFromBackupFile(uri: Uri, passphrase: String): Result<String> {
        val readRes = backupManager.readBackup(uri, passphrase)
        return readRes.map { snapshot ->
            if (snapshot.currencies.isNotEmpty()) {
                dao.replaceAllData(
                    currencies = snapshot.currencies,
                    spendOptions = snapshot.spendOptions,
                    transactions = snapshot.transactions,
                )
            } else {
                dao.replaceAllData(
                    currencies = dao.getCurrenciesSnapshot(),
                    spendOptions = snapshot.spendOptions,
                    transactions = snapshot.transactions,
                )
            }
            val displayName = backupManager.queryDisplayName(uri)
            prefsRepo.setBackupFile(uri.toString(), displayName)
            prefsRepo.saveBackupPassphrase(passphrase)
            prefsRepo.setLastSyncMillis(System.currentTimeMillis())
            displayName
        }
    }

    suspend fun syncNow(): Result<Unit> {
        val prefs = prefsRepo.prefsFlow.first()
        val uriStr = prefs.backupUri ?: return Result.failure(IllegalStateException("No backup file selected."))
        val passphrase = prefsRepo.readBackupPassphrase()
            ?: return Result.failure(IllegalStateException("Backup passphrase is needed to sync."))
        val snapshot = createSnapshot()
        return backupManager.writeBackup(Uri.parse(uriStr), passphrase, snapshot).onSuccess {
            prefsRepo.setLastSyncMillis(System.currentTimeMillis())
        }
    }

    suspend fun disconnectBackupFile() {
        prefsRepo.clearBackupFile()
    }

    private suspend fun autoSyncIfConfigured() {
        val prefs = prefsRepo.prefsFlow.first()
        val uriStr = prefs.backupUri ?: return
        val passphrase = prefsRepo.readBackupPassphrase() ?: return
        runCatching {
            val snapshot = createSnapshot()
            backupManager.writeBackup(Uri.parse(uriStr), passphrase, snapshot).onSuccess {
                prefsRepo.setLastSyncMillis(System.currentTimeMillis())
            }
        }
    }

    private suspend fun createSnapshot(): BackupSnapshot {
        return BackupSnapshot(
            currencies = dao.getCurrenciesSnapshot(),
            spendOptions = dao.getSpendOptionsSnapshot(),
            transactions = dao.getTransactionsSnapshot(),
        )
    }
}

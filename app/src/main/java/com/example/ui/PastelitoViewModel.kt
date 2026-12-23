package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CurrencyFormatter
import com.example.data.PastelitoRepository
import com.example.data.backup.EncryptedCsvBackupManager
import com.example.data.local.CurrencyEntity
import com.example.data.local.PastelitoDatabase
import com.example.data.local.PastelitoPrefs
import com.example.data.local.PreferencesRepository
import com.example.data.local.SpendOptionEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.remote.ExchangeRateService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PastelitoViewModel(application: Application) : AndroidViewModel(application) {

    private val database = PastelitoDatabase.getInstance(application)
    private val prefsRepo = PreferencesRepository(application)
    private val rateService = ExchangeRateService()
    private val backupManager = EncryptedCsvBackupManager(application)
    private val repository = PastelitoRepository(
        dao = database.pastelitoDao(),
        prefsRepo = prefsRepo,
        rateService = rateService,
        backupManager = backupManager,
    )

    private val _localState = MutableStateFlow(LocalUiControls())

    // Session lock state lives in ViewModel so window resizes/rotations never trigger re-lock.
    private val _isUnlocked = MutableStateFlow(true)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked

    private val _lockError = MutableStateFlow<String?>(null)
    val lockError: StateFlow<String?> = _lockError

    private var initialLockEvaluated = false
    private var lastBackgroundedAtElapsedMs: Long? = null
    private var suppressRelock = false

    private data class LocalUiControls(
        val isInitialized: Boolean = false,
        val selectedTab: PastelitoTab = PastelitoTab.SPEND,
        val activeSheet: ActiveSheet = ActiveSheet.None,
        val ratesStatus: RatesStatus = RatesStatus.IDLE,
        val isSyncingBackup: Boolean = false,
        val statusMessage: String? = null,
        val lastAddedTransactionId: Long? = null,
    )

    fun evaluateInitialLock(biometricEnabled: Boolean, biometricAvailable: Boolean): Boolean {
        if (initialLockEvaluated) return false
        initialLockEvaluated = true
        return if (biometricEnabled && biometricAvailable) {
            _isUnlocked.value = false
            _lockError.value = null
            true
        } else {
            _isUnlocked.value = true
            false
        }
    }

    fun setSuppressRelock(suppress: Boolean) {
        suppressRelock = suppress
    }

    fun markUnlocked() {
        suppressRelock = false
        lastBackgroundedAtElapsedMs = null
        _isUnlocked.value = true
        _lockError.value = null
    }

    fun markLockError(message: String) {
        suppressRelock = false
        _lockError.value = message
    }

    fun clearLockError() {
        _lockError.value = null
    }

    fun onAppStopped(isChangingConfigurations: Boolean, biometricEnabled: Boolean, biometricAvailable: Boolean) {
        if (isChangingConfigurations || suppressRelock || !biometricEnabled || !biometricAvailable) return
        if (_isUnlocked.value) {
            lastBackgroundedAtElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    fun onAppStarted(biometricEnabled: Boolean, biometricAvailable: Boolean): Boolean {
        if (!biometricEnabled || !biometricAvailable || suppressRelock) {
            lastBackgroundedAtElapsedMs = null
            return false
        }
        val bgAt = lastBackgroundedAtElapsedMs ?: return false
        lastBackgroundedAtElapsedMs = null
        val elapsedMs = SystemClock.elapsedRealtime() - bgAt
        if (elapsedMs >= LOCK_GRACE_PERIOD_MS && _isUnlocked.value) {
            _isUnlocked.value = false
            _lockError.value = null
            return true
        }
        return false
    }

    companion object {
        // Permissive 5-minute grace period so quick app switches stay unlocked.
        private const val LOCK_GRACE_PERIOD_MS = 5 * 60 * 1000L
    }

    val uiState: StateFlow<PastelitoUiState> = combine(
        repository.currenciesFlow,
        repository.spendOptionsFlow,
        repository.allTransactionsFlow,
        repository.prefsFlow,
        _localState,
    ) { currencies, spendOptions, transactions, prefs, local ->
        val fallbackUsd = CurrencyEntity("USD", "US Dollar", "$", 1.0, false, 0)
        val effectiveCurrencies = currencies.ifEmpty { listOf(fallbackUsd) }
        val enabledCodes = prefs.enabledCurrencyCodes
        val enabledList = effectiveCurrencies.filter { it.code in enabledCodes || it.isCustom }
            .ifEmpty { listOf(effectiveCurrencies.first()) }
        val selectedCurrency = enabledList.find { it.code == prefs.selectedCurrencyCode }
            ?: effectiveCurrencies.find { it.code == prefs.selectedCurrencyCode }
            ?: enabledList.first()

        val balanceUsd = transactions.sumOf { tx ->
            if (tx.type == TransactionType.SEND) tx.amountUsd else -tx.amountUsd
        }
        val sends = transactions.filter { it.type == TransactionType.SEND }

        PastelitoUiState(
            isInitialized = local.isInitialized,
            selectedTab = local.selectedTab,
            currencies = effectiveCurrencies,
            enabledCurrencies = enabledList,
            selectedCurrency = selectedCurrency,
            spendOptions = spendOptions,
            allTransactions = transactions,
            sendTransactions = sends,
            totalBalanceUsd = balanceUsd,
            prefs = prefs,
            activeSheet = local.activeSheet,
            ratesStatus = local.ratesStatus,
            isSyncingBackup = local.isSyncingBackup,
            statusMessage = local.statusMessage,
            lastAddedTransactionId = local.lastAddedTransactionId,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PastelitoUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            _localState.update { it.copy(isInitialized = true) }
            refreshRates()
        }
    }

    fun selectTab(tab: PastelitoTab) {
        _localState.update { it.copy(selectedTab = tab) }
    }

    fun openSheet(sheet: ActiveSheet) {
        _localState.update { it.copy(activeSheet = sheet) }
    }

    fun closeSheet() {
        _localState.update { it.copy(activeSheet = ActiveSheet.None) }
    }

    fun clearStatusMessage() {
        _localState.update { it.copy(statusMessage = null, lastAddedTransactionId = null) }
    }

    fun onHeaderCurrencyTap() {
        val state = uiState.value
        val configured = state.enabledCurrencies
        // Only cycle through currencies the user has manually selected or configured.
        // If only one currency is configured, open the picker so the user chooses first.
        if (configured.size <= 1) {
            openSheet(ActiveSheet.CurrencyPicker)
            return
        }
        val currentIdx = configured.indexOfFirst { it.code == state.selectedCurrency.code }.coerceAtLeast(0)
        val next = configured[(currentIdx + 1) % configured.size]
        viewModelScope.launch {
            repository.setSelectedCurrency(next.code)
        }
    }

    fun selectCurrency(code: String) {
        viewModelScope.launch {
            repository.setSelectedCurrency(code)
        }
    }

    fun enableAndSelectCurrency(code: String) {
        viewModelScope.launch {
            repository.setSelectedCurrency(code)
        }
    }

    fun removeCurrencyFromQuickSwitch(code: String) {
        viewModelScope.launch {
            repository.disableCurrency(code)
        }
    }

    fun refreshRates() {
        viewModelScope.launch {
            _localState.update { it.copy(ratesStatus = RatesStatus.LOADING) }
            val result = repository.refreshExchangeRates()
            _localState.update {
                it.copy(
                    ratesStatus = if (result.isSuccess) RatesStatus.UPDATED else RatesStatus.OFFLINE,
                )
            }
        }
    }

    fun addCustomCurrency(name: String, symbol: String, ratePerUsd: Double) {
        if (symbol.isBlank() || !ratePerUsd.isFinite() || ratePerUsd <= 0.0) return
        viewModelScope.launch {
            repository.addCustomCurrency(name, symbol, ratePerUsd)
            closeSheet()
            _localState.update { it.copy(statusMessage = "Added $symbol") }
        }
    }

    fun deleteCurrency(currency: CurrencyEntity) {
        viewModelScope.launch {
            repository.deleteCurrency(currency)
        }
    }

    fun tapSpendOption(option: SpendOptionEntity) {
        val currency = uiState.value.selectedCurrency
        viewModelScope.launch {
            val id = repository.recordSpend(
                name = option.name,
                amountUsd = option.amountUsd,
                isCustomSpend = false,
                currency = currency,
            )
            val formatted = CurrencyFormatter.formatAmount(option.amountUsd, currency)
            _localState.update {
                it.copy(
                    statusMessage = "Spent $formatted on ${option.name}",
                    lastAddedTransactionId = id,
                )
            }
        }
    }

    fun addSpend(name: String, amountInSelectedCurrency: Double, saveToMenu: Boolean) {
        val currency = uiState.value.selectedCurrency
        val amountUsd = CurrencyFormatter.convertToUsd(amountInSelectedCurrency, currency)
        if (!amountUsd.isFinite() || amountUsd <= 0.0) return
        val safeName = name.trim().ifEmpty { "Item" }
        viewModelScope.launch {
            if (saveToMenu) {
                repository.addSpendOption(safeName, amountUsd)
                closeSheet()
                _localState.update { it.copy(statusMessage = "Added $safeName to menu") }
            } else {
                val id = repository.recordSpend(
                    name = safeName,
                    amountUsd = amountUsd,
                    isCustomSpend = true,
                    currency = currency,
                )
                closeSheet()
                val formatted = CurrencyFormatter.formatAmount(amountUsd, currency)
                _localState.update {
                    it.copy(
                        statusMessage = "Spent $formatted on $safeName",
                        lastAddedTransactionId = id,
                    )
                }
            }
        }
    }

    fun updateSpendOption(option: SpendOptionEntity, newName: String, newAmountInSelectedCurrency: Double) {
        val currency = uiState.value.selectedCurrency
        val amountUsd = CurrencyFormatter.convertToUsd(newAmountInSelectedCurrency, currency)
        if (!amountUsd.isFinite() || amountUsd <= 0.0) return
        viewModelScope.launch {
            repository.updateSpendOption(
                option.copy(
                    name = newName.trim().ifEmpty { option.name },
                    amountUsd = amountUsd,
                ),
            )
            closeSheet()
        }
    }

    fun deleteSpendOption(option: SpendOptionEntity) {
        viewModelScope.launch {
            repository.deleteSpendOption(option)
            if (uiState.value.activeSheet is ActiveSheet.EditSpendOption) {
                closeSheet()
            }
            _localState.update { it.copy(statusMessage = "Deleted ${option.name}") }
        }
    }

    fun addSend(name: String, amountInSelectedCurrency: Double) {
        val currency = uiState.value.selectedCurrency
        val amountUsd = CurrencyFormatter.convertToUsd(amountInSelectedCurrency, currency)
        if (!amountUsd.isFinite() || amountUsd <= 0.0) return
        val safeName = name.trim().ifEmpty { "Deposit" }
        viewModelScope.launch {
            val id = repository.recordSend(safeName, amountUsd, currency)
            closeSheet()
            val formatted = CurrencyFormatter.formatAmount(amountUsd, currency)
            _localState.update {
                it.copy(
                    statusMessage = "Added $formatted",
                    lastAddedTransactionId = id,
                )
            }
        }
    }

    fun updateTransaction(tx: TransactionEntity, newName: String, newAmountInSelectedCurrency: Double) {
        val currency = uiState.value.selectedCurrency
        val amountUsd = CurrencyFormatter.convertToUsd(newAmountInSelectedCurrency, currency)
        if (!amountUsd.isFinite() || amountUsd <= 0.0) return
        viewModelScope.launch {
            repository.updateTransaction(
                tx.copy(
                    name = newName.trim().ifEmpty { tx.name },
                    amountUsd = amountUsd,
                    originalCurrencySymbol = currency.symbol,
                    originalAmount = newAmountInSelectedCurrency,
                ),
            )
            closeSheet()
        }
    }

    fun deleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.deleteTransaction(tx)
            if (uiState.value.activeSheet is ActiveSheet.EditTransaction) {
                closeSheet()
            }
            _localState.update { it.copy(statusMessage = "Removed ${tx.name}") }
        }
    }

    fun undoLastTransaction() {
        val id = uiState.value.lastAddedTransactionId ?: return
        viewModelScope.launch {
            repository.deleteTransactionById(id)
            _localState.update { it.copy(statusMessage = "Undone", lastAddedTransactionId = null) }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricEnabled(enabled)
        }
    }

    fun setupNewBackupFile(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            _localState.update { it.copy(isSyncingBackup = true) }
            val result = repository.configureAndSyncNewBackupFile(uri, passphrase)
            _localState.update {
                it.copy(
                    isSyncingBackup = false,
                    statusMessage = result.fold(
                        onSuccess = { name -> "Encrypted backup saved to $name" },
                        onFailure = { err -> err.message ?: "Could not save backup file" },
                    ),
                )
            }
        }
    }

    fun restoreFromBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            _localState.update { it.copy(isSyncingBackup = true) }
            val result = repository.restoreFromBackupFile(uri, passphrase)
            _localState.update {
                it.copy(
                    isSyncingBackup = false,
                    statusMessage = result.fold(
                        onSuccess = { name -> "Restored encrypted backup from $name" },
                        onFailure = { err -> err.message ?: "Could not decrypt backup file" },
                    ),
                )
            }
        }
    }

    fun syncBackupNow() {
        viewModelScope.launch {
            _localState.update { it.copy(isSyncingBackup = true) }
            val result = repository.syncNow()
            _localState.update {
                it.copy(
                    isSyncingBackup = false,
                    statusMessage = result.fold(
                        onSuccess = { "Encrypted backup synced" },
                        onFailure = { err -> err.message ?: "Sync failed" },
                    ),
                )
            }
        }
    }

    fun disconnectBackupFile() {
        viewModelScope.launch {
            repository.disconnectBackupFile()
            _localState.update { it.copy(statusMessage = "Backup file disconnected") }
        }
    }
}

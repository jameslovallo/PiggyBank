package com.example.ui

import com.example.data.local.CurrencyEntity
import com.example.data.local.PastelitoPrefs
import com.example.data.local.SpendOptionEntity
import com.example.data.local.TransactionEntity

enum class PastelitoTab {
    SPEND,
    SEND,
    SETTINGS,
}

sealed interface ActiveSheet {
    data object None : ActiveSheet
    data object History : ActiveSheet
    data object CurrencyPicker : ActiveSheet
    data object AddCustomCurrency : ActiveSheet
    data object AddSpend : ActiveSheet
    data class EditSpendOption(val option: SpendOptionEntity) : ActiveSheet
    data object AddSend : ActiveSheet
    data class EditTransaction(val transaction: TransactionEntity) : ActiveSheet
}

enum class RatesStatus {
    IDLE,
    LOADING,
    UPDATED,
    OFFLINE,
}

data class PastelitoUiState(
    val isInitialized: Boolean = false,
    val selectedTab: PastelitoTab = PastelitoTab.SPEND,
    val currencies: List<CurrencyEntity> = emptyList(),
    val enabledCurrencies: List<CurrencyEntity> = emptyList(),
    val selectedCurrency: CurrencyEntity = CurrencyEntity("USD", "US Dollar", "$", 1.0, false, 0),
    val spendOptions: List<SpendOptionEntity> = emptyList(),
    val allTransactions: List<TransactionEntity> = emptyList(),
    val sendTransactions: List<TransactionEntity> = emptyList(),
    val totalBalanceUsd: Double = 0.0,
    val prefs: PastelitoPrefs = PastelitoPrefs(),
    val activeSheet: ActiveSheet = ActiveSheet.None,
    val ratesStatus: RatesStatus = RatesStatus.IDLE,
    val isSyncingBackup: Boolean = false,
    val statusMessage: String? = null,
    val lastAddedTransactionId: Long? = null,
)

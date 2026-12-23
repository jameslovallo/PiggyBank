package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.BiometricAuthHelper
import com.example.ui.ActiveSheet
import com.example.ui.PastelitoTab
import com.example.ui.PastelitoViewModel
import com.example.ui.components.AddCustomCurrencyModal
import com.example.ui.components.AddSendModal
import com.example.ui.components.AddSpendModal
import com.example.ui.components.CurrencyPickerSheet
import com.example.ui.components.EditSpendOptionModal
import com.example.ui.components.EditTransactionModal
import com.example.ui.components.HistorySheet
import com.example.ui.components.PastelitoHeader
import com.example.ui.screens.BackupPassphraseModal
import com.example.ui.screens.LockScreen
import com.example.ui.screens.PendingBackupAction
import com.example.ui.screens.SendScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpendScreen
import com.example.ui.theme.PastelitoTheme

class MainActivity : FragmentActivity() {

    private val viewModel: PastelitoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PastelitoTheme {
                PastelitoApp(
                    activity = this,
                    viewModel = viewModel,
                )
            }
        }
    }
}

@Composable
private fun PastelitoApp(
    activity: FragmentActivity,
    viewModel: PastelitoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val biometricAvailable = remember { BiometricAuthHelper.canAuthenticate(context) }
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val lockError by viewModel.lockError.collectAsStateWithLifecycle()

    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBackupAction by remember { mutableStateOf<PendingBackupAction?>(null) }

    val unlockTitle = stringResource(R.string.biometric_prompt_title)
    val unlockSubtitle = stringResource(R.string.biometric_prompt_subtitle)
    val enableTitle = stringResource(R.string.biometric_enable_title)
    val enableSubtitle = stringResource(R.string.biometric_enable_subtitle)

    val triggerUnlockPrompt: () -> Unit = {
        viewModel.clearLockError()
        viewModel.setSuppressRelock(true)
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = unlockTitle,
            subtitle = unlockSubtitle,
            onSuccess = { viewModel.markUnlocked() },
            onError = { err -> viewModel.markLockError(err) },
        )
    }

    // Check initial lock state once per ViewModel session (survives window resizes and rotations)
    LaunchedEffect(state.isInitialized, state.prefs.biometricEnabled) {
        if (state.isInitialized) {
            val shouldPrompt = viewModel.evaluateInitialLock(
                biometricEnabled = state.prefs.biometricEnabled,
                biometricAvailable = biometricAvailable,
            )
            if (shouldPrompt) {
                triggerUnlockPrompt()
            }
        }
    }

    // Only re-lock after a permissive grace period away from the app, never on window resizes.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state.prefs.biometricEnabled, biometricAvailable) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppStopped(
                    isChangingConfigurations = activity.isChangingConfigurations,
                    biometricEnabled = state.prefs.biometricEnabled,
                    biometricAvailable = biometricAvailable,
                )
                Lifecycle.Event.ON_START -> {
                    val shouldRelock = viewModel.onAppStarted(
                        biometricEnabled = state.prefs.biometricEnabled,
                        biometricAvailable = biometricAvailable,
                    )
                    if (shouldRelock) {
                        triggerUnlockPrompt()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Show snackbars with Undo when recording a spend or deposit
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(state.statusMessage, state.lastAddedTransactionId) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        val canUndo = state.lastAddedTransactionId != null
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (canUndo) undoLabel else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && canUndo) {
            viewModel.undoLastTransaction()
        } else {
            viewModel.clearStatusMessage()
        }
    }

    // SAF launchers for encrypted CSV backup/sync
    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        viewModel.setSuppressRelock(false)
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            pendingBackupUri = uri
            pendingBackupAction = PendingBackupAction.CREATE_NEW
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        viewModel.setSuppressRelock(false)
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            pendingBackupUri = uri
            pendingBackupAction = PendingBackupAction.RESTORE_EXISTING
        }
    }

    // Render LockScreen when locked
    if (state.isInitialized && state.prefs.biometricEnabled && !isUnlocked) {
        LockScreen(
            errorMessage = lockError,
            onUnlockClick = triggerUnlockPrompt,
        )
        return
    }

    // Handle back button on secondary tabs to return to Spend tab
    BackHandler(enabled = state.selectedTab != PastelitoTab.SPEND) {
        viewModel.selectTab(PastelitoTab.SPEND)
    }

    // Ensure content renders strictly below the system multitasking handle and cutout
    val topHandleSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    val topHandlePadding = topHandleSafeInsets.asPaddingValues()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        val navItems = listOf(
            NavItem(
                tab = PastelitoTab.SPEND,
                label = stringResource(R.string.nav_spend),
                selectedIcon = Icons.Filled.ShoppingCart,
                unselectedIcon = Icons.Outlined.ShoppingCart,
                testTag = "nav_tab_spend",
            ),
            NavItem(
                tab = PastelitoTab.SEND,
                label = stringResource(R.string.nav_send),
                selectedIcon = Icons.AutoMirrored.Filled.Send,
                unselectedIcon = Icons.AutoMirrored.Outlined.Send,
                testTag = "nav_tab_send",
            ),
            NavItem(
                tab = PastelitoTab.SETTINGS,
                label = stringResource(R.string.nav_settings),
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_settings",
            ),
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                when (state.selectedTab) {
                    PastelitoTab.SPEND -> {
                        FloatingActionButton(
                            onClick = { viewModel.openSheet(ActiveSheet.AddSpend) },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.testTag("fab_add_spend"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = stringResource(R.string.cd_add_spend),
                            )
                        }
                    }
                    PastelitoTab.SEND -> {
                        FloatingActionButton(
                            onClick = { viewModel.openSheet(ActiveSheet.AddSend) },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.testTag("fab_add_send"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = stringResource(R.string.cd_add_send),
                            )
                        }
                    }
                    PastelitoTab.SETTINGS -> Unit
                }
            },
            bottomBar = {
                if (!isExpanded) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        navItems.forEach { item ->
                            val selected = state.selectedTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(top = if (topHandlePadding.calculateTopPadding() < 8.dp) 12.dp else 4.dp),
            ) {
                if (isExpanded) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        navItems.forEach { item ->
                            val selected = state.selectedTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PastelitoHeader(
                        balanceUsd = state.totalBalanceUsd,
                        currency = state.selectedCurrency,
                        ratesStatus = state.ratesStatus,
                        onHistoryClick = { viewModel.openSheet(ActiveSheet.History) },
                        onCurrencyTap = { viewModel.onHeaderCurrencyTap() },
                        onCurrencyLongPress = { viewModel.openSheet(ActiveSheet.CurrencyPicker) },
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        when (state.selectedTab) {
                            PastelitoTab.SPEND -> SpendScreen(
                                options = state.spendOptions,
                                currency = state.selectedCurrency,
                                onOptionTap = { viewModel.tapSpendOption(it) },
                                onOptionEdit = {
                                    viewModel.openSheet(ActiveSheet.EditSpendOption(it))
                                },
                                onOptionDelete = { viewModel.deleteSpendOption(it) },
                            )
                            PastelitoTab.SEND -> SendScreen(
                                transactions = state.sendTransactions,
                                currency = state.selectedCurrency,
                                onTransactionEdit = {
                                    viewModel.openSheet(ActiveSheet.EditTransaction(it))
                                },
                                onTransactionDelete = { viewModel.deleteTransaction(it) },
                            )
                            PastelitoTab.SETTINGS -> SettingsScreen(
                                prefs = state.prefs,
                                selectedCurrency = state.selectedCurrency,
                                currencyCount = state.enabledCurrencies.size,
                                ratesStatus = state.ratesStatus,
                                biometricAvailable = biometricAvailable,
                                isSyncingBackup = state.isSyncingBackup,
                                onChooseNewBackupFile = {
                                    viewModel.setSuppressRelock(true)
                                    createBackupLauncher.launch("pastelito_backup.enc")
                                },
                                onOpenExistingBackupFile = {
                                    viewModel.setSuppressRelock(true)
                                    openBackupLauncher.launch(arrayOf("*/*"))
                                },
                                onSyncNow = { viewModel.syncBackupNow() },
                                onDisconnectBackup = { viewModel.disconnectBackupFile() },
                                onToggleBiometric = { enable ->
                                    if (enable) {
                                        viewModel.setSuppressRelock(true)
                                        BiometricAuthHelper.authenticate(
                                            activity = activity,
                                            title = enableTitle,
                                            subtitle = enableSubtitle,
                                            onSuccess = {
                                                viewModel.markUnlocked()
                                                viewModel.setBiometricEnabled(true)
                                            },
                                            onError = { viewModel.setSuppressRelock(false) },
                                        )
                                    } else {
                                        viewModel.setBiometricEnabled(false)
                                    }
                                },
                                onManageCurrencies = { viewModel.openSheet(ActiveSheet.CurrencyPicker) },
                                onRefreshRates = { viewModel.refreshRates() },
                            )
                        }
                    }
                }
            }
        }

        // Active bottom sheet modals
        when (val sheet = state.activeSheet) {
            ActiveSheet.None -> Unit
            ActiveSheet.History -> HistorySheet(
                transactions = state.allTransactions,
                currency = state.selectedCurrency,
                onDismiss = { viewModel.closeSheet() },
                onTransactionClick = { tx ->
                    viewModel.openSheet(ActiveSheet.EditTransaction(tx))
                },
            )
            ActiveSheet.CurrencyPicker -> CurrencyPickerSheet(
                allCurrencies = state.currencies,
                enabledCurrencies = state.enabledCurrencies,
                selectedCurrency = state.selectedCurrency,
                onDismiss = { viewModel.closeSheet() },
                onSelect = { viewModel.selectCurrency(it) },
                onRemoveFromEnabled = { viewModel.removeCurrencyFromQuickSwitch(it) },
                onAddCurrencyClick = { viewModel.openSheet(ActiveSheet.AddCustomCurrency) },
                onRefreshRates = { viewModel.refreshRates() },
                onDeleteCurrency = { viewModel.deleteCurrency(it) },
            )
            ActiveSheet.AddCustomCurrency -> AddCustomCurrencyModal(
                onDismiss = { viewModel.closeSheet() },
                onConfirm = { name, symbol, rate ->
                    viewModel.addCustomCurrency(name, symbol, rate)
                },
            )
            ActiveSheet.AddSpend -> AddSpendModal(
                currency = state.selectedCurrency,
                onDismiss = { viewModel.closeSheet() },
                onConfirm = { name, amount, saveToMenu ->
                    viewModel.addSpend(name, amount, saveToMenu)
                },
            )
            is ActiveSheet.EditSpendOption -> EditSpendOptionModal(
                option = sheet.option,
                currency = state.selectedCurrency,
                onDismiss = { viewModel.closeSheet() },
                onSave = { name, amount ->
                    viewModel.updateSpendOption(sheet.option, name, amount)
                },
                onDelete = { viewModel.deleteSpendOption(sheet.option) },
            )
            ActiveSheet.AddSend -> AddSendModal(
                currency = state.selectedCurrency,
                onDismiss = { viewModel.closeSheet() },
                onConfirm = { name, amount ->
                    viewModel.addSend(name, amount)
                },
            )
            is ActiveSheet.EditTransaction -> EditTransactionModal(
                transaction = sheet.transaction,
                currency = state.selectedCurrency,
                onDismiss = { viewModel.closeSheet() },
                onSave = { name, amount ->
                    viewModel.updateTransaction(sheet.transaction, name, amount)
                },
                onDelete = { viewModel.deleteTransaction(sheet.transaction) },
            )
        }

        val uri = pendingBackupUri
        val action = pendingBackupAction
        if (uri != null && action != null) {
            BackupPassphraseModal(
                action = action,
                targetUri = uri,
                onDismiss = {
                    pendingBackupUri = null
                    pendingBackupAction = null
                },
                onConfirm = { passphrase ->
                    if (action == PendingBackupAction.CREATE_NEW) {
                        viewModel.setupNewBackupFile(uri, passphrase)
                    } else {
                        viewModel.restoreFromBackup(uri, passphrase)
                    }
                    pendingBackupUri = null
                    pendingBackupAction = null
                },
            )
        }
    }
}

private data class NavItem(
    val tab: PastelitoTab,
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String,
)

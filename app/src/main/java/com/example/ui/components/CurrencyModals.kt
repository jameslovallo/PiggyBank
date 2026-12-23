package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CurrencyFormatter
import com.example.data.local.CurrencyEntity
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyPickerSheet(
    allCurrencies: List<CurrencyEntity>,
    enabledCurrencies: List<CurrencyEntity>,
    selectedCurrency: CurrencyEntity,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onRemoveFromEnabled: (String) -> Unit,
    onAddCurrencyClick: () -> Unit,
    onRefreshRates: () -> Unit,
    onDeleteCurrency: (CurrencyEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val trimmedQuery = searchQuery.trim()

    val matchesQuery: (CurrencyEntity) -> Boolean = remember(trimmedQuery) {
        { currency ->
            trimmedQuery.isEmpty() ||
                currency.name.contains(trimmedQuery, ignoreCase = true) ||
                currency.code.contains(trimmedQuery, ignoreCase = true) ||
                currency.symbol.contains(trimmedQuery, ignoreCase = true)
        }
    }

    val enabledCodes = remember(enabledCurrencies) { enabledCurrencies.map { it.code }.toSet() }
    val filteredEnabled = remember(enabledCurrencies, matchesQuery) {
        enabledCurrencies.filter(matchesQuery)
    }
    val filteredAvailable = remember(allCurrencies, enabledCodes, matchesQuery) {
        allCurrencies.filter { it.code !in enabledCodes && matchesQuery(it) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
                .imePadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.modal_manage_currencies),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = onRefreshRates,
                    modifier = Modifier.testTag("refresh_rates_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_rates),
                    )
                }
            }

            Text(
                text = if (enabledCurrencies.size <= 1) {
                    "Select or add a currency below before quick-switching."
                } else {
                    "Tap the header flag to switch between your configured currencies."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, code, or symbol") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("currency_search_clear"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("currency_search_input"),
            )

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = onAddCurrencyClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_custom_currency_button"),
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.modal_add_currency))
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
            ) {
                if (filteredEnabled.isEmpty() && filteredAvailable.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "No currencies match \"$trimmedQuery\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    if (filteredEnabled.isNotEmpty()) {
                        item {
                            Text(
                                text = "Your currencies",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }

                        items(filteredEnabled, key = { "enabled_${it.code}" }) { currency ->
                            val isSelected = currency.code == selectedCurrency.code
                            CurrencyRow(
                                currency = currency,
                                isSelected = isSelected,
                                onClick = {
                                    onSelect(currency.code)
                                    onDismiss()
                                },
                                trailingContent = {
                                    if (currency.isCustom) {
                                        IconButton(onClick = { onDeleteCurrency(currency) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    } else if (currency.code != "USD") {
                                        IconButton(onClick = { onRemoveFromEnabled(currency.code) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Remove ${currency.name}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(end = 8.dp),
                                        )
                                    }
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }

                    if (filteredAvailable.isNotEmpty()) {
                        item {
                            if (filteredEnabled.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                            }
                            Text(
                                text = "All currencies (${filteredAvailable.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }

                        items(filteredAvailable, key = { "avail_${it.code}" }) { currency ->
                            CurrencyRow(
                                currency = currency,
                                isSelected = false,
                                onClick = {
                                    onSelect(currency.code)
                                    onDismiss()
                                },
                                trailingContent = {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = "Add ${currency.name}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrencyRow(
    currency: CurrencyEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    trailingContent: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ) {
                val flag = CurrencyFormatter.flagForCurrency(currency)
                Text(
                    text = if (flag != null) "$flag ${currency.symbol}" else currency.symbol,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Column {
                Text(
                    text = currency.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = when {
                        currency.code == "USD" -> "USD • Base currency"
                        currency.isCustom -> "$1 = ${currency.symbol}${CurrencyFormatter.formatRate(currency.ratePerUsd)} • Custom"
                        else -> "${currency.code} • $1 = ${currency.symbol}${CurrencyFormatter.formatRate(currency.ratePerUsd)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            trailingContent()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCustomCurrencyModal(
    onDismiss: () -> Unit,
    onConfirm: (name: String, symbol: String, ratePerUsd: Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var symbol by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf("") }
    val rateFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(200)
        rateFocusRequester.requestFocus()
    }

    val parsedRate = CurrencyFormatter.parseNumericInput(rateText)
    val canSave = symbol.isNotBlank() && parsedRate != null && parsedRate > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
                .imePadding(),
        ) {
            EditInPlaceModalHeader(
                name = name,
                onNameChange = { name = it },
                placeholder = stringResource(R.string.hint_default_currency_name),
            )

            OutlinedTextField(
                value = rateText,
                onValueChange = { value ->
                    if (value.matches(Regex("^\\d*([.,]\\d{0,6})?$"))) {
                        rateText = value
                    }
                },
                label = { Text(stringResource(R.string.hint_rate)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(rateFocusRequester)
                    .testTag("custom_currency_rate_input"),
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = symbol,
                onValueChange = { if (it.length <= 5) symbol = it },
                label = { Text(stringResource(R.string.hint_symbol)) },
                placeholder = { Text("e.g. ₡, ₩, ★") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (canSave && parsedRate != null) {
                            onConfirm(name, symbol, parsedRate)
                        }
                    },
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_currency_symbol_input"),
            )

            if (canSave && parsedRate != null) {
                Text(
                    text = "Preview: $1.00 = $symbol${CurrencyFormatter.formatRate(parsedRate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        if (parsedRate != null) onConfirm(name, symbol, parsedRate)
                    },
                    enabled = canSave,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("modal_save_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(stringResource(R.string.action_add))
                }
            }
        }
    }
}

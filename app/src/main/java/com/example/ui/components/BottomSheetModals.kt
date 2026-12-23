package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CurrencyFormatter
import com.example.data.local.CurrencyEntity
import com.example.data.local.SpendOptionEntity
import com.example.data.local.TransactionEntity
import kotlinx.coroutines.delay

/**
 * Edit-in-place style modal header for directly editing an item's name.
 */
@Composable
fun EditInPlaceModalHeader(
    name: String,
    onNameChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.cd_edit_name),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        BasicTextField(
            value = name,
            onValueChange = onNameChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("modal_name_input"),
            decorationBox = { innerTextField ->
                if (name.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
                innerTextField()
            },
        )
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("modal_delete_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSpendModal(
    currency: CurrencyEntity,
    onDismiss: () -> Unit,
    onConfirm: (name: String, amount: Double, saveToMenu: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var saveToMenu by remember { mutableStateOf(true) }
    val amountFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(200)
        amountFocusRequester.requestFocus()
    }

    val parsedAmount = CurrencyFormatter.parseNumericInput(amountText)
    val canSave = parsedAmount != null && parsedAmount > 0.0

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
                placeholder = if (saveToMenu) {
                    stringResource(R.string.hint_default_item_name)
                } else {
                    "Custom spend"
                },
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
            ) {
                SegmentedButton(
                    selected = saveToMenu,
                    onClick = { saveToMenu = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("spend_mode_menu"),
                ) {
                    Text(stringResource(R.string.mode_menu))
                }
                SegmentedButton(
                    selected = !saveToMenu,
                    onClick = { saveToMenu = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("spend_mode_custom"),
                ) {
                    Text(stringResource(R.string.mode_custom))
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { value ->
                    if (value.matches(Regex("^\\d*([.,]\\d{0,2})?$"))) {
                        amountText = value
                    }
                },
                label = { Text(stringResource(R.string.hint_amount)) },
                prefix = { Text("${currency.symbol} ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (canSave && parsedAmount != null) {
                            onConfirm(name, parsedAmount, saveToMenu)
                        }
                    },
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(amountFocusRequester)
                    .testTag("modal_amount_input"),
            )

            if (!saveToMenu) {
                Text(
                    text = "Deducted immediately from balance without saving to menu.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        if (parsedAmount != null) onConfirm(name, parsedAmount, saveToMenu)
                    },
                    enabled = canSave,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("modal_save_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(if (saveToMenu) stringResource(R.string.action_save) else "Spend")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSpendOptionModal(
    option: SpendOptionEntity,
    currency: CurrencyEntity,
    onDismiss: () -> Unit,
    onSave: (name: String, amount: Double) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(option.id) { mutableStateOf(option.name) }
    var amountText by remember(option.id, currency.code) {
        mutableStateOf(CurrencyFormatter.formatEditableAmount(option.amountUsd, currency))
    }
    val amountFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(200)
        amountFocusRequester.requestFocus()
    }

    val parsedAmount = CurrencyFormatter.parseNumericInput(amountText)
    val canSave = parsedAmount != null && parsedAmount > 0.0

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
                placeholder = stringResource(R.string.hint_default_item_name),
                onDelete = onDelete,
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { value ->
                    if (value.matches(Regex("^\\d*([.,]\\d{0,2})?$"))) {
                        amountText = value
                    }
                },
                label = { Text(stringResource(R.string.hint_amount)) },
                prefix = { Text("${currency.symbol} ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (canSave && parsedAmount != null) onSave(name, parsedAmount)
                    },
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(amountFocusRequester)
                    .testTag("modal_amount_input"),
            )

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
                    onClick = { if (parsedAmount != null) onSave(name, parsedAmount) },
                    enabled = canSave,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("modal_save_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSendModal(
    currency: CurrencyEntity,
    onDismiss: () -> Unit,
    onConfirm: (name: String, amount: Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    val amountFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(200)
        amountFocusRequester.requestFocus()
    }

    val parsedAmount = CurrencyFormatter.parseNumericInput(amountText)
    val canSave = parsedAmount != null && parsedAmount > 0.0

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
                placeholder = stringResource(R.string.hint_default_send_name),
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { value ->
                    if (value.matches(Regex("^\\d*([.,]\\d{0,2})?$"))) {
                        amountText = value
                    }
                },
                label = { Text(stringResource(R.string.hint_amount)) },
                prefix = { Text("${currency.symbol} ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (canSave && parsedAmount != null) onConfirm(name, parsedAmount)
                    },
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(amountFocusRequester)
                    .testTag("modal_amount_input"),
            )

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
                    onClick = { if (parsedAmount != null) onConfirm(name, parsedAmount) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionModal(
    transaction: TransactionEntity,
    currency: CurrencyEntity,
    onDismiss: () -> Unit,
    onSave: (name: String, amount: Double) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(transaction.id) { mutableStateOf(transaction.name) }
    var amountText by remember(transaction.id, currency.code) {
        mutableStateOf(CurrencyFormatter.formatEditableAmount(transaction.amountUsd, currency))
    }
    val amountFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(200)
        amountFocusRequester.requestFocus()
    }

    val parsedAmount = CurrencyFormatter.parseNumericInput(amountText)
    val canSave = parsedAmount != null && parsedAmount > 0.0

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
                placeholder = transaction.name,
                onDelete = onDelete,
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { value ->
                    if (value.matches(Regex("^\\d*([.,]\\d{0,2})?$"))) {
                        amountText = value
                    }
                },
                label = { Text(stringResource(R.string.hint_amount)) },
                prefix = { Text("${currency.symbol} ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (canSave && parsedAmount != null) onSave(name, parsedAmount)
                    },
                ),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(amountFocusRequester)
                    .testTag("modal_amount_input"),
            )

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
                    onClick = { if (parsedAmount != null) onSave(name, parsedAmount) },
                    enabled = canSave,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("modal_save_button"),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

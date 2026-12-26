package com.paisaflow.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.data.sms.TransactionCategorizer
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CoralDepth
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.EmeraldDepth
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.SurfaceElevated
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextMuted
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary
import com.paisaflow.app.ui.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailSheet(
    transaction: MoneyTransaction,
    onDismiss: () -> Unit,
    onSaveDetails: (String, FlowCategory, String?, Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var merchant by remember(transaction.id) { mutableStateOf(transaction.merchant) }
    var selectedCategory by remember(transaction.id) { mutableStateOf(transaction.category) }
    var note by remember(transaction.id) { mutableStateOf(transaction.note.orEmpty()) }
    var rememberRule by remember(transaction.id) { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                CategoryBadge3D(category = selectedCategory, size = 50.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Formatters.formatSignedInr(
                            transaction.amount,
                            transaction.type == TransactionType.CREDIT
                        ),
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (transaction.type == TransactionType.CREDIT) EmeraldPrimary else CoralExpense,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = Formatters.formatDateTime(transaction.timestampMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Metadata chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetaTag(transaction.paymentMode.label)
                transaction.bankName?.let { MetaTag(it) }
                transaction.accountMask?.let { MetaTag("A/C $it") }
                MetaTag(transaction.source.label)
                transaction.referenceId?.let { MetaTag("Ref $it") }
                transaction.balanceAfter?.let { MetaTag("Bal ${Formatters.formatInr(it)}") }
            }

            Spacer(Modifier.height(18.dp))

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Merchant / Label") },
                singleLine = true,
                colors = paisaTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )
            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowCategory.entries.forEach { category ->
                    Paisa3DPillButton(
                        label = category.shortName,
                        selected = selectedCategory == category,
                        leadingIcon = category.icon(),
                        accentColor = category.color(),
                        accentDepth = category.depthColor(),
                        onClick = { selectedCategory = category }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceCard)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Remember for future SMS",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Auto-tag matching \"${merchant.ifBlank { transaction.merchant }}\" messages",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = rememberRule,
                    onCheckedChange = { rememberRule = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SurfaceInset,
                        checkedTrackColor = EmeraldPrimary
                    )
                )
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                colors = paisaTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!transaction.rawSms.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceInset)
                        .border(1.dp, BorderSubtle.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "ORIGINAL SMS${transaction.sender?.let { " · $it" }.orEmpty()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = transaction.rawSms,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Paisa3DButton(
                    text = "Delete",
                    onClick = onDelete,
                    icon = Icons.Rounded.Delete,
                    palette = Button3DPalette.Coral,
                    modifier = Modifier.weight(0.42f)
                )
                Paisa3DButton(
                    text = "Save Category",
                    onClick = {
                        val safeMerchant = merchant.trim().ifBlank { transaction.merchant }
                        onSaveDetails(safeMerchant, selectedCategory, note, rememberRule)
                    },
                    icon = Icons.Rounded.Check,
                    palette = Button3DPalette.Emerald,
                    modifier = Modifier.weight(0.58f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddManualTransactionSheet(
    onDismiss: () -> Unit,
    onAdd: (MoneyTransaction) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(TransactionType.DEBIT) }
    var amountText by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FlowCategory.FOOD) }
    var mode by remember { mutableStateOf(PaymentMode.UPI) }

    val parsedAmount = amountText.replace(",", "").toDoubleOrNull()
    val canSubmit = parsedAmount != null && parsedAmount > 0.0 && merchant.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Add Money Flow",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Log a cash or offline transaction manually",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Paisa3DPillButton(
                    label = "Expense",
                    selected = type == TransactionType.DEBIT,
                    leadingIcon = Icons.Rounded.ArrowUpward,
                    accentColor = CoralExpense,
                    accentDepth = CoralDepth,
                    onClick = {
                        type = TransactionType.DEBIT
                        if (category.isIncomeDefault) category = FlowCategory.FOOD
                    },
                    modifier = Modifier.weight(1f)
                )
                Paisa3DPillButton(
                    label = "Income",
                    selected = type == TransactionType.CREDIT,
                    leadingIcon = Icons.Rounded.ArrowDownward,
                    accentColor = EmeraldPrimary,
                    accentDepth = EmeraldDepth,
                    onClick = {
                        type = TransactionType.CREDIT
                        if (!category.isIncomeDefault) category = FlowCategory.SALARY
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                colors = paisaTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = merchant,
                onValueChange = { input ->
                    merchant = input
                    if (input.length >= 3) {
                        val auto = TransactionCategorizer.categorize(input, input, type)
                        if (auto != FlowCategory.OTHER) category = auto
                    }
                },
                label = { Text("Merchant / Source") },
                singleLine = true,
                colors = paisaTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(14.dp))

            Text("Category", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowCategory.entries.forEach { cat ->
                    Paisa3DPillButton(
                        label = cat.shortName,
                        selected = category == cat,
                        leadingIcon = cat.icon(),
                        accentColor = cat.color(),
                        accentDepth = cat.depthColor(),
                        onClick = { category = cat }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text("Payment Mode", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    PaymentMode.UPI,
                    PaymentMode.CASH,
                    PaymentMode.CREDIT_CARD,
                    PaymentMode.DEBIT_CARD,
                    PaymentMode.BANK_TRANSFER
                ).forEach { pm ->
                    Paisa3DPillButton(
                        label = pm.label,
                        selected = mode == pm,
                        onClick = { mode = pm }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                colors = paisaTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(20.dp))

            Paisa3DButton(
                text = if (type == TransactionType.CREDIT) "Add Income" else "Add Expense",
                onClick = {
                    val amt = parsedAmount ?: return@Paisa3DButton
                    onAdd(
                        MoneyTransaction(
                            amount = amt,
                            type = type,
                            merchant = merchant.trim(),
                            category = category,
                            paymentMode = mode,
                            bankName = null,
                            accountMask = null,
                            referenceId = null,
                            balanceAfter = null,
                            timestampMillis = System.currentTimeMillis(),
                            source = TransactionSource.MANUAL,
                            note = note.trim().ifBlank { null }
                        )
                    )
                },
                icon = Icons.Rounded.Add,
                palette = if (type == TransactionType.CREDIT) Button3DPalette.Emerald else Button3DPalette.Coral,
                enabled = canSubmit,
                shimmer = canSubmit,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MetaTag(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
fun paisaTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = EmeraldPrimary,
    unfocusedBorderColor = BorderSubtle,
    focusedLabelColor = EmeraldPrimary,
    unfocusedLabelColor = TextSecondary,
    cursorColor = EmeraldPrimary,
    focusedContainerColor = SurfaceInset,
    unfocusedContainerColor = SurfaceInset
)

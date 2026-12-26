package com.paisaflow.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.ui.components.Button3DPalette
import com.paisaflow.app.ui.components.ElevatedCard3D
import com.paisaflow.app.ui.components.Paisa3DIconButton
import com.paisaflow.app.ui.components.Paisa3DPillButton
import com.paisaflow.app.ui.components.TransactionRowCard
import com.paisaflow.app.ui.components.color
import com.paisaflow.app.ui.components.depthColor
import com.paisaflow.app.ui.components.icon
import com.paisaflow.app.ui.components.paisaTextFieldColors
import com.paisaflow.app.ui.state.PaisaFlowUiState
import com.paisaflow.app.ui.theme.CoralDepth
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.CyanAccent
import com.paisaflow.app.ui.theme.CyanDepth
import com.paisaflow.app.ui.theme.EmeraldDepth
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary
import com.paisaflow.app.ui.util.Formatters

@Composable
fun TransactionsScreen(
    state: PaisaFlowUiState,
    selectedCategory: FlowCategory?,
    selectedType: TransactionType?,
    voiceSearchText: String? = null,
    onConsumeVoiceSearch: () -> Unit = {},
    onStartVoiceSearch: () -> Unit = {},
    onSelectCategory: (FlowCategory?) -> Unit,
    onSelectType: (TransactionType?) -> Unit,
    onOpenTransaction: (MoneyTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(voiceSearchText) {
        if (!voiceSearchText.isNullOrBlank()) {
            searchQuery = voiceSearchText
            onConsumeVoiceSearch()
        }
    }

    val filtered = remember(state.transactions, selectedCategory, selectedType, searchQuery) {
        val q = searchQuery.trim().lowercase()
        state.transactions.filter { txn ->
            val matchType = selectedType == null || txn.type == selectedType
            val matchCategory = selectedCategory == null || txn.category == selectedCategory
            val matchSearch = q.isEmpty() ||
                txn.merchant.lowercase().contains(q) ||
                txn.category.displayName.lowercase().contains(q) ||
                (txn.bankName?.lowercase()?.contains(q) == true) ||
                (txn.rawSms?.lowercase()?.contains(q) == true)
            matchType && matchCategory && matchSearch
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { Formatters.formatDateHeader(it.timestampMillis) }
    }

    val filteredTotal = remember(filtered) {
        filtered.sumOf { if (it.type == TransactionType.CREDIT) it.amount else -it.amount }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "All Transactions",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "${filtered.size} items · Net ${Formatters.formatInr(filteredTotal)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search merchant, bank, category…") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = TextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = paisaTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    Paisa3DIconButton(
                        icon = Icons.Rounded.Mic,
                        contentDescription = "Voice search",
                        onClick = onStartVoiceSearch,
                        size = 46.dp,
                        depth = 4.dp,
                        palette = Button3DPalette.Cyan
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Paisa3DPillButton(
                        label = "All",
                        selected = selectedType == null,
                        accentColor = CyanAccent,
                        accentDepth = CyanDepth,
                        onClick = { onSelectType(null) }
                    )
                    Paisa3DPillButton(
                        label = "Expense",
                        selected = selectedType == TransactionType.DEBIT,
                        leadingIcon = Icons.Rounded.ArrowUpward,
                        accentColor = CoralExpense,
                        accentDepth = CoralDepth,
                        onClick = {
                            onSelectType(
                                if (selectedType == TransactionType.DEBIT) null else TransactionType.DEBIT
                            )
                        }
                    )
                    Paisa3DPillButton(
                        label = "Income",
                        selected = selectedType == TransactionType.CREDIT,
                        leadingIcon = Icons.Rounded.ArrowDownward,
                        accentColor = EmeraldPrimary,
                        accentDepth = EmeraldDepth,
                        onClick = {
                            onSelectType(
                                if (selectedType == TransactionType.CREDIT) null else TransactionType.CREDIT
                            )
                        }
                    )
                }
            }
        }

        // Scrollable 3D category filter chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Paisa3DPillButton(
                        label = "All Categories",
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) }
                    )
                }
                items(FlowCategory.entries) { category ->
                    Paisa3DPillButton(
                        label = category.shortName,
                        selected = selectedCategory == category,
                        leadingIcon = category.icon(),
                        accentColor = category.color(),
                        accentDepth = category.depthColor(),
                        onClick = {
                            onSelectCategory(if (selectedCategory == category) null else category)
                        }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ElevatedCard3D(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No matching transactions",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Try clearing filters or syncing your SMS messages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            grouped.forEach { (header, txns) ->
                item(key = "header_$header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                        val dayNet = txns.sumOf {
                            if (it.type == TransactionType.CREDIT) it.amount else -it.amount
                        }
                        Text(
                            text = Formatters.formatSignedInr(kotlin.math.abs(dayNet), dayNet >= 0),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (dayNet >= 0) EmeraldPrimary else CoralExpense
                        )
                    }
                }
                items(txns, key = { it.id }) { txn ->
                    TransactionRowCard(
                        transaction = txn,
                        onClick = { onOpenTransaction(txn) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

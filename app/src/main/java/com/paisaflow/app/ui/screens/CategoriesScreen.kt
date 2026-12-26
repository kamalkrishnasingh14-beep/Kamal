package com.paisaflow.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.ui.components.Button3DPalette
import com.paisaflow.app.ui.components.CategoryBadge3D
import com.paisaflow.app.ui.components.CategoryDonutChart
import com.paisaflow.app.ui.components.ElevatedCard3D
import com.paisaflow.app.ui.components.Paisa3DIconButton
import com.paisaflow.app.ui.components.Paisa3DPillButton
import com.paisaflow.app.ui.components.color
import com.paisaflow.app.ui.state.PaisaFlowUiState
import com.paisaflow.app.ui.theme.CoralDepth
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.EmeraldDepth
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextMuted
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary
import com.paisaflow.app.ui.util.Formatters

@Composable
fun CategoriesScreen(
    state: PaisaFlowUiState,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenCategory: (FlowCategory, TransactionType) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(TransactionType.DEBIT) }
    val summary = state.monthlySummary
    val breakdown = if (mode == TransactionType.DEBIT) summary.expenseByCategory else summary.incomeByCategory
    val totalAmount = if (mode == TransactionType.DEBIT) summary.totalExpense else summary.totalIncome

    val modeTotals = remember(state.monthTransactions, mode) {
        state.monthTransactions
            .filter { it.type == mode }
            .groupBy { it.paymentMode }
            .mapValues { (_, list) -> list.sumOf { it.amount } to list.size }
            .entries
            .sortedByDescending { it.value.first }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Categories",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = Formatters.formatMonthLabel(state.selectedYear, state.selectedMonth),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Paisa3DIconButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "Previous month",
                        onClick = onPrevMonth,
                        size = 38.dp,
                        depth = 3.dp,
                        palette = Button3DPalette.Slate
                    )
                    Paisa3DIconButton(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = "Next month",
                        onClick = onNextMonth,
                        size = 38.dp,
                        depth = 3.dp,
                        palette = Button3DPalette.Slate
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Paisa3DPillButton(
                    label = "Expenses",
                    selected = mode == TransactionType.DEBIT,
                    leadingIcon = Icons.Rounded.ArrowUpward,
                    accentColor = CoralExpense,
                    accentDepth = CoralDepth,
                    onClick = { mode = TransactionType.DEBIT },
                    modifier = Modifier.weight(1f)
                )
                Paisa3DPillButton(
                    label = "Income",
                    selected = mode == TransactionType.CREDIT,
                    leadingIcon = Icons.Rounded.ArrowDownward,
                    accentColor = EmeraldPrimary,
                    accentDepth = EmeraldDepth,
                    onClick = { mode = TransactionType.CREDIT },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            ElevatedCard3D {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CategoryDonutChart(
                        items = breakdown,
                        totalAmount = totalAmount,
                        centerLabel = if (mode == TransactionType.DEBIT) "Total Spent" else "Total Received"
                    )
                }
            }
        }

        if (breakdown.isEmpty()) {
            item {
                ElevatedCard3D {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No ${mode.label.lowercase()} data yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Sync SMS messages or paste a transaction SMS to see automatic categorization.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(breakdown, key = { it.category.id }) { item ->
                val sharePct = (item.shareFraction * 100).toInt()
                val progress by animateFloatAsState(
                    targetValue = item.shareFraction.coerceIn(0.03f, 1f),
                    animationSpec = tween(600),
                    label = "prog_${item.category.id}"
                )
                ElevatedCard3D(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { onOpenCategory(item.category, mode) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadge3D(category = item.category, size = 46.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.category.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = Formatters.formatInr(item.totalAmount),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${item.count} ${if (item.count == 1) "txn" else "txns"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = "$sharePct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = item.category.color()
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceInset)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .height(7.dp)
                                        .clip(CircleShape)
                                        .background(item.category.color())
                                )
                            }
                        }
                    }
                }
            }
        }

        if (modeTotals.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "By Payment Mode",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }
            item {
                ElevatedCard3D {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        modeTotals.forEach { (pm, pair) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = pm.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${pair.second} ${if (pair.second == 1) "payment" else "payments"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                Text(
                                    text = Formatters.formatInr(pair.first),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (mode == TransactionType.DEBIT) CoralExpense else EmeraldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

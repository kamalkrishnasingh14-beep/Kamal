package com.paisaflow.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.ui.components.Button3DPalette
import com.paisaflow.app.ui.components.CategoryBadge3D
import com.paisaflow.app.ui.components.ElevatedCard3D
import com.paisaflow.app.ui.components.Paisa3DButton
import com.paisaflow.app.ui.components.Paisa3DIconButton
import com.paisaflow.app.ui.components.TransactionRowCard
import com.paisaflow.app.ui.components.color
import com.paisaflow.app.ui.state.PaisaFlowUiState
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.CoralSoft
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.EmeraldSoft
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextMuted
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary
import com.paisaflow.app.ui.util.Formatters

@Composable
fun HomeScreen(
    state: PaisaFlowUiState,
    isAppLockEnabled: Boolean,
    hideBalances: Boolean,
    touchToSpeakEnabled: Boolean,
    onToggleHideBalances: () -> Unit,
    onToggleTouchToSpeak: () -> Unit,
    onSpeakText: (String) -> Unit,
    onOpenProtection: () -> Unit,
    onSyncSms: () -> Unit,
    onImportCsv: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenMessages: () -> Unit,
    onAddManual: () -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenTransaction: (MoneyTransaction) -> Unit,
    onOpenCategory: (FlowCategory) -> Unit,
    onSeeAllTransactions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = state.monthlySummary
    val totalVolume = (summary.totalIncome + summary.totalExpense).coerceAtLeast(1.0)
    val incomeRatioTarget = if (summary.totalIncome + summary.totalExpense > 0.0) {
        (summary.totalIncome / totalVolume).toFloat().coerceIn(0f, 1f)
    } else {
        0.5f
    }
    val incomeRatio by animateFloatAsState(
        targetValue = incomeRatioTarget,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "flow_ratio"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF56F2BC), EmeraldPrimary))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CurrencyRupee,
                        contentDescription = "PaisaFlow",
                        tint = Color(0xFF042217),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PaisaFlow",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = when {
                            isAppLockEnabled -> "Protected · PIN lock active"
                            state.isSmsInboxEnabled && state.hasSmsPermission -> "SMS auto-sync active"
                            !state.isSmsInboxEnabled -> "Play-Protect-safe · On-device"
                            else -> "Tap Sync to read SMS flow"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isAppLockEnabled || state.hasSmsPermission || !state.isSmsInboxEnabled) EmeraldPrimary else TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Paisa3DIconButton(
                        icon = Icons.Rounded.RecordVoiceOver,
                        contentDescription = if (touchToSpeakEnabled) "Turn off touch to speak" else "Turn on touch to speak",
                        onClick = onToggleTouchToSpeak,
                        size = 38.dp,
                        depth = 3.dp,
                        palette = if (touchToSpeakEnabled) Button3DPalette.Cyan else Button3DPalette.Slate
                    )
                    Paisa3DIconButton(
                        icon = if (hideBalances) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (hideBalances) "Show balances" else "Hide balances",
                        onClick = onToggleHideBalances,
                        size = 38.dp,
                        depth = 3.dp,
                        palette = Button3DPalette.Slate
                    )
                    Paisa3DIconButton(
                        icon = Icons.Rounded.Shield,
                        contentDescription = "App protection",
                        onClick = onOpenProtection,
                        size = 38.dp,
                        depth = 3.dp,
                        palette = if (isAppLockEnabled) Button3DPalette.Emerald else Button3DPalette.Amber
                    )
                    Paisa3DIconButton(
                        icon = Icons.Rounded.Sync,
                        contentDescription = if (state.isSmsInboxEnabled) "Sync SMS" else "Refresh transactions",
                        onClick = onSyncSms,
                        size = 38.dp,
                        depth = 3.dp,
                        palette = Button3DPalette.Emerald
                    )
                }
            }
        }

        // Month selector + Hero Money Flow Card
        item {
            ElevatedCard3D(
                modifier = if (touchToSpeakEnabled && !hideBalances) {
                    Modifier.clickable {
                        onSpeakText(
                            "For ${Formatters.formatMonthLabel(state.selectedYear, state.selectedMonth)}, net flow is ${Formatters.formatInr(summary.netFlow)}. Income ${Formatters.formatInr(summary.totalIncome)}, expense ${Formatters.formatInr(summary.totalExpense)} across ${summary.transactionCount} transactions."
                        )
                    }
                } else {
                    Modifier
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0x3310E59B), Color.Transparent),
                                radius = 560f
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Paisa3DIconButton(
                            icon = Icons.Rounded.ChevronLeft,
                            contentDescription = "Previous month",
                            onClick = onPrevMonth,
                            size = 36.dp,
                            depth = 3.dp,
                            palette = Button3DPalette.Slate
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = Formatters.formatMonthLabel(state.selectedYear, state.selectedMonth),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${summary.transactionCount} transactions",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Paisa3DIconButton(
                            icon = Icons.Rounded.ChevronRight,
                            contentDescription = "Next month",
                            onClick = onNextMonth,
                            size = 36.dp,
                            depth = 3.dp,
                            palette = Button3DPalette.Slate
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = "NET MONEY FLOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (hideBalances) "₹•••••" else Formatters.formatInr(summary.netFlow),
                        style = MaterialTheme.typography.displaySmall,
                        color = if (summary.netFlow >= 0) TextPrimary else CoralExpense
                    )

                    Spacer(Modifier.height(14.dp))

                    // Inflow / Outflow ratio bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(SurfaceInset)
                    ) {
                        if (summary.totalIncome + summary.totalExpense > 0.0) {
                            Box(
                                modifier = Modifier
                                    .weight(incomeRatio.coerceAtLeast(0.02f))
                                    .height(10.dp)
                                    .background(EmeraldPrimary)
                            )
                            Box(
                                modifier = Modifier
                                    .weight((1f - incomeRatio).coerceAtLeast(0.02f))
                                    .height(10.dp)
                                    .background(CoralExpense)
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowStatPill(
                            label = "Money In",
                            value = if (hideBalances) "₹••••" else Formatters.formatInr(summary.totalIncome),
                            accent = EmeraldPrimary,
                            bg = EmeraldSoft,
                            isIncome = true,
                            modifier = Modifier.weight(1f)
                        )
                        FlowStatPill(
                            label = "Money Out",
                            value = if (hideBalances) "₹••••" else Formatters.formatInr(summary.totalExpense),
                            accent = CoralExpense,
                            bg = CoralSoft,
                            isIncome = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Tactile 3D Quick Action Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Paisa3DButton(
                    text = if (state.isScanningSms) "Working…" else "Upload File",
                    onClick = if (state.isSmsInboxEnabled) onSyncSms else onImportCsv,
                    icon = Icons.Rounded.UploadFile,
                    palette = Button3DPalette.Emerald,
                    loading = state.isScanningSms,
                    shimmer = true,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1.05f)
                )
                Paisa3DButton(
                    text = "Ask AI",
                    onClick = onOpenAssistant,
                    icon = Icons.Rounded.AutoAwesome,
                    palette = Button3DPalette.Cyan,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier.weight(0.9f)
                )
                Paisa3DButton(
                    text = "Add",
                    onClick = onAddManual,
                    icon = Icons.Rounded.Add,
                    palette = Button3DPalette.Slate,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier.weight(0.75f)
                )
            }
        }

        // Permission callout only in fullSms flavor when READ_SMS isn't granted yet
        if (state.isSmsInboxEnabled && !state.hasSmsPermission) {
            item {
                ElevatedCard3D {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(EmeraldSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sms,
                                contentDescription = null,
                                tint = EmeraldPrimary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fetch Flow From SMS",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "100% on-device parsing for HDFC, SBI, ICICI, Axis, UPI & cards.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Paisa3DButton(
                            text = "Allow",
                            onClick = onSyncSms,
                            palette = Button3DPalette.Amber,
                            depth = 4.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }

        // Top Spending Categories
        if (summary.expenseByCategory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Top Categories",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Auto-tagged",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary
                    )
                }
            }

            item {
                ElevatedCard3D {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        summary.expenseByCategory.take(4).forEach { item ->
                            val animatedShare by animateFloatAsState(
                                targetValue = item.shareFraction.coerceIn(0.03f, 1f),
                                animationSpec = tween(650),
                                label = "cat_bar_${item.category.id}"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenCategory(item.category) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryBadge3D(category = item.category, size = 38.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.category.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (hideBalances) "₹••••" else Formatters.formatInr(item.totalAmount),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary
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
                                                .fillMaxWidth(animatedShare)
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
            }
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Flow",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                if (state.monthTransactions.isNotEmpty()) {
                    Text(
                        text = "See all",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldPrimary,
                        modifier = Modifier.clickable { onSeeAllTransactions() }
                    )
                }
            }
        }

        if (state.monthTransactions.isEmpty()) {
            item {
                ElevatedCard3D {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No transactions for this month yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Sync your SMS inbox to auto-detect credits, debits, and categories, or try pasting a bank SMS in the Messages tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(16.dp))
                        Paisa3DButton(
                            text = "Open SMS Scanner",
                            onClick = onOpenMessages,
                            icon = Icons.Rounded.Sms,
                            palette = Button3DPalette.Emerald,
                            shimmer = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            items(state.monthTransactions.take(8), key = { it.id }) { txn ->
                TransactionRowCard(
                    transaction = txn,
                    onClick = { onOpenTransaction(txn) }
                )
            }
        }
    }
}

@Composable
private fun FlowStatPill(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    isIncome: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceInset)
            .border(1.dp, BorderSubtle.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

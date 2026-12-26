package com.paisaflow.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.data.sms.SampleMessages
import com.paisaflow.app.data.sms.StatementFormat
import com.paisaflow.app.data.sms.SupportedBanks
import com.paisaflow.app.ui.components.Button3DPalette
import com.paisaflow.app.ui.components.CategoryBadge3D
import com.paisaflow.app.ui.components.ElevatedCard3D
import com.paisaflow.app.ui.components.Paisa3DButton
import com.paisaflow.app.ui.components.Paisa3DPillButton
import com.paisaflow.app.ui.components.color
import com.paisaflow.app.ui.components.paisaTextFieldColors
import com.paisaflow.app.ui.state.PaisaFlowUiState
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.CyanAccent
import com.paisaflow.app.ui.theme.CyanSoft
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.EmeraldSoft
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextMuted
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary
import com.paisaflow.app.ui.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessagesScreen(
    state: PaisaFlowUiState,
    selectedBank: String,
    sharedText: String?,
    onSelectBank: (String) -> Unit,
    onConsumeSharedText: () -> Unit,
    onRequestPermission: () -> Unit,
    onScanInbox: () -> Unit,
    onImportStatement: () -> Unit,
    onToggleAutoCapture: (Boolean) -> Unit,
    onPreviewSms: (String, String) -> MoneyTransaction?,
    onPreviewCsv: (String) -> List<MoneyTransaction>,
    onImportCsvText: (String) -> Unit,
    onSaveParsedSms: (MoneyTransaction) -> Unit,
    onDeleteRule: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var senderInput by remember { mutableStateOf("AD-HDFCBK") }
    var smsBodyInput by remember { mutableStateOf("") }

    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            smsBodyInput = sharedText
            onConsumeSharedText()
        }
    }

    val batchPreview = remember(smsBodyInput, state.rules) {
        if (smsBodyInput.isBlank()) emptyList() else onPreviewCsv(smsBodyInput)
    }

    val smsPreview = remember(senderInput, smsBodyInput, state.rules, batchPreview) {
        if (smsBodyInput.isBlank() || batchPreview.isNotEmpty()) null else onPreviewSms(senderInput, smsBodyInput)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Statements & Import",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Upload multi-bank statements in CSV, Excel (.xlsx), TSV, OFX, or JSON",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Play-Protect-safe Privacy Banner
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(EmeraldSoft)
                    .border(1.dp, EmeraldPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (state.isSmsInboxEnabled) Icons.Rounded.Lock else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (state.isSmsInboxEnabled) {
                        "100% on-device parsing. Your statements & SMS never leave your phone."
                    } else {
                        "Play-Protect-safe · Zero SMS or storage permissions. All parsing is 100% on-device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Multi-Bank & Multi-Format Upload Card
        item {
            ElevatedCard3D {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(EmeraldSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalance,
                                contentDescription = null,
                                tint = EmeraldPrimary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Upload Bank Statement",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Auto-fetches transactions, detects bank & categorizes instantly",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    // Format badges
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatementFormat.entries.forEach { fmt ->
                            Text(
                                text = "${fmt.label} (${fmt.extensions})",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CyanSoft)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Select Bank (or keep Auto-Detect)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SupportedBanks.list) { bank ->
                            Paisa3DPillButton(
                                label = bank,
                                selected = selectedBank == bank,
                                onClick = { onSelectBank(bank) }
                            )
                        }
                    }

                    Paisa3DButton(
                        text = if (state.isScanningSms) "Processing Statement…" else "Upload CSV / Excel / OFX / JSON",
                        onClick = onImportStatement,
                        icon = Icons.Rounded.UploadFile,
                        palette = Button3DPalette.Emerald,
                        loading = state.isScanningSms,
                        shimmer = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Tip: If your phone has no file picker, open the statement in Files, WhatsApp, Gmail, or Drive → Share → PaisaFlow.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    state.lastScanSummary?.let { s ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScanMetricBox("Rows", "${s.totalMessagesRead}", Modifier.weight(1f))
                            ScanMetricBox("Added", "${s.newlyAdded}", Modifier.weight(1f))
                            ScanMetricBox("Dupes", "${s.duplicatesSkipped}", Modifier.weight(1f))
                            ScanMetricBox("Skipped", "${s.ignoredNonFinancial}", Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Uploaded Statements History (Multi-bank log)
        if (state.statementImports.isNotEmpty()) {
            item {
                Text(
                    text = "Uploaded Statements (${state.statementImports.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }
            items(state.statementImports.take(8), key = { it.id }) { rec ->
                ElevatedCard3D {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceInset),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${rec.bankName} · ${rec.formatLabel} · ${Formatters.formatDateHeader(rec.importedAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = "+${rec.addedCount}",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Share Mode card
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
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CyanSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = CyanAccent
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Share Mode (Files / Messages / UPI Apps)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Share any CSV, Excel (.xlsx), OFX, JSON statement or bank SMS from Files, WhatsApp, Gmail, Drive, or Messages → PaisaFlow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Live SMS Scanner Card (fullSms flavor only)
        if (state.isSmsInboxEnabled) {
            item {
                ElevatedCard3D {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (state.hasSmsPermission) Icons.Rounded.CheckCircle else Icons.Rounded.Sms,
                                contentDescription = null,
                                tint = if (state.hasSmsPermission) EmeraldPrimary else TextSecondary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (state.hasSmsPermission) "SMS Access Granted" else "SMS Inbox Scanner",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Paisa3DButton(
                            text = if (state.hasSmsPermission) "Scan SMS Inbox Now" else "Grant SMS Access",
                            onClick = if (state.hasSmsPermission) onScanInbox else onRequestPermission,
                            icon = if (state.hasSmsPermission) Icons.Rounded.Sync else Icons.Rounded.Sms,
                            palette = if (state.hasSmsPermission) Button3DPalette.Emerald else Button3DPalette.Amber,
                            loading = state.isScanningSms,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceInset)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Live Auto-Capture", style = MaterialTheme.typography.labelLarge, color = TextPrimary, modifier = Modifier.weight(1f))
                            Switch(
                                checked = state.autoCaptureEnabled,
                                onCheckedChange = onToggleAutoCapture,
                                colors = SwitchDefaults.colors(checkedThumbColor = SurfaceInset, checkedTrackColor = EmeraldPrimary)
                            )
                        }
                    }
                }
            }
        }

        // Paste SMS / CSV / TSV / OFX / JSON Mode
        item {
            ElevatedCard3D {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Paste SMS, CSV, OFX or JSON",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "Paste a bank/UPI SMS or multi-line statement data directly (no file picker needed).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SampleMessages.samples) { sample ->
                            Paisa3DPillButton(
                                label = sample.label,
                                selected = smsBodyInput == sample.body,
                                onClick = {
                                    senderInput = sample.sender
                                    smsBodyInput = sample.body
                                }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = senderInput,
                        onValueChange = { senderInput = it },
                        label = { Text("Sender ID (for SMS)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = paisaTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = smsBodyInput,
                        onValueChange = { smsBodyInput = it },
                        label = { Text("SMS or Statement Data") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(12.dp),
                        colors = paisaTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (smsBodyInput.isNotBlank()) {
                        if (batchPreview.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceInset)
                                    .border(1.dp, EmeraldPrimary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Detected ${batchPreview.size} transactions ready to import",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmeraldPrimary
                                )
                                Paisa3DButton(
                                    text = "Import All ${batchPreview.size} Transactions",
                                    onClick = {
                                        onImportCsvText(smsBodyInput)
                                        smsBodyInput = ""
                                    },
                                    icon = Icons.Rounded.Save,
                                    palette = Button3DPalette.Emerald,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else if (smsPreview != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceInset)
                                    .border(1.dp, EmeraldPrimary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CategoryBadge3D(category = smsPreview.category, size = 40.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(smsPreview.merchant, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text(
                                            text = "${smsPreview.category.displayName} · ${smsPreview.paymentMode.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = smsPreview.category.color()
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatSignedInr(smsPreview.amount, smsPreview.type == TransactionType.CREDIT),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (smsPreview.type == TransactionType.CREDIT) EmeraldPrimary else CoralExpense
                                    )
                                }
                                Paisa3DButton(
                                    text = "Save to PaisaFlow",
                                    onClick = {
                                        onSaveParsedSms(smsPreview)
                                        smsBodyInput = ""
                                    },
                                    icon = Icons.Rounded.Save,
                                    palette = Button3DPalette.Emerald,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Text(
                                text = "Not recognized as a transaction SMS or statement (OTPs, promos, and failed alerts are ignored).",
                                style = MaterialTheme.typography.bodySmall,
                                color = CoralExpense
                            )
                        }
                    }
                }
            }
        }

        // Learned Rules
        if (state.rules.isNotEmpty()) {
            item {
                Text(
                    text = "Learned Category Rules (${state.rules.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            }
            items(state.rules, key = { it.merchantKey }) { rule ->
                ElevatedCard3D {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryBadge3D(category = rule.category, size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.displayMerchant, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Auto-tags as ${rule.category.displayName}", style = MaterialTheme.typography.labelSmall, color = rule.category.color())
                        }
                        IconButton(onClick = { onDeleteRule(rule.merchantKey) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete rule", tint = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderSubtle.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

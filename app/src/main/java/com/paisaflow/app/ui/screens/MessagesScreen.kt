package com.paisaflow.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.data.sms.SampleMessages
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

@Composable
fun MessagesScreen(
    state: PaisaFlowUiState,
    sharedText: String?,
    onConsumeSharedText: () -> Unit,
    onRequestPermission: () -> Unit,
    onScanInbox: () -> Unit,
    onImportCsv: () -> Unit,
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

    // Pre-fill parser automatically whenever user shares a UPI/bank message from another app
    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            smsBodyInput = sharedText
            onConsumeSharedText()
        }
    }

    val csvPreview = remember(smsBodyInput, state.rules) {
        if (smsBodyInput.contains("\n") && smsBodyInput.contains(",")) {
            onPreviewCsv(smsBodyInput)
        } else {
            emptyList()
        }
    }

    val preview = remember(senderInput, smsBodyInput, state.rules, csvPreview) {
        if (smsBodyInput.isBlank() || csvPreview.isNotEmpty()) null else onPreviewSms(senderInput, smsBodyInput)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = if (state.isSmsInboxEnabled) "Message Sync" else "Import UPI Flow",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = if (state.isSmsInboxEnabled) {
                        "Fetch money flow from bank SMS, CSV statements, or shared text"
                    } else {
                        "Zero-permission UPI & bank tracking built for Play Protect"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Privacy / Play Protect badge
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
                        "100% on-device parsing. Your messages never leave your phone."
                    } else {
                        "Play-Protect-safe: zero SMS, Accessibility, Notification, or Storage permissions. 100% on-device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // CSV Bank / UPI Statement Importer (works in BOTH flavors with ZERO permissions!)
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
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(EmeraldSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = EmeraldPrimary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Import Bank / UPI Statement",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Select a CSV statement from HDFC, SBI, ICICI, Axis, or Kotak to auto-categorize months of UPI spends.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Paisa3DButton(
                        text = if (state.isScanningSms) "Importing…" else "Import CSV Statement",
                        onClick = onImportCsv,
                        icon = Icons.Rounded.UploadFile,
                        palette = Button3DPalette.Emerald,
                        loading = state.isScanningSms,
                        shimmer = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!state.isSmsInboxEnabled) {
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
        }

        // Share-from-Messages / UPI App guide card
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
                            text = "One-Tap Share from Messages",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Long-press any bank SMS or UPI receipt in Google Messages, GPay, PhonePe, or Paytm → tap Share → choose PaisaFlow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // SMS Inbox Scanner Card (ONLY in fullSms flavor)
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
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceInset),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (state.hasSmsPermission) Icons.Rounded.CheckCircle else Icons.Rounded.Sms,
                                    contentDescription = null,
                                    tint = if (state.hasSmsPermission) EmeraldPrimary else TextSecondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.hasSmsPermission) "SMS Access Granted" else "SMS Permission Needed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (state.hasSmsPermission) {
                                        "Ready to scan inbox and auto-categorize transactions."
                                    } else {
                                        "Allow READ_SMS & RECEIVE_SMS to detect bank transactions automatically."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Paisa3DButton(
                            text = when {
                                state.isScanningSms -> "Scanning Inbox…"
                                state.hasSmsPermission -> "Scan SMS Inbox Now"
                                else -> "Grant SMS Access"
                            },
                            onClick = if (state.hasSmsPermission) onScanInbox else onRequestPermission,
                            icon = if (state.hasSmsPermission) Icons.Rounded.Sync else Icons.Rounded.Sms,
                            palette = if (state.hasSmsPermission) Button3DPalette.Emerald else Button3DPalette.Amber,
                            loading = state.isScanningSms,
                            shimmer = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SurfaceInset)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live Auto-Capture",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Categorize incoming bank SMS automatically",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = state.autoCaptureEnabled,
                                onCheckedChange = onToggleAutoCapture,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SurfaceInset,
                                    checkedTrackColor = EmeraldPrimary
                                )
                            )
                        }

                        state.lastScanSummary?.let { s ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ScanMetricBox("Read", "${s.totalMessagesRead}", Modifier.weight(1f))
                                ScanMetricBox("Added", "${s.newlyAdded}", Modifier.weight(1f))
                                ScanMetricBox("Dupes", "${s.duplicatesSkipped}", Modifier.weight(1f))
                                ScanMetricBox("Ignored", "${s.ignoredNonFinancial}", Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Paste / Test SMS Parser Card
        item {
            ElevatedCard3D {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Paste SMS or CSV Rows",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Paste any bank/UPI SMS, multi-line CSV statement text, or tap a sample chip below.",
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
                        label = { Text("Sender ID (e.g. AD-HDFCBK)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = paisaTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = smsBodyInput,
                        onValueChange = { smsBodyInput = it },
                        label = { Text("SMS Message or CSV Statement Text") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        colors = paisaTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (smsBodyInput.isNotBlank()) {
                        if (csvPreview.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(SurfaceInset)
                                    .border(1.dp, EmeraldPrimary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Detected ${csvPreview.size} CSV transactions ready to import",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Paisa3DButton(
                                    text = "Import All ${csvPreview.size} Transactions",
                                    onClick = {
                                        onImportCsvText(smsBodyInput)
                                        smsBodyInput = ""
                                    },
                                    icon = Icons.Rounded.Save,
                                    palette = Button3DPalette.Emerald,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else if (preview != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(SurfaceInset)
                                    .border(1.dp, EmeraldPrimary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CategoryBadge3D(category = preview.category, size = 42.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = preview.merchant,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${preview.category.displayName} · ${preview.paymentMode.label}${preview.bankName?.let { " · $it" }.orEmpty()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = preview.category.color()
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatSignedInr(
                                            preview.amount,
                                            preview.type == TransactionType.CREDIT
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (preview.type == TransactionType.CREDIT) EmeraldPrimary else CoralExpense,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Paisa3DButton(
                                    text = "Save to PaisaFlow",
                                    onClick = {
                                        onSaveParsedSms(preview)
                                        smsBodyInput = ""
                                    },
                                    icon = Icons.Rounded.Save,
                                    palette = Button3DPalette.Emerald,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Text(
                                text = "Not recognized as a financial debit/credit SMS or CSV statement (OTPs, promos, and failed alerts are ignored).",
                                style = MaterialTheme.typography.bodySmall,
                                color = CoralExpense
                            )
                        }
                    }
                }
            }
        }

        // Learned Merchant Rules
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
                        CategoryBadge3D(category = rule.category, size = 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.displayMerchant,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Auto-tags as ${rule.category.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = rule.category.color()
                            )
                        }
                        IconButton(onClick = { onDeleteRule(rule.merchantKey) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete rule",
                                tint = TextMuted
                            )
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
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderSubtle.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}

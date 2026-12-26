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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
    onRequestPermission: () -> Unit,
    onScanInbox: () -> Unit,
    onToggleAutoCapture: (Boolean) -> Unit,
    onPreviewSms: (String, String) -> MoneyTransaction?,
    onSaveParsedSms: (MoneyTransaction) -> Unit,
    onDeleteRule: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var senderInput by remember { mutableStateOf("AD-HDFCBK") }
    var smsBodyInput by remember { mutableStateOf("") }
    val preview = remember(senderInput, smsBodyInput, state.rules) {
        if (smsBodyInput.isBlank()) null else onPreviewSms(senderInput, smsBodyInput)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Message Sync",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Fetch money flow directly from bank & UPI SMS alerts",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Privacy badge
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
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "100% on-device parsing. Your messages never leave your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // SMS Inbox Scanner Card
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
                            text = "Paste & Categorize SMS",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Paste any bank/UPI alert or tap a sample chip below to see live extraction and auto-categorization.",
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
                        label = { Text("SMS Message Body") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        colors = paisaTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (smsBodyInput.isNotBlank()) {
                        if (preview != null) {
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
                                text = "Not recognized as a financial debit/credit SMS (OTPs, promos, and failed alerts are ignored).",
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

package com.paisaflow.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.security.AutoLockTimeout
import com.paisaflow.app.data.security.SecuritySettings
import com.paisaflow.app.ui.theme.AmberAccent
import com.paisaflow.app.ui.theme.AmberSoft
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CyanAccent
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.EmeraldSoft
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.SurfaceElevated
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityProtectionSheet(
    settings: SecuritySettings,
    biometricAvailable: Boolean,
    onDismiss: () -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onChangePin: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectAutoLock: (AutoLockTimeout) -> Unit,
    onToggleScreenshotProtection: (Boolean) -> Unit,
    onToggleHideBalances: (Boolean) -> Unit,
    onLockNow: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isProtected = settings.appLockEnabled || settings.screenshotProtectionEnabled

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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with protection status
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isProtected) EmeraldSoft else AmberSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (isProtected) EmeraldPrimary else AmberAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Protection",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (settings.appLockEnabled) {
                            "PIN lock & privacy shield active"
                        } else if (settings.screenshotProtectionEnabled) {
                            "Screenshot shield active · Add PIN lock for full safety"
                        } else {
                            "Unprotected — turn on lock & privacy guards"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.appLockEnabled) EmeraldPrimary else AmberAccent
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            SecurityToggleRow(
                icon = Icons.Rounded.Lock,
                accent = EmeraldPrimary,
                title = "4-Digit PIN App Lock",
                subtitle = if (settings.appLockEnabled) {
                    "Requires PIN when opening PaisaFlow"
                } else {
                    "Create a hashed PIN to lock your financial data"
                },
                checked = settings.appLockEnabled,
                onCheckedChange = onToggleAppLock
            )

            if (settings.appLockEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Paisa3DButton(
                        text = "Change PIN",
                        onClick = onChangePin,
                        icon = Icons.Rounded.Password,
                        palette = Button3DPalette.Slate,
                        modifier = Modifier.weight(1f)
                    )
                    Paisa3DButton(
                        text = "Lock Now",
                        onClick = onLockNow,
                        icon = Icons.Rounded.Lock,
                        palette = Button3DPalette.Emerald,
                        shimmer = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                SecurityToggleRow(
                    icon = Icons.Rounded.Fingerprint,
                    accent = CyanAccent,
                    title = "Fingerprint / Face Unlock",
                    subtitle = if (biometricAvailable) {
                        "Use device biometrics for instant unlock"
                    } else {
                        "No biometrics enrolled in device settings"
                    },
                    checked = settings.biometricEnabled && biometricAvailable,
                    enabled = biometricAvailable,
                    onCheckedChange = onToggleBiometric
                )

                // Auto-Lock Timeout selector
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceCard)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Auto-Lock When Minimized",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AutoLockTimeout.entries.forEach { timeout ->
                            Paisa3DPillButton(
                                label = timeout.label,
                                selected = settings.autoLockTimeout == timeout,
                                onClick = { onSelectAutoLock(timeout) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            SecurityToggleRow(
                icon = Icons.Rounded.Screenshot,
                accent = AmberAccent,
                title = "Block Screenshots & Recents",
                subtitle = "Enables FLAG_SECURE to hide balances from screenshots & app switcher",
                checked = settings.screenshotProtectionEnabled,
                onCheckedChange = onToggleScreenshotProtection
            )

            SecurityToggleRow(
                icon = Icons.Rounded.VisibilityOff,
                accent = CyanAccent,
                title = "Mask Balances on Home",
                subtitle = "Hide rupee amounts as ₹••••• in public spaces",
                checked = settings.hideBalances,
                onCheckedChange = onToggleHideBalances
            )
        }
    }
}

@Composable
private fun SecurityToggleRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceCard)
            .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) TextPrimary else TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SurfaceInset,
                checkedTrackColor = EmeraldPrimary
            )
        )
    }
}

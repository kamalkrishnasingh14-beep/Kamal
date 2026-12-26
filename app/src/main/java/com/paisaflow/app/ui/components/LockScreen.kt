package com.paisaflow.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paisaflow.app.data.security.PinCheckResult
import com.paisaflow.app.data.security.PinSecurity
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CoralDepth
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.EmeraldDepth
import com.paisaflow.app.ui.theme.EmeraldHighlight
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.ObsidianBg
import com.paisaflow.app.ui.theme.SlateButtonDepth
import com.paisaflow.app.ui.theme.SlateButtonFace
import com.paisaflow.app.ui.theme.SlateButtonHighlight
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextOnEmerald
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PinOverlayMode {
    UNLOCK,
    SETUP,
    VERIFY_TO_DISABLE,
    VERIFY_TO_CHANGE
}

/**
 * Full-screen PaisaFlow 3D animated PIN & Biometric Lock Screen.
 * Reuses tactile 3D extruded keycaps for Unlock, Setup, Change, and Disable PIN flows.
 */
@Composable
fun PaisaFlowLockScreen(
    mode: PinOverlayMode,
    lockoutUntilMillis: Long = 0L,
    showBiometricButton: Boolean = false,
    onBiometricClick: () -> Unit = {},
    onVerifyPin: (String) -> PinCheckResult = { PinCheckResult.Success },
    onPinConfirmed: (String) -> Unit = {},
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var enteredPin by remember(mode) { mutableStateOf("") }
    var firstSetupPin by remember(mode) { mutableStateOf<String?>(null) }
    var errorText by remember(mode) { mutableStateOf<String?>(null) }
    var isErrorState by remember(mode) { mutableStateOf(false) }

    var lockoutSeconds by remember(lockoutUntilMillis) {
        mutableIntStateOf(
            PinSecurity.remainingLockoutSeconds(lockoutUntilMillis, System.currentTimeMillis())
        )
    }

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            delay(1000L)
            lockoutSeconds = (lockoutSeconds - 1).coerceAtLeast(0)
            if (lockoutSeconds == 0) {
                errorText = null
                isErrorState = false
            }
        }
    }

    val shakeOffset = remember { Animatable(0f) }

    fun triggerError(message: String) {
        errorText = message
        isErrorState = true
        enteredPin = ""
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            for (target in listOf(-24f, 24f, -18f, 18f, -10f, 10f, 0f)) {
                shakeOffset.animateTo(target, animationSpec = tween(42))
            }
        }
    }

    fun handleDigit(digit: String) {
        if (lockoutSeconds > 0 || enteredPin.length >= PinSecurity.PIN_LENGTH) return
        if (isErrorState) {
            isErrorState = false
            errorText = null
        }
        val next = enteredPin + digit
        enteredPin = next

        if (next.length == PinSecurity.PIN_LENGTH) {
            when (mode) {
                PinOverlayMode.SETUP -> {
                    val savedFirst = firstSetupPin
                    if (savedFirst == null) {
                        firstSetupPin = next
                        enteredPin = ""
                    } else if (savedFirst == next) {
                        onPinConfirmed(next)
                    } else {
                        firstSetupPin = null
                        triggerError("PINs didn't match. Try setting again.")
                    }
                }

                PinOverlayMode.UNLOCK,
                PinOverlayMode.VERIFY_TO_DISABLE,
                PinOverlayMode.VERIFY_TO_CHANGE -> {
                    when (val result = onVerifyPin(next)) {
                        PinCheckResult.Success -> {
                            enteredPin = ""
                            onPinConfirmed(next)
                        }

                        is PinCheckResult.Incorrect -> {
                            triggerError("Wrong PIN · ${result.remainingAttempts} attempts left")
                        }

                        is PinCheckResult.LockedOut -> {
                            lockoutSeconds = result.remainingSeconds
                            triggerError("Too many wrong attempts. Try again in ${result.remainingSeconds}s")
                        }
                    }
                }
            }
        }
    }

    val title = when (mode) {
        PinOverlayMode.UNLOCK -> "PaisaFlow Protected"
        PinOverlayMode.SETUP -> if (firstSetupPin == null) "Create 4-Digit PIN" else "Confirm Your PIN"
        PinOverlayMode.VERIFY_TO_DISABLE -> "Verify PIN to Disable"
        PinOverlayMode.VERIFY_TO_CHANGE -> "Enter Current PIN"
    }
    val subtitle = when {
        lockoutSeconds > 0 -> "Temporarily locked for ${lockoutSeconds}s"
        errorText != null -> errorText!!
        mode == PinOverlayMode.UNLOCK -> "Enter your PIN or use biometrics to view money flow"
        mode == PinOverlayMode.SETUP && firstSetupPin == null -> "Protect your SMS-fetched transactions & balances"
        mode == PinOverlayMode.SETUP -> "Re-enter the same 4 digits to lock PaisaFlow"
        else -> "Confirm your identity to update protection settings"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1A22), ObsidianBg, Color(0xFF070B10))
                )
            )
            .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
        if (onCancel != null) {
            Paisa3DIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Cancel",
                onClick = onCancel,
                size = 42.dp,
                depth = 3.dp,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top 3D Shield Emblem & Heading
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.size(width = 76.dp, height = 82.dp)) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .offset(y = 6.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(if (isErrorState) CoralDepth else EmeraldDepth)
                    )
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    if (isErrorState) {
                                        listOf(Color(0xFFFF8AA2), CoralExpense)
                                    } else {
                                        listOf(EmeraldHighlight, EmeraldPrimary)
                                    }
                                )
                            )
                            .border(
                                width = 1.5.dp,
                                color = Color(0x88FFFFFF),
                                shape = RoundedCornerShape(26.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (mode == PinOverlayMode.UNLOCK) Icons.Rounded.Lock else Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (isErrorState) Color.White else TextOnEmerald,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isErrorState || lockoutSeconds > 0) CoralExpense else TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(28.dp))

                // Animated 4-dot PIN indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                ) {
                    repeat(PinSecurity.PIN_LENGTH) { index ->
                        val filled = index < enteredPin.length
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                isErrorState -> CoralExpense
                                filled -> EmeraldPrimary
                                else -> SurfaceInset
                            },
                            animationSpec = tween(140),
                            label = "pin_dot_color_$index"
                        )
                        val dotScale by animateFloatAsState(
                            targetValue = if (filled) 1.2f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessHigh
                            ),
                            label = "pin_dot_scale_$index"
                        )
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                }
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(
                                    width = 1.5.dp,
                                    color = when {
                                        isErrorState -> CoralExpense
                                        filled -> EmeraldHighlight
                                        else -> BorderSubtle
                                    },
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            // 3D Extruded Numeric Keypad
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        row.forEach { digit ->
                            Keycap3D(
                                label = digit,
                                enabled = lockoutSeconds == 0,
                                onClick = { handleDigit(digit) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Bottom row: Biometric / Spacer, 0, Backspace
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (showBiometricButton && mode == PinOverlayMode.UNLOCK) {
                        Keycap3D(
                            icon = Icons.Rounded.Fingerprint,
                            contentDescription = "Unlock with biometrics",
                            isAccent = true,
                            enabled = lockoutSeconds == 0,
                            onClick = onBiometricClick,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Keycap3D(
                        label = "0",
                        enabled = lockoutSeconds == 0,
                        onClick = { handleDigit("0") },
                        modifier = Modifier.weight(1f)
                    )

                    Keycap3D(
                        icon = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Backspace",
                        enabled = enteredPin.isNotEmpty() && lockoutSeconds == 0,
                        onClick = {
                            if (enteredPin.isNotEmpty()) {
                                enteredPin = enteredPin.dropLast(1)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun Keycap3D(
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = null,
    isAccent: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val depth = 5.dp
    val pressY by animateDpAsState(
        targetValue = if (pressed && enabled) depth - 1.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "keycap_y"
    )
    val tiltX by animateFloatAsState(
        targetValue = if (pressed && enabled) 10f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "keycap_tilt"
    )

    val shape = RoundedCornerShape(20.dp)
    val faceTop = if (isAccent) EmeraldHighlight else SlateButtonHighlight
    val faceBottom = if (isAccent) EmeraldPrimary else SlateButtonFace
    val wall = if (isAccent) EmeraldDepth else SlateButtonDepth
    val content = if (isAccent) TextOnEmerald else TextPrimary

    Box(
        modifier = modifier
            .height(66.dp + depth)
            .graphicsLayer {
                rotationX = tiltX
                cameraDistance = 12f * density
                alpha = if (enabled) 1f else 0.45f
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .offset(y = depth)
                .clip(shape)
                .background(wall)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .offset(y = pressY)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(faceTop, faceBottom)))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color(0x55FFFFFF), Color.Transparent)
                    ),
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (label != null) {
                Text(
                    text = label,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = content
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = content,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

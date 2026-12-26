package com.paisaflow.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paisaflow.app.ui.theme.AmberAccent
import com.paisaflow.app.ui.theme.AmberDepth
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CoralDepth
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.CoralHighlight
import com.paisaflow.app.ui.theme.CyanAccent
import com.paisaflow.app.ui.theme.CyanDepth
import com.paisaflow.app.ui.theme.EmeraldDepth
import com.paisaflow.app.ui.theme.EmeraldHighlight
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.ObsidianBg
import com.paisaflow.app.ui.theme.SlateButtonDepth
import com.paisaflow.app.ui.theme.SlateButtonFace
import com.paisaflow.app.ui.theme.SlateButtonHighlight
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextMuted
import com.paisaflow.app.ui.theme.TextOnEmerald
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary

/**
 * Color palette for a 3D extruded keycap-style button.
 */
data class Button3DPalette(
    val topFace: Color,
    val bottomFace: Color,
    val depthWall: Color,
    val rimHighlight: Color,
    val contentColor: Color,
    val glowColor: Color
) {
    companion object {
        val Emerald = Button3DPalette(
            topFace = EmeraldHighlight,
            bottomFace = EmeraldPrimary,
            depthWall = EmeraldDepth,
            rimHighlight = Color(0x99FFFFFF),
            contentColor = TextOnEmerald,
            glowColor = EmeraldPrimary.copy(alpha = 0.45f)
        )
        val Slate = Button3DPalette(
            topFace = SlateButtonHighlight,
            bottomFace = SlateButtonFace,
            depthWall = SlateButtonDepth,
            rimHighlight = Color(0x40FFFFFF),
            contentColor = TextPrimary,
            glowColor = Color.Black.copy(alpha = 0.4f)
        )
        val Coral = Button3DPalette(
            topFace = CoralHighlight,
            bottomFace = CoralExpense,
            depthWall = CoralDepth,
            rimHighlight = Color(0x88FFFFFF),
            contentColor = Color.White,
            glowColor = CoralExpense.copy(alpha = 0.4f)
        )
        val Cyan = Button3DPalette(
            topFace = Color(0xFF72D4FF),
            bottomFace = CyanAccent,
            depthWall = CyanDepth,
            rimHighlight = Color(0x88FFFFFF),
            contentColor = ObsidianBg,
            glowColor = CyanAccent.copy(alpha = 0.4f)
        )
        val Amber = Button3DPalette(
            topFace = Color(0xFFFFCF7D),
            bottomFace = AmberAccent,
            depthWall = AmberDepth,
            rimHighlight = Color(0x88FFFFFF),
            contentColor = ObsidianBg,
            glowColor = AmberAccent.copy(alpha = 0.4f)
        )
    }
}

/**
 * Tactile 3D extruded button with spring press physics, perspective tilt,
 * inner specular bevel rim, and optional sweeping shimmer sheen.
 */
@Composable
fun Paisa3DButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    palette: Button3DPalette = Button3DPalette.Emerald,
    depth: Dp = 5.dp,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    enabled: Boolean = true,
    loading: Boolean = false,
    shimmer: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val isInteractive = enabled && !loading

    val pressY by animateDpAsState(
        targetValue = if (pressed && isInteractive) depth - 1.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "btn3d_offset"
    )
    val tiltX by animateFloatAsState(
        targetValue = if (pressed && isInteractive) 8f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "btn3d_tilt"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && isInteractive) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "btn3d_scale"
    )

    val shimmerProgress = if (shimmer && isInteractive) {
        val infiniteTransition = rememberInfiniteTransition(label = "btn3d_shimmer")
        infiniteTransition.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_x"
        ).value
    } else {
        -2f
    }

    val shape: Shape = RoundedCornerShape(cornerRadius)
    val faceAlpha = if (enabled) 1f else 0.48f

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationX = tiltX
                cameraDistance = 12f * density
                alpha = faceAlpha
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = isInteractive
            ) {
                runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                onClick()
            }
            .padding(bottom = depth)
    ) {
        // 3D extruded base wall
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = depth)
                .clip(shape)
                .background(palette.depthWall)
        )

        // Elevated top face with specular rim + gradient + optional shimmer sweep
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = pressY)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.topFace, palette.bottomFace)
                    )
                )
                .drawWithContent {
                    drawContent()
                    // Sweeping glass sheen on hero buttons
                    if (shimmerProgress > -1f) {
                        val startX = size.width * shimmerProgress
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.22f),
                                    Color.Transparent
                                ),
                                start = Offset(startX - 70f, 0f),
                                end = Offset(startX + 70f, size.height)
                            )
                        )
                    }
                    // Top bevel highlight line
                    drawLine(
                        color = palette.rimHighlight,
                        start = Offset(24f, 1.5f),
                        end = Offset(size.width - 24f, 1.5f),
                        strokeWidth = 2.5f
                    )
                }
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.rimHighlight, Color.Transparent)
                    ),
                    shape = shape
                )
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = palette.contentColor,
                        strokeWidth = 2.2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact 3D squircle icon button for headers, quick actions, and pagination.
 */
@Composable
fun Paisa3DIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    depth: Dp = 4.dp,
    palette: Button3DPalette = Button3DPalette.Slate,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressY by animateDpAsState(
        targetValue = if (pressed && enabled) depth - 1.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "icon3d_y"
    )
    val tiltX by animateFloatAsState(
        targetValue = if (pressed && enabled) 12f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "icon3d_tilt"
    )

    val shape = RoundedCornerShape(size * 0.34f)

    Box(
        modifier = modifier
            .size(width = size, height = size + depth)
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
                runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .offset(y = depth)
                .clip(shape)
                .background(palette.depthWall)
        )
        Box(
            modifier = Modifier
                .size(size)
                .offset(y = pressY)
                .clip(shape)
                .background(
                    Brush.verticalGradient(listOf(palette.topFace, palette.bottomFace))
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(palette.rimHighlight, Color.Transparent)),
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = palette.contentColor,
                modifier = Modifier.size(size * 0.48f)
            )
        }
    }
}

/**
 * Selectable 3D pill button for filters and category chips.
 * Pops upward with extruded depth when selected; depresses smoothly on tap.
 */
@Composable
fun Paisa3DPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    accentColor: Color = EmeraldPrimary,
    accentDepth: Color = EmeraldDepth,
    selectedContentColor: Color = TextOnEmerald
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val targetDepth = if (selected) 4.dp else 2.dp
    val pressY by animateDpAsState(
        targetValue = when {
            pressed -> targetDepth
            else -> 0.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "pill3d_press"
    )
    val faceColor by animateColorAsState(
        targetValue = if (selected) accentColor else SurfaceCard,
        animationSpec = tween(180),
        label = "pill3d_face"
    )
    val wallColor by animateColorAsState(
        targetValue = if (selected) accentDepth else Color(0xFF0C141D),
        animationSpec = tween(180),
        label = "pill3d_wall"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) selectedContentColor else TextSecondary,
        animationSpec = tween(180),
        label = "pill3d_text"
    )

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                onClick()
            }
            .padding(bottom = targetDepth)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = targetDepth)
                .clip(shape)
                .background(wallColor)
        )
        Box(
            modifier = Modifier
                .offset(y = pressY)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (selected) faceColor.copy(alpha = 0.96f) else SlateButtonFace,
                            faceColor
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = if (selected) Color(0x66FFFFFF) else BorderSubtle,
                    shape = shape
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Floating 3D extruded action button with gentle breathing lift.
 */
@Composable
fun Paisa3DFloatingActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    palette: Button3DPalette = Button3DPalette.Emerald
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "fab_float")
    val floatY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fab_bob"
    )

    val depth = 6.dp
    val pressY by animateDpAsState(
        targetValue = if (pressed) depth - 1.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "fab_press"
    )

    Box(
        modifier = modifier
            .size(width = 60.dp, height = 66.dp)
            .graphicsLayer {
                translationY = if (pressed) 0f else floatY
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                onClick()
            }
    ) {
        // Depth wall
        Box(
            modifier = Modifier
                .size(60.dp)
                .offset(y = depth)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.depthWall)
        )
        // Main face
        Box(
            modifier = Modifier
                .size(60.dp)
                .offset(y = pressY)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(listOf(palette.topFace, palette.bottomFace))
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(listOf(palette.rimHighlight, Color.Transparent)),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = palette.contentColor,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

data class NavTabItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0
)

/**
 * Floating 3D dock navigation bar where the selected tab pops up as an extruded emerald keycap.
 */
@Composable
fun Paisa3DNavBar(
    items: List<NavTabItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(SurfaceInset.copy(alpha = 0.96f))
            .border(1.dp, BorderSubtle, RoundedCornerShape(26.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item.id == selectedId
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()

                val lift by animateDpAsState(
                    targetValue = when {
                        pressed -> 0.dp
                        selected -> (-4).dp
                        else -> 0.dp
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "nav_lift_${item.id}"
                )
                val depthHeight by animateDpAsState(
                    targetValue = if (selected && !pressed) 4.dp else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "nav_depth_${item.id}"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            onSelect(item.id)
                        }
                        .padding(bottom = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .offset(y = lift + depthHeight)
                                .clip(RoundedCornerShape(18.dp))
                                .background(EmeraldDepth)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .offset(y = lift)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) {
                                    Brush.verticalGradient(listOf(EmeraldHighlight, EmeraldPrimary))
                                } else {
                                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                                }
                            )
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        1.dp,
                                        Color(0x77FFFFFF),
                                        RoundedCornerShape(18.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = if (selected) TextOnEmerald else TextMuted,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (item.badgeCount > 0 && !selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.TopEnd)
                                            .offset(x = 3.dp, y = (-2).dp)
                                            .clip(CircleShape)
                                            .background(AmberAccent)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (selected) TextOnEmerald else TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.paisaflow.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.FlowCategory

fun FlowCategory.icon(): ImageVector = when (this) {
    FlowCategory.FOOD -> Icons.Rounded.Restaurant
    FlowCategory.GROCERIES -> Icons.Rounded.LocalGroceryStore
    FlowCategory.TRANSPORT -> Icons.Rounded.DirectionsCar
    FlowCategory.SHOPPING -> Icons.Rounded.ShoppingBag
    FlowCategory.BILLS -> Icons.AutoMirrored.Rounded.ReceiptLong
    FlowCategory.ENTERTAINMENT -> Icons.Rounded.Movie
    FlowCategory.HEALTH -> Icons.Rounded.HealthAndSafety
    FlowCategory.RENT -> Icons.Rounded.Home
    FlowCategory.INVESTMENTS -> Icons.AutoMirrored.Rounded.TrendingUp
    FlowCategory.TRANSFERS -> Icons.Rounded.SwapHoriz
    FlowCategory.SALARY -> Icons.Rounded.AccountBalance
    FlowCategory.REFUND -> Icons.Rounded.Replay
    FlowCategory.OTHER -> Icons.Rounded.Category
}

fun FlowCategory.color(): Color = Color(colorHex)

fun FlowCategory.depthColor(): Color = Color(accentDarkHex)

/**
 * Miniature 3D extruded squircle icon tile representing a transaction category.
 */
@Composable
fun CategoryBadge3D(
    category: FlowCategory,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(size * 0.32f)
    val base = category.color()
    val depth = category.depthColor()

    Box(modifier = modifier.size(width = size, height = size + 3.dp)) {
        Box(
            modifier = Modifier
                .size(size)
                .offset(y = 3.dp)
                .clip(shape)
                .background(depth.copy(alpha = 0.65f))
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(base.copy(alpha = 0.28f), base.copy(alpha = 0.14f))
                    )
                )
                .border(
                    width = 1.dp,
                    color = base.copy(alpha = 0.45f),
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = category.icon(),
                contentDescription = category.displayName,
                tint = base,
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}

package com.paisaflow.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CoralExpense
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.SurfaceCardAlt
import com.paisaflow.app.ui.theme.SurfaceElevated
import com.paisaflow.app.ui.theme.TextMuted
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary
import com.paisaflow.app.ui.util.Formatters

@Composable
fun ElevatedCard3D(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(modifier = modifier.padding(bottom = 4.dp)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 4.dp)
                .clip(shape)
                .background(Color(0xFF070C12))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.verticalGradient(listOf(SurfaceCardAlt, SurfaceCard))
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(BorderSubtle.copy(alpha = 0.9f), BorderSubtle.copy(alpha = 0.35f))),
                    shape = shape
                )
        ) {
            content()
        }
    }
}

@Composable
fun TransactionRowCard(
    transaction: MoneyTransaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCredit = transaction.type == TransactionType.CREDIT
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val offsetY by animateDpAsState(
        targetValue = if (pressed) 2.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "txn_press"
    )
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(bottom = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 3.dp)
                .clip(shape)
                .background(Color(0xFF090F16))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = offsetY)
                .clip(shape)
                .background(SurfaceElevated)
                .border(1.dp, BorderSubtle.copy(alpha = 0.65f), shape)
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryBadge3D(category = transaction.category, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = transaction.merchant,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = transaction.category.shortName,
                        style = MaterialTheme.typography.labelSmall,
                        color = transaction.category.color()
                    )
                    Text("•", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    Text(
                        text = buildString {
                            append(transaction.paymentMode.label)
                            if (!transaction.bankName.isNullOrBlank()) {
                                append(" · ")
                                append(transaction.bankName.removeSuffix(" Bank"))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (transaction.source == TransactionSource.SMS) {
                        Icon(
                            imageVector = Icons.Rounded.Sms,
                            contentDescription = "Fetched from SMS",
                            tint = TextMuted,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatSignedInr(transaction.amount, isCredit),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isCredit) EmeraldPrimary else CoralExpense
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = Formatters.formatTime(transaction.timestampMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

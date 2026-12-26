package com.paisaflow.app.ui.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val indianWholeFormat = DecimalFormat("#,##,##0")
    private val indianDecimalFormat = DecimalFormat("#,##,##0.00")

    fun formatInr(amount: Double, showDecimalsIfNeeded: Boolean = true): String {
        val absVal = abs(amount)
        val hasFraction = abs(absVal - absVal.toLong()) > 0.005
        val formatted = if (showDecimalsIfNeeded && hasFraction) {
            indianDecimalFormat.format(absVal)
        } else {
            indianWholeFormat.format(absVal)
        }
        return if (amount < 0) "-₹$formatted" else "₹$formatted"
    }

    fun formatSignedInr(amount: Double, isCredit: Boolean): String {
        val base = formatInr(abs(amount))
        return if (isCredit) "+$base" else "-$base"
    }

    fun formatMonthLabel(year: Int, monthZeroIndexed: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroIndexed)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun formatDateHeader(timestampMillis: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        return when {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> "Today"
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"
            else -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(timestampMillis))
        }
    }

    fun formatTime(timestampMillis: Long): String =
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timestampMillis))

    fun formatDateTime(timestampMillis: Long): String =
        SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.getDefault()).format(Date(timestampMillis))
}

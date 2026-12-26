package com.paisaflow.app.data.model

import java.util.UUID

enum class TransactionType(val label: String) {
    DEBIT("Expense"),
    CREDIT("Income")
}

enum class PaymentMode(val label: String) {
    UPI("UPI"),
    CREDIT_CARD("Credit Card"),
    DEBIT_CARD("Debit Card"),
    NET_BANKING("Net Banking"),
    ATM("ATM"),
    BANK_TRANSFER("Bank Transfer"),
    WALLET("Wallet"),
    CASH("Cash"),
    UNKNOWN("Other")
}

enum class TransactionSource(val label: String) {
    SMS("SMS"),
    MANUAL("Manual"),
    PASTE("Pasted SMS")
}

enum class FlowCategory(
    val id: String,
    val displayName: String,
    val shortName: String,
    val colorHex: Long,
    val accentDarkHex: Long,
    val isIncomeDefault: Boolean = false
) {
    FOOD("food", "Food & Dining", "Food", 0xFFFF7A59, 0xFFB8452A),
    GROCERIES("groceries", "Groceries", "Groceries", 0xFF34D399, 0xFF0E875F),
    TRANSPORT("transport", "Transport & Fuel", "Transport", 0xFF38BDF8, 0xFF1474A8),
    SHOPPING("shopping", "Shopping", "Shopping", 0xFFF472B6, 0xFFB03477),
    BILLS("bills", "Bills & Utilities", "Bills", 0xFFFFB547, 0xFFB87414),
    ENTERTAINMENT("entertainment", "Entertainment", "Fun", 0xFFA78BFA, 0xFF6847B8),
    HEALTH("health", "Health & Wellness", "Health", 0xFFFB7185, 0xFFB03048),
    RENT("rent", "Rent & Housing", "Rent", 0xFF2DD4BF, 0xFF138073),
    INVESTMENTS("investments", "Investments", "Invest", 0xFF60A5FA, 0xFF2563EB),
    TRANSFERS("transfers", "Transfers", "Transfer", 0xFF94A3B8, 0xFF475569),
    SALARY("salary", "Salary & Income", "Salary", 0xFF10E59B, 0xFF008F5F, isIncomeDefault = true),
    REFUND("refund", "Refund & Cashback", "Refund", 0xFF22D3EE, 0xFF0E7490, isIncomeDefault = true),
    OTHER("other", "Other", "Other", 0xFFCBD5E1, 0xFF64748B);

    companion object {
        fun fromId(id: String?): FlowCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OTHER
    }
}

data class MoneyTransaction(
    val id: String = UUID.randomUUID().toString(),
    val amount: Double,
    val type: TransactionType,
    val merchant: String,
    val category: FlowCategory,
    val paymentMode: PaymentMode,
    val bankName: String?,
    val accountMask: String?,
    val referenceId: String?,
    val balanceAfter: Double?,
    val timestampMillis: Long,
    val rawSms: String? = null,
    val sender: String? = null,
    val source: TransactionSource = TransactionSource.SMS,
    val dedupKey: String = UUID.randomUUID().toString(),
    val note: String? = null
)

data class MerchantRule(
    val merchantKey: String,
    val displayMerchant: String,
    val category: FlowCategory,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class RawSmsMessage(
    val id: Long,
    val sender: String,
    val body: String,
    val timestampMillis: Long
)

data class SmsScanSummary(
    val totalMessagesRead: Int = 0,
    val transactionsParsed: Int = 0,
    val newlyAdded: Int = 0,
    val duplicatesSkipped: Int = 0,
    val ignoredNonFinancial: Int = 0,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

data class CategoryBreakdown(
    val category: FlowCategory,
    val totalAmount: Double,
    val count: Int,
    val shareFraction: Float
)

data class MonthlyFlowSummary(
    val year: Int,
    val monthZeroIndexed: Int,
    val totalIncome: Double,
    val totalExpense: Double,
    val transactionCount: Int,
    val expenseByCategory: List<CategoryBreakdown>,
    val incomeByCategory: List<CategoryBreakdown>
) {
    val netFlow: Double get() = totalIncome - totalExpense
}

data class StatementImportRecord(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val bankName: String,
    val formatLabel: String,
    val rowsRead: Int,
    val addedCount: Int,
    val duplicatesSkipped: Int,
    val importedAtMillis: Long = System.currentTimeMillis()
)

data class AssistantChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isUser: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

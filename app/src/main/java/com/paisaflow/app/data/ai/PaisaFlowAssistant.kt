package com.paisaflow.app.data.ai

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.data.sms.SupportedBanks
import com.paisaflow.app.data.sms.TransactionCategorizer
import com.paisaflow.app.ui.util.Formatters
import java.util.Calendar
import java.util.Locale

data class AssistantReply(
    val text: String,
    val createdTransaction: MoneyTransaction? = null
)

/**
 * 100% on-device AI Financial Assistant for PaisaFlow.
 * Answers natural-language questions over SQLite transactions, analyzes spending by
 * category/bank/mode, gives savings tips, and executes voice/text "add expense/income" commands.
 */
object PaisaFlowAssistant {

    val quickPrompts = listOf(
        "Summary this month",
        "Food spending",
        "Top category",
        "Biggest expense",
        "UPI total",
        "Saving tips",
        "Last 5 transactions",
        "Add expense 250 Swiggy"
    )

    fun respond(
        query: String,
        allTransactions: List<MoneyTransaction>,
        monthTransactions: List<MoneyTransaction>,
        selectedMonthLabel: String
    ): AssistantReply {
        val raw = query.trim()
        val lower = raw.lowercase(Locale.ROOT)
        if (lower.isBlank()) {
            return AssistantReply("Ask me about your spending, income, banks, categories, or say \"add expense 250 Swiggy\".")
        }

        // 0. Greetings & help
        if (Regex("^(hi|hello|hey|namaste|good morning|good afternoon|good evening|help|what can you do)\\b[!?.\\s]*$").matches(lower)) {
            return AssistantReply(
                "Hello! I'm ready to help. You can ask:\n" +
                    "• \"Summary this month\" or \"Balance\"\n" +
                    "• \"Food spending\" or \"UPI total\"\n" +
                    "• \"Top category\" or \"Biggest expense\"\n" +
                    "• \"HDFC summary\" or \"Last 5 transactions\"\n" +
                    "• \"Add expense 250 Swiggy\" or \"Received 5000 salary\""
            )
        }

        // 1. Voice / text command to add a transaction directly
        tryParseAddCommand(raw)?.let { txn ->
            val verb = if (txn.type == TransactionType.CREDIT) "income" else "expense"
            return AssistantReply(
                text = "Added $verb of ${Formatters.formatInr(txn.amount)} for ${txn.merchant} under ${txn.category.displayName}.",
                createdTransaction = txn
            )
        }

        val scope = if (lower.contains("all time") || lower.contains("overall") || lower.contains("total history")) {
            allTransactions
        } else {
            monthTransactions.ifEmpty { allTransactions }
        }
        val scopeLabel = if (scope === monthTransactions && monthTransactions.isNotEmpty()) selectedMonthLabel else "all recorded transactions"

        if (scope.isEmpty()) {
            return AssistantReply(
                "You have no transactions yet. Upload a CSV, Excel (.xlsx), OFX, or JSON bank statement in the Import tab, share a statement from Files/WhatsApp, or say \"add expense 250 Swiggy\"."
            )
        }

        val income = scope.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
        val expense = scope.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }
        val net = income - expense

        // 2. Bank-specific query
        val matchedBank = SupportedBanks.detectBank(lower)
        val hasBankWord = Regex("\\b(bank|hdfc|icici|sbi|axis|kotak|pnb|baroda|idfc|yes bank|indusind|federal|canara|paytm)\\b").containsMatchIn(lower)
        if (matchedBank != null && hasBankWord) {
            val bankTxns = scope.filter { (it.bankName ?: "").equals(matchedBank, ignoreCase = true) }
            if (bankTxns.isEmpty()) {
                return AssistantReply("No transactions found for $matchedBank in $scopeLabel.")
            }
            val bIn = bankTxns.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
            val bOut = bankTxns.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }
            return AssistantReply(
                "$matchedBank ($scopeLabel): ${bankTxns.size} transactions. Money in ${Formatters.formatInr(bIn)}, money out ${Formatters.formatInr(bOut)}, net ${Formatters.formatInr(bIn - bOut)}."
            )
        }

        // 3. Category-specific query
        val matchedCategory = detectCategory(lower)
        if (matchedCategory != null) {
            val catTxns = scope.filter { it.category == matchedCategory }
            if (catTxns.isEmpty()) {
                return AssistantReply("You have no ${matchedCategory.displayName} transactions in $scopeLabel.")
            }
            val catSum = catTxns.sumOf { it.amount }
            val share = if (matchedCategory.isIncomeDefault && income > 0) {
                ((catSum / income) * 100).toInt()
            } else if (expense > 0) {
                ((catSum / expense) * 100).toInt()
            } else 0
            val topMerchant = catTxns.groupBy { it.merchant }
                .maxByOrNull { (_, list) -> list.sumOf { it.amount } }?.key
            return AssistantReply(
                "In $scopeLabel, ${matchedCategory.displayName} totals ${Formatters.formatInr(catSum)} across ${catTxns.size} transactions ($share% share).${topMerchant?.let { " Top merchant: $it." }.orEmpty()}"
            )
        }

        // 4. UPI / Payment mode query
        if (lower.contains("upi") || lower.contains("card") || lower.contains("atm") || lower.contains("cash")) {
            val mode = when {
                lower.contains("upi") -> PaymentMode.UPI
                lower.contains("credit card") -> PaymentMode.CREDIT_CARD
                lower.contains("debit card") -> PaymentMode.DEBIT_CARD
                lower.contains("atm") -> PaymentMode.ATM
                lower.contains("cash") -> PaymentMode.CASH
                else -> null
            }
            if (mode != null) {
                val modeTxns = scope.filter { it.paymentMode == mode }
                val modeOut = modeTxns.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }
                val modeIn = modeTxns.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
                return AssistantReply(
                    "${mode.label} in $scopeLabel: ${modeTxns.size} transactions. Spent ${Formatters.formatInr(modeOut)}, received ${Formatters.formatInr(modeIn)}."
                )
            }
        }

        // 5. Top category
        if (lower.contains("top category") || lower.contains("most spent") || lower.contains("where did i spend") || lower.contains("highest category")) {
            val top = scope.filter { it.type == TransactionType.DEBIT }
                .groupBy { it.category }
                .mapValues { (_, list) -> list.sumOf { it.amount } }
                .maxByOrNull { it.value }
                ?: return AssistantReply("No expenses recorded in $scopeLabel yet.")
            val pct = if (expense > 0) ((top.value / expense) * 100).toInt() else 0
            return AssistantReply("Your top spending category in $scopeLabel is ${top.key.displayName} at ${Formatters.formatInr(top.value)} ($pct% of all expenses).")
        }

        // 6. Biggest expense / top merchant
        if (lower.contains("biggest") || lower.contains("largest") || lower.contains("max") || lower.contains("top merchant")) {
            val biggest = scope.filter { it.type == TransactionType.DEBIT }.maxByOrNull { it.amount }
                ?: return AssistantReply("No expenses found in $scopeLabel.")
            return AssistantReply(
                "Your biggest expense in $scopeLabel is ${Formatters.formatInr(biggest.amount)} at ${biggest.merchant} (${biggest.category.displayName}) on ${Formatters.formatDateHeader(biggest.timestampMillis)}."
            )
        }

        // 7. Recent transactions
        if (lower.contains("last") || lower.contains("recent") || lower.contains("latest")) {
            val count = Regex("\\d+").find(lower)?.value?.toIntOrNull()?.coerceIn(1, 10) ?: 5
            val lines = scope.sortedByDescending { it.timestampMillis }.take(count).mapIndexed { idx, t ->
                val sign = Formatters.formatSignedInr(t.amount, t.type == TransactionType.CREDIT)
                "${idx + 1}. ${t.merchant} — $sign (${t.category.shortName})"
            }
            return AssistantReply("Latest ${lines.size} transactions:\n${lines.joinToString("\n")}")
        }

        // 8. Saving tips / budget advice
        if (lower.contains("tip") || lower.contains("save") || lower.contains("advice") || lower.contains("budget")) {
            val savingsRate = if (income > 0) ((net / income) * 100).toInt() else 0
            val topCat = scope.filter { it.type == TransactionType.DEBIT }
                .groupBy { it.category }
                .mapValues { (_, list) -> list.sumOf { it.amount } }
                .maxByOrNull { it.value }
            val tip = when {
                income == 0.0 -> "Upload your salary credit statement too so I can calculate your real savings rate."
                savingsRate >= 30 -> "Great job! You saved $savingsRate% in $scopeLabel. Consider routing surplus into SIPs or Investments."
                savingsRate >= 10 -> "You saved $savingsRate% in $scopeLabel. Trimming 15% of ${topCat?.key?.displayName ?: "top spends"} could save an extra ${Formatters.formatInr((topCat?.value ?: 0.0) * 0.15)}."
                else -> "Expenses are close to or above income in $scopeLabel. Focus on cutting ${topCat?.key?.displayName ?: "discretionary spending"} (${Formatters.formatInr(topCat?.value ?: 0.0)}) first."
            }
            return AssistantReply(tip)
        }

        // 9. Explicit income / expense / balance query
        if (lower.contains("balance") || lower.contains("net flow") || lower.contains("how much") ||
            lower.contains("total income") || lower.contains("total expense") || lower.contains("total spent")
        ) {
            val savingsRate = if (income > 0) " (${((net / income) * 100).toInt()}% savings rate)" else ""
            return AssistantReply(
                "For $scopeLabel: Net balance ${Formatters.formatInr(net)}$savingsRate · Income ${Formatters.formatInr(income)} · Expenses ${Formatters.formatInr(expense)} across ${scope.size} transactions."
            )
        }

        // 10. Merchant search fallback
        val merchantMatches = scope.filter {
            lower.length >= 3 && (it.merchant.lowercase(Locale.ROOT).contains(lower) ||
                lower.contains(it.merchant.lowercase(Locale.ROOT)))
        }
        if (merchantMatches.isNotEmpty()) {
            val total = merchantMatches.sumOf { it.amount }
            return AssistantReply(
                "Found ${merchantMatches.size} matching transactions totaling ${Formatters.formatInr(total)} in $scopeLabel."
            )
        }

        // 11. Default summary
        val savingsRate = if (income > 0) " (${((net / income) * 100).toInt()}% savings rate)" else ""
        val topExpense = scope.filter { it.type == TransactionType.DEBIT }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .maxByOrNull { it.value }
        return AssistantReply(
            "Summary for $scopeLabel: Income ${Formatters.formatInr(income)}, Expense ${Formatters.formatInr(expense)}, Net Flow ${Formatters.formatInr(net)}$savingsRate.${topExpense?.let { " Biggest spend category: ${it.key.displayName} (${Formatters.formatInr(it.value)})." }.orEmpty()}"
        )
    }

    private fun tryParseAddCommand(raw: String): MoneyTransaction? {
        val lower = raw.lowercase(Locale.ROOT)
        val isAdd = lower.startsWith("add ") || lower.startsWith("log ") ||
            lower.startsWith("spent ") || lower.startsWith("paid ") ||
            lower.startsWith("bought ") || lower.startsWith("received ")
        if (!isAdd) return null

        val amtMatch = Regex("(?:rs\\.?|inr|₹)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)").find(lower) ?: return null
        val amount = amtMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0.0) return null

        val isCredit = lower.contains("income") || lower.contains("received") || lower.contains("salary") || lower.contains("credit") || lower.contains("refund")
        val type = if (isCredit) TransactionType.CREDIT else TransactionType.DEBIT

        val afterAmt = raw.substring(amtMatch.range.last + 1)
            .replace(Regex("^(?:for|on|at|to|from|rupees?|rs\\.?|inr|expense|income)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val beforeAmt = raw.substring(0, amtMatch.range.first)
            .replace(Regex("^(?:add|log|spent|paid|bought|received|expense|income|for|on|at|to|from|rupees?|rs\\.?|inr)\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(?:add|log|spent|paid|bought|received|expense|income|for|on|at|to|from|rupees?|rs\\.?|inr)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val merchantSource = afterAmt.ifBlank { beforeAmt }
        val merchant = merchantSource.ifBlank { if (isCredit) "Income Entry" else "Expense Entry" }
            .split(" ").filter { it.isNotBlank() }.take(4).joinToString(" ")
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        val category = TransactionCategorizer.categorize(merchant, raw, type)

        return MoneyTransaction(
            amount = amount,
            type = type,
            merchant = merchant,
            category = category,
            paymentMode = PaymentMode.UPI,
            bankName = null,
            accountMask = null,
            referenceId = null,
            balanceAfter = null,
            timestampMillis = System.currentTimeMillis(),
            source = TransactionSource.MANUAL,
            note = "Added via AI Assistant"
        )
    }

    private fun detectCategory(lower: String): FlowCategory? = when {
        lower.contains("food") || lower.contains("dining") || lower.contains("swiggy") || lower.contains("zomato") -> FlowCategory.FOOD
        lower.contains("grocer") || lower.contains("zepto") || lower.contains("blinkit") -> FlowCategory.GROCERIES
        lower.contains("transport") || lower.contains("fuel") || lower.contains("petrol") || lower.contains("uber") || lower.contains("cab") -> FlowCategory.TRANSPORT
        lower.contains("shop") || lower.contains("amazon") || lower.contains("flipkart") || lower.contains("myntra") -> FlowCategory.SHOPPING
        lower.contains("bill") || lower.contains("utilit") || lower.contains("electric") || lower.contains("recharge") -> FlowCategory.BILLS
        lower.contains("entertain") || lower.contains("movie") || lower.contains("netflix") -> FlowCategory.ENTERTAINMENT
        lower.contains("health") || lower.contains("medic") || lower.contains("hospital") || lower.contains("gym") -> FlowCategory.HEALTH
        lower.contains("rent") || lower.contains("housing") -> FlowCategory.RENT
        lower.contains("invest") || lower.contains("sip") || lower.contains("mutual") -> FlowCategory.INVESTMENTS
        lower.contains("salary") -> FlowCategory.SALARY
        lower.contains("refund") || lower.contains("cashback") -> FlowCategory.REFUND
        lower.contains("transfer") -> FlowCategory.TRANSFERS
        else -> null
    }
}

package com.paisaflow.app.data.sms

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import java.security.MessageDigest
import java.util.Locale

/**
 * Parses Indian bank, UPI, card, and wallet SMS alerts into structured transactions.
 * Rejects OTPs, promotional offers, failed/declined messages, and collect reminders.
 */
object SmsTransactionParser {

    private val blockedKeywords = listOf(
        "otp", "one time password", "one-time password", "verification code",
        "login code", "do not share", "failed", "declined", "unsuccessful",
        "insufficient balance", "insufficient fund", "could not be processed",
        "has requested", "collect request", "requesting rs", "pre-approved",
        "pre approved", "apply now", "instant loan", "avail loan", "offer valid",
        "win rs", "flat rs", "flat off", "discount", "coupon", "kyc", "will be debited",
        "is due on", "payment due", "minimum due", "reminder", "e-statement",
        "statement generated", "scheduled for", "autopay mandate", "mandate created",
        "pin set", "password changed", "blocked"
    )

    private val debitPatterns = listOf(
        Regex("\\b(debited|deducted|spent|paid|withdrawn|charged|sent|transferred to|purchase of|txn of|payment of)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bdr\\.?\\b", RegexOption.IGNORE_CASE)
    )

    private val creditPatterns = listOf(
        Regex("\\b(credited|received|deposited|refunded|refund of|cashback|reversed|reversal|added to your)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bcr\\.?\\b", RegexOption.IGNORE_CASE)
    )

    private val amountRegex = Regex(
        "(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE
    )

    private val balanceSnippetRegex = Regex(
        "(?:avl\\.?\\s*bal(?:ance)?|avbl\\.?\\s*bal(?:ance)?|available\\s*bal(?:ance)?|updated\\s*bal(?:ance)?|bal(?:ance)?|a/c\\s*bal|total\\s*bal|avail\\s*lmt|avl\\s*limit)\\s*[:\\-]?\\s*(?:rs\\.?|inr|₹)?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE
    )

    private val accountMaskRegex = Regex(
        "(?:a/c|acct?|account|card)\\s*(?:no\\.?|ending|xx+|x+|\\*+)?\\s*([xX*]*\\d{3,6})",
        RegexOption.IGNORE_CASE
    )

    private val referenceRegex = Regex(
        "(?:ref(?:\\s*no\\.?)?|utr|upi\\s*ref(?:\\s*no\\.?)?|txn\\s*id|rrn|refid)\\s*[:\\-#/]?\\s*([A-Za-z0-9]{6,22})",
        RegexOption.IGNORE_CASE
    )

    private val debitMerchantPatterns = listOf(
        // UPI/P2M/123456/SWIGGY or UPI/123456/Zomato/
        Regex("UPI/[A-Za-z0-9]+/[A-Za-z0-9]+/([A-Za-z0-9 &_'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call|from)\\b|[.,;/\\n(]|$)", RegexOption.IGNORE_CASE),
        Regex("UPI/\\d+/([A-Za-z0-9 &_'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call|from)\\b|[.,;/\\n(]|$)", RegexOption.IGNORE_CASE),
        // Info: VPS/Swiggy or Info-ZOMATO
        Regex("\\binfo\\s*[:\\-]\\s*(?:UPI/|VPS/|IPS/|BIL/|NEFT/|IMPS/)?(?:\\d+/)?([A-Za-z0-9 &_'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call)\\b|[.,;/\\n(]|$)", RegexOption.IGNORE_CASE),
        // VPA zomato@okaxis / swiggy@icici
        Regex("\\bvpa\\s+([A-Za-z0-9._-]+@[A-Za-z0-9.-]+)", RegexOption.IGNORE_CASE),
        // Explicit recipient / purpose
        Regex("(?:paid\\s+to|sent\\s+to|transferred\\s+to|made\\s+to|towards)\\s+([A-Za-z0-9 &._'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call|from|to\\s+dispute|sms|block)\\b|[.,;\\n(]|$)", RegexOption.IGNORE_CASE),
        Regex("\\b(?:at|to)\\s+([A-Za-z0-9][A-Za-z0-9 &._'@-]{1,36}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call|a/c|ending|block|from)\\b|[.,;\\n(]|$)", RegexOption.IGNORE_CASE)
    )

    private val creditMerchantPatterns = listOf(
        Regex("UPI/[A-Za-z0-9]+/[A-Za-z0-9]+/([A-Za-z0-9 &_'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call|from)\\b|[.,;/\\n(]|$)", RegexOption.IGNORE_CASE),
        Regex("UPI/\\d+/([A-Za-z0-9 &_'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call|from)\\b|[.,;/\\n(]|$)", RegexOption.IGNORE_CASE),
        Regex("\\binfo\\s*[:\\-]\\s*(?:UPI/|VPS/|IPS/|BIL/|NEFT/|IMPS/)?(?:\\d+/)?([A-Za-z0-9 &_'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call)\\b|[.,;/\\n(]|$)", RegexOption.IGNORE_CASE),
        Regex("\\bvpa\\s+([A-Za-z0-9._-]+@[A-Za-z0-9.-]+)", RegexOption.IGNORE_CASE),
        Regex("(?:credited\\s+by|received\\s+from|payment\\s+from|from)\\s+([A-Za-z0-9 &._'@-]{2,40}?)(?=\\s+(?:on|via|ref|upi|utr|avl|avbl|bal|not|if|using|through|for|dated|call|to\\s+dispute|sms|block)\\b|[.,;\\n(]|$)", RegexOption.IGNORE_CASE)
    )

    private val bankSenderMap = mapOf(
        "HDFC" to "HDFC Bank",
        "ICICI" to "ICICI Bank",
        "SBI" to "SBI",
        "AXIS" to "Axis Bank",
        "KOTAK" to "Kotak Bank",
        "PNB" to "PNB",
        "BOB" to "Bank of Baroda",
        "IDFC" to "IDFC First",
        "YES" to "Yes Bank",
        "INDUS" to "IndusInd Bank",
        "FED" to "Federal Bank",
        "CAN" to "Canara Bank",
        "UNION" to "Union Bank",
        "BOI" to "Bank of India",
        "PAYTM" to "Paytm",
        "PHNPE" to "PhonePe",
        "GPAY" to "Google Pay",
        "AMEX" to "Amex",
        "RBL" to "RBL Bank",
        "CITI" to "Citibank",
        "HSBC" to "HSBC",
        "SCBANK" to "Standard Chartered",
        "ONECRD" to "OneCard",
        "SLICE" to "Slice",
        "CRED" to "CRED",
        "AMZNP" to "Amazon Pay",
        "JUPITR" to "Jupiter",
        "FIMON" to "Fi Money",
        "AU" to "AU Bank"
    )

    fun parse(
        sender: String,
        body: String,
        timestampMillis: Long,
        source: TransactionSource = TransactionSource.SMS,
        customRules: Map<String, FlowCategory> = emptyMap(),
        smsId: Long? = null
    ): MoneyTransaction? {
        val cleanBody = body.replace(Regex("\\s+"), " ").trim()
        if (cleanBody.length < 12) return null

        val lowerBody = cleanBody.lowercase(Locale.ROOT)
        if (blockedKeywords.any { lowerBody.contains(it) }) return null

        val type = detectType(cleanBody) ?: return null
        val balanceMatch = balanceSnippetRegex.find(cleanBody)
        val balanceAfter = balanceMatch?.groupValues?.getOrNull(1)?.toCurrencyDouble()

        val amount = extractTransactionAmount(cleanBody, balanceMatch?.range) ?: return null
        if (amount <= 0.0) return null

        val merchant = extractMerchant(cleanBody, type, sender)
        val bankName = detectBankName(sender, cleanBody)
        val accountMask = extractAccountMask(cleanBody)
        val referenceId = referenceRegex.find(cleanBody)?.groupValues?.getOrNull(1)
        val paymentMode = detectPaymentMode(cleanBody, sender)
        val category = TransactionCategorizer.categorize(
            merchant = merchant,
            body = cleanBody,
            type = type,
            customRules = customRules
        )

        val dedupKey = buildDedupKey(
            smsId = smsId,
            timestampMillis = timestampMillis,
            amount = amount,
            type = type,
            cleanBody = cleanBody,
            referenceId = referenceId
        )

        return MoneyTransaction(
            amount = amount,
            type = type,
            merchant = merchant,
            category = category,
            paymentMode = paymentMode,
            bankName = bankName,
            accountMask = accountMask,
            referenceId = referenceId,
            balanceAfter = balanceAfter,
            timestampMillis = timestampMillis,
            rawSms = cleanBody,
            sender = sender.ifBlank { null },
            source = source,
            dedupKey = dedupKey
        )
    }

    private fun detectType(body: String): TransactionType? {
        val lower = body.lowercase(Locale.ROOT)
        val debitIndex = debitPatterns.mapNotNull { it.find(lower)?.range?.first }.minOrNull()
        val creditIndex = creditPatterns.mapNotNull { it.find(lower)?.range?.first }.minOrNull()

        return when {
            debitIndex == null && creditIndex == null -> null
            debitIndex != null && creditIndex == null -> TransactionType.DEBIT
            creditIndex != null && debitIndex == null -> TransactionType.CREDIT
            // Handle cashback/refund texts that say "debited ... refund credited" or vice versa
            lower.contains("reversed") || lower.contains("refund") || lower.contains("cashback") -> TransactionType.CREDIT
            // Prefer whichever action appears earlier in the transaction sentence
            debitIndex!! < creditIndex!! -> TransactionType.DEBIT
            else -> TransactionType.CREDIT
        }
    }

    private fun extractTransactionAmount(body: String, balanceRange: IntRange?): Double? {
        val matches = amountRegex.findAll(body).toList()
        for (match in matches) {
            if (balanceRange != null && match.range.first >= balanceRange.first && match.range.first <= balanceRange.last) {
                continue
            }
            val parsed = match.groupValues[1].toCurrencyDouble()
            if (parsed != null && parsed > 0.0) return parsed
        }
        return null
    }

    private fun extractMerchant(body: String, type: TransactionType, sender: String): String {
        val lower = body.lowercase(Locale.ROOT)
        if (type == TransactionType.CREDIT && lower.contains("salary")) {
            return "Salary Credit"
        }
        if (type == TransactionType.CREDIT && lower.contains("interest")) {
            return "Interest Credit"
        }
        if (type == TransactionType.CREDIT && lower.contains("cashback")) {
            return "Cashback"
        }

        val patterns = if (type == TransactionType.DEBIT) debitMerchantPatterns else creditMerchantPatterns
        for (pattern in patterns) {
            val candidate = pattern.find(body)?.groupValues?.getOrNull(1) ?: continue
            val cleaned = cleanMerchantName(candidate)
            if (cleaned != null) return cleaned
        }

        if (lower.contains("atm") || lower.contains("withdrawn")) return "ATM Withdrawal"
        if (lower.contains("refund")) return "Refund"
        val bank = detectBankName(sender, body)
        return when (type) {
            TransactionType.CREDIT -> bank?.let { "$it Credit" } ?: "Income Transfer"
            TransactionType.DEBIT -> bank?.let { "$it Debit" } ?: "Bank Expense"
        }
    }

    private fun cleanMerchantName(raw: String): String? {
        var name = raw.trim()
            .trim('.', ',', ';', ':', '-', '/', '(', ')', '*')
            .replace(Regex("\\s+"), " ")

        // If VPA like swiggy.rzp@icici, extract human-readable handle
        if (name.contains("@")) {
            name = name.substringBefore("@")
                .replace(Regex("[._-]+"), " ")
                .trim()
        }

        // Remove trailing numbers/dates if they look like junk suffixes
        name = name.replace(Regex("\\s+\\d{2}[-/]\\d{2}(?:[-/]\\d{2,4})?$"), "").trim()

        val lower = name.lowercase(Locale.ROOT)
        val junkValues = setOf(
            "your", "your account", "your card", "your bank", "a/c", "account", "ac",
            "upi", "neft", "imps", "rtgs", "rs", "inr", "india", "the", "bank",
            "credit", "debit", "card", "txn", "transfer", "amount", "ref", "bal", "avl"
        )
        if (name.length < 2 || lower in junkValues || lower.startsWith("your ") || lower.startsWith("xx") || lower.startsWith("a/c")) {
            return null
        }
        if (name.all { it.isDigit() || it == '*' || it == 'X' || it == 'x' }) {
            return null
        }

        return name.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.length <= 3 && word.all { it.isUpperCase() }) word
                else word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
            .take(36)
    }

    private fun detectBankName(sender: String, body: String): String? {
        val hay = "${sender.uppercase(Locale.ROOT)} ${body.uppercase(Locale.ROOT)}"
        return bankSenderMap.entries.firstOrNull { (key, _) -> hay.contains(key) }?.value
    }

    private fun extractAccountMask(body: String): String? {
        val digits = accountMaskRegex.find(body)?.groupValues?.getOrNull(1) ?: return null
        val tail = digits.takeLast(4).filter { it.isDigit() }
        return if (tail.length >= 3) "••$tail" else null
    }

    private fun detectPaymentMode(body: String, sender: String): PaymentMode {
        val lower = "${sender.lowercase(Locale.ROOT)} ${body.lowercase(Locale.ROOT)}"
        return when {
            lower.contains("upi") || lower.contains("vpa") || lower.contains("@ok") ||
                lower.contains("@ybl") || lower.contains("@ibl") || lower.contains("@paytm") ||
                lower.contains("gpay") || lower.contains("phonepe") -> PaymentMode.UPI
            lower.contains("credit card") || lower.contains("cc ") || lower.contains("card ending") && lower.contains("spent") -> PaymentMode.CREDIT_CARD
            lower.contains("debit card") || lower.contains("pos ") || lower.contains("card xx") -> PaymentMode.DEBIT_CARD
            lower.contains("atm") || lower.contains("withdrawn") -> PaymentMode.ATM
            lower.contains("neft") || lower.contains("imps") || lower.contains("rtgs") -> PaymentMode.BANK_TRANSFER
            lower.contains("wallet") || lower.contains("paytm wallet") || lower.contains("amazon pay balance") -> PaymentMode.WALLET
            lower.contains("netbanking") || lower.contains("net banking") -> PaymentMode.NET_BANKING
            else -> PaymentMode.BANK_TRANSFER
        }
    }

    private fun String.toCurrencyDouble(): Double? =
        replace(",", "").toDoubleOrNull()

    private fun buildDedupKey(
        smsId: Long?,
        timestampMillis: Long,
        amount: Double,
        type: TransactionType,
        cleanBody: String,
        referenceId: String?
    ): String {
        val basis = when {
            !referenceId.isNullOrBlank() -> "ref:${referenceId.uppercase(Locale.ROOT)}:$type:%.2f".format(Locale.US, amount)
            smsId != null && smsId > 0L -> "sms:$smsId:$timestampMillis"
            else -> "hash:${timestampMillis / 60_000L}:$type:%.2f:${cleanBody.lowercase(Locale.ROOT).take(80)}".format(Locale.US, amount)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(basis.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}

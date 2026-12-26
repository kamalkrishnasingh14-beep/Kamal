package com.paisaflow.app.data.sms

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Parses Indian bank and UPI statement CSV files (HDFC, ICICI, SBI, Axis, Kotak, generic)
 * using Android's system file picker (no storage or SMS permissions required).
 */
object CsvStatementParser {

    private val dateFormats = listOf(
        "dd/MM/yyyy",
        "dd/MM/yy",
        "dd-MM-yyyy",
        "dd-MM-yy",
        "yyyy-MM-dd",
        "dd MMM yyyy",
        "dd MMM yy",
        "dd-MMM-yyyy",
        "dd-MMM-yy",
        "MM/dd/yyyy"
    )

    private data class ColumnMap(
        val dateIdx: Int,
        val descIdx: Int,
        val debitIdx: Int?,
        val creditIdx: Int?,
        val amountIdx: Int?,
        val typeIdx: Int?,
        val refIdx: Int?,
        val balanceIdx: Int?
    )

    fun parseCsv(
        csvContent: String,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): List<MoneyTransaction> {
        val lines = csvContent
            .replace("\uFEFF", "")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 2) return emptyList()

        // Find the header row within the first 25 lines (Indian bank CSVs often have account banners above headers)
        var headerLineIndex = -1
        var columnMap: ColumnMap? = null
        val maxScan = minOf(lines.size, 25)
        for (i in 0 until maxScan) {
            val cols = splitCsvLine(lines[i])
            val detected = detectColumns(cols)
            if (detected != null) {
                headerLineIndex = i
                columnMap = detected
                break
            }
        }
        if (headerLineIndex == -1 || columnMap == null) return emptyList()

        val results = mutableListOf<MoneyTransaction>()
        for (i in (headerLineIndex + 1) until lines.size) {
            val cols = splitCsvLine(lines[i])
            val txn = parseRow(cols, columnMap, customRules)
            if (txn != null) {
                results += txn
            }
        }
        return results
    }

    private fun detectColumns(headers: List<String>): ColumnMap? {
        if (headers.size < 3) return null
        val norm = headers.map { it.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim() }

        val dateIdx = norm.indexOfFirst {
            it == "date" || it.contains("txn date") || it.contains("transaction date") || it.contains("value date") || it.contains("value dt")
        }
        val descIdx = norm.indexOfFirst {
            it.contains("narration") || it.contains("description") || it.contains("particular") ||
                it.contains("remarks") || it.contains("merchant") || it.contains("details")
        }
        if (dateIdx == -1 || descIdx == -1) return null

        val debitIdx = norm.indexOfFirst {
            it.contains("debit") || it.contains("withdrawal") || it == "dr" || it.contains("paid out")
        }.takeIf { it >= 0 }

        val creditIdx = norm.indexOfFirst {
            it.contains("credit") || it.contains("deposit") || it == "cr" || it.contains("paid in")
        }.takeIf { it >= 0 }

        val amountIdx = norm.indexOfFirst {
            it == "amount" || it.contains("txn amount") || it.contains("transaction amount")
        }.takeIf { it >= 0 }

        val typeIdx = norm.indexOfFirst {
            it == "type" || it.contains("dr cr") || it.contains("cr dr") || it.contains("txn type")
        }.takeIf { it >= 0 }

        val refIdx = norm.indexOfFirst {
            it.contains("ref") || it.contains("utr") || it.contains("chq") || it.contains("cheque")
        }.takeIf { it >= 0 }

        val balanceIdx = norm.indexOfFirst {
            it.contains("balance") || it == "bal"
        }.takeIf { it >= 0 }

        if (debitIdx == null && creditIdx == null && amountIdx == null) return null

        return ColumnMap(
            dateIdx = dateIdx,
            descIdx = descIdx,
            debitIdx = debitIdx,
            creditIdx = creditIdx,
            amountIdx = amountIdx,
            typeIdx = typeIdx,
            refIdx = refIdx,
            balanceIdx = balanceIdx
        )
    }

    private fun parseRow(
        cols: List<String>,
        map: ColumnMap,
        customRules: Map<String, FlowCategory>
    ): MoneyTransaction? {
        val rawDate = cols.getOrNull(map.dateIdx)?.trim().orEmpty()
        val timestamp = parseDate(rawDate) ?: return null

        val rawDesc = cols.getOrNull(map.descIdx)?.trim().orEmpty()
        if (rawDesc.length < 2) return null

        val debitVal = map.debitIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0
        val creditVal = map.creditIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0

        val (amount, type) = when {
            debitVal > 0.0 && creditVal <= 0.0 -> debitVal to TransactionType.DEBIT
            creditVal > 0.0 && debitVal <= 0.0 -> creditVal to TransactionType.CREDIT
            map.amountIdx != null -> {
                val signedRaw = cols.getOrNull(map.amountIdx)?.trim().orEmpty()
                val signedAmt = parseSignedAmount(signedRaw) ?: return null
                if (signedAmt == 0.0) return null
                val typeText = map.typeIdx?.let { cols.getOrNull(it)?.lowercase(Locale.ROOT).orEmpty() }.orEmpty()
                val isCredit = when {
                    typeText.contains("cr") || typeText.contains("credit") || typeText.contains("income") -> true
                    typeText.contains("dr") || typeText.contains("debit") || typeText.contains("expense") -> false
                    else -> signedAmt > 0.0
                }
                kotlin.math.abs(signedAmt) to if (isCredit) TransactionType.CREDIT else TransactionType.DEBIT
            }
            else -> return null
        }

        val refId = map.refIdx?.let { cols.getOrNull(it)?.trim()?.ifBlank { null } }
        val balanceAfter = map.balanceIdx?.let { parseAmount(cols.getOrNull(it)) }?.takeIf { it > 0.0 }
        val merchant = extractMerchantFromNarration(rawDesc)
        val paymentMode = detectMode(rawDesc)
        val category = TransactionCategorizer.categorize(
            merchant = merchant,
            body = rawDesc,
            type = type,
            customRules = customRules
        )

        val dedupBasis = if (!refId.isNullOrBlank()) {
            "csvref:${refId.uppercase(Locale.ROOT)}:$type:%.2f".format(Locale.US, amount)
        } else {
            "csv:$rawDate:$type:%.2f:${rawDesc.lowercase(Locale.ROOT).take(64)}".format(Locale.US, amount)
        }
        val dedupKey = MessageDigest.getInstance("SHA-256")
            .digest(dedupBasis.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)

        return MoneyTransaction(
            amount = amount,
            type = type,
            merchant = merchant,
            category = category,
            paymentMode = paymentMode,
            bankName = null,
            accountMask = null,
            referenceId = refId,
            balanceAfter = balanceAfter,
            timestampMillis = timestamp,
            rawSms = rawDesc,
            sender = "CSV Statement",
            source = TransactionSource.PASTE,
            dedupKey = dedupKey
        )
    }

    private fun extractMerchantFromNarration(narration: String): String {
        val clean = narration.replace(Regex("\\s+"), " ").trim()
        // Common Indian bank UPI narration formats: UPI-SWIGGY-123456 or UPI/DR/123456/Zomato/HDFC
        val slashMatch = Regex("UPI/(?:DR|CR|P2M|P2A)?/?\\d+/([^/]+)", RegexOption.IGNORE_CASE).find(clean)
        if (slashMatch != null) {
            return prettyTitle(slashMatch.groupValues[1])
        }
        val dashParts = clean.split("-").map { it.trim() }.filter { it.isNotBlank() }
        if (dashParts.size >= 2 && dashParts[0].equals("UPI", ignoreCase = true)) {
            val candidate = dashParts[1]
            if (candidate.any { it.isLetter() }) return prettyTitle(candidate)
        }
        return prettyTitle(clean.take(36))
    }

    private fun prettyTitle(raw: String): String {
        val trimmed = raw.trim().trim('-', '/', '.', ',').replace(Regex("[._]+"), " ")
        if (trimmed.isBlank()) return "Bank Transaction"
        return trimmed.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { w ->
                if (w.length <= 3 && w.all { it.isUpperCase() }) w
                else w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
            .take(36)
    }

    private fun detectMode(desc: String): PaymentMode {
        val lower = desc.lowercase(Locale.ROOT)
        return when {
            lower.contains("upi") || lower.contains("@ok") || lower.contains("@ybl") -> PaymentMode.UPI
            lower.contains("atm") || lower.contains("cash wdl") -> PaymentMode.ATM
            lower.contains("pos ") || lower.contains("debit card") -> PaymentMode.DEBIT_CARD
            lower.contains("credit card") || lower.contains("cc ") -> PaymentMode.CREDIT_CARD
            lower.contains("neft") || lower.contains("imps") || lower.contains("rtgs") -> PaymentMode.BANK_TRANSFER
            lower.contains("paytm") || lower.contains("wallet") -> PaymentMode.WALLET
            else -> PaymentMode.BANK_TRANSFER
        }
    }

    private fun parseDate(raw: String): Long? {
        if (raw.isBlank()) return null
        val candidate = raw.substringBefore(" ").trim().ifBlank { raw }
        for (pattern in dateFormats) {
            val sdf = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
            val parsed = runCatching { sdf.parse(candidate) }.getOrNull()
                ?: runCatching { sdf.parse(raw) }.getOrNull()
            if (parsed != null) return parsed.time
        }
        return null
    }

    private fun parseAmount(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull()
    }

    private fun parseSignedAmount(raw: String): Double? {
        val isNeg = raw.contains("-") || raw.trim().startsWith("(") && raw.trim().endsWith(")")
        val value = parseAmount(raw) ?: return null
        return if (isNeg) -value else value
    }

    fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    out += current.toString().trim()
                    current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        out += current.toString().trim()
        return out
    }
}

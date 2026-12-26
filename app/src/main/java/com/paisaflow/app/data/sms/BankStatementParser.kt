package com.paisaflow.app.data.sms

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList

enum class StatementFormat(val label: String, val extensions: String) {
    CSV("CSV", ".csv"),
    EXCEL_XLSX("Excel XLSX", ".xlsx"),
    TSV_TXT("TSV / TXT", ".tsv, .txt"),
    OFX_QFX("OFX / QFX", ".ofx, .qfx"),
    JSON("JSON", ".json");

    companion object {
        fun detect(fileName: String?, bytes: ByteArray): StatementFormat {
            val lower = fileName?.lowercase(Locale.ROOT).orEmpty()
            return when {
                lower.endsWith(".xlsx") -> EXCEL_XLSX
                lower.endsWith(".ofx") || lower.endsWith(".qfx") -> OFX_QFX
                lower.endsWith(".json") -> JSON
                lower.endsWith(".tsv") || lower.endsWith(".txt") -> TSV_TXT
                // Magic bytes check for ZIP / XLSX when extension is missing
                bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() -> EXCEL_XLSX
                else -> {
                    val sample = bytes.copyOf(minOf(bytes.size, 512)).toString(Charsets.UTF_8).trimStart()
                    when {
                        sample.startsWith("[") || sample.startsWith("{") -> JSON
                        sample.contains("<OFX", ignoreCase = true) || sample.contains("<STMTTRN", ignoreCase = true) -> OFX_QFX
                        sample.contains("\t") && !sample.substringBefore("\n").contains(",") -> TSV_TXT
                        else -> CSV
                    }
                }
            }
        }
    }
}

object SupportedBanks {
    const val AUTO_DETECT = "Auto-Detect"

    val list = listOf(
        AUTO_DETECT,
        "HDFC Bank",
        "ICICI Bank",
        "SBI",
        "Axis Bank",
        "Kotak Bank",
        "PNB",
        "Bank of Baroda",
        "IDFC First",
        "Yes Bank",
        "IndusInd Bank",
        "Federal Bank",
        "Canara Bank",
        "Union Bank",
        "Paytm Bank",
        "Other Bank"
    )

    private val bankSignatures = listOf(
        "hdfc" to "HDFC Bank",
        "icici" to "ICICI Bank",
        "state bank" to "SBI",
        "sbi" to "SBI",
        "axis" to "Axis Bank",
        "kotak" to "Kotak Bank",
        "punjab national" to "PNB",
        "pnb" to "PNB",
        "baroda" to "Bank of Baroda",
        "bob" to "Bank of Baroda",
        "idfc" to "IDFC First",
        "yes bank" to "Yes Bank",
        "yesbank" to "Yes Bank",
        "indusind" to "IndusInd Bank",
        "federal" to "Federal Bank",
        "canara" to "Canara Bank",
        "union bank" to "Union Bank",
        "paytm" to "Paytm Bank",
        "phonepe" to "PhonePe",
        "gpay" to "Google Pay",
        "google pay" to "Google Pay",
        "billdesk" to "BillDesk",
        "payu" to "PayU"
    )

    fun detectBank(hint: String, selectedBank: String? = null): String? {
        if (!selectedBank.isNullOrBlank() && selectedBank != AUTO_DETECT) {
            return selectedBank
        }
        val lower = hint.lowercase(Locale.ROOT)
        for ((key, name) in bankSignatures) {
            if (key.length <= 3) {
                if (Regex("(^|[^a-z])$key([^a-z]|$)").containsMatchIn(lower)) return name
            } else if (lower.contains(key)) {
                return name
            }
        }
        return null
    }
}

data class ParsedStatementResult(
    val format: StatementFormat,
    val detectedBank: String,
    val totalRows: Int,
    val transactions: List<MoneyTransaction>
)

/**
 * Universal multi-bank, multi-format statement parser supporting:
 * - CSV (comma, semicolon, pipe, tab delimited)
 * - Excel XLSX (pure-JVM OOXML zip+XML parser across all worksheets, zero heavy dependencies)
 * - TSV / TXT bank exports
 * - OFX / QFX bank statement files
 * - JSON transaction export arrays
 *
 * Uses two-stage column detection:
 * 1. Broad semantic header scoring (handles arbitrary phrasing like "Amount (INR)", "Merchant / Payee",
 *    "Ref / RRN", "Value Dt", "Paid Out", "Particulars", etc.).
 * 2. Content-based heuristic inference (works even with unknown/non-English headers or headerless files).
 */
object BankStatementParser {

    private val dateFormats = listOf(
        "yyyy-MM-dd", "yyyy/MM/dd", "yyyy.MM.dd",
        "dd/MM/yyyy", "d/M/yyyy", "dd/MM/yy", "d/M/yy",
        "dd-MM-yyyy", "d-M-yyyy", "dd-MM-yy", "d-M-yy",
        "dd.MM.yyyy", "d.M.yyyy",
        "dd MMM yyyy", "d MMM yyyy", "dd MMM yy", "d MMM yy",
        "dd-MMM-yyyy", "d-MMM-yyyy", "dd-MMM-yy", "d-MMM-yy",
        "dd/MMM/yyyy", "d/MMM/yyyy", "dd/MMM/yy", "d/MMM/yy",
        "MMM dd yyyy", "MMM d yyyy", "MMM dd, yyyy", "MMM d, yyyy",
        "MM/dd/yyyy", "M/d/yyyy", "MM-dd-yyyy",
        "yyyyMMdd"
    )

    private val debitHeaderTokens = listOf(
        "debit", "withdrawal", "withdraw", "withdrawn", "paid out", "money out",
        "outflow", "expense", "spent", "spending", "charge", "debit amt", "dr amt",
        "dr amount", "purchase", "payout"
    )
    private val creditHeaderTokens = listOf(
        "credit", "deposit", "paid in", "money in", "inflow", "income",
        "received", "receipt amt", "credit amt", "cr amt", "cr amount", "refund"
    )
    private val amountHeaderTokens = listOf(
        "amount", "amt", "total", "value", "price", "cost", "sum", "net",
        "inr", "rs", "rupee", "usd", "eur", "gbp", "currency", "figure", "money"
    )
    private val dateHeaderTokens = listOf(
        "date", "dt", "when", "day", "time", "timestamp", "posted", "posting", "created", "period"
    )
    private val descHeaderTokens = listOf(
        "merchant", "payee", "narration", "description", "particular", "counterparty",
        "vendor", "beneficiary", "party", "name", "item", "title", "detail",
        "purpose", "subject", "what", "who", "where", "shop", "store", "memo",
        "remark", "label", "summary", "transaction"
    )
    private val typeHeaderTokens = listOf(
        "type", "dr cr", "cr dr", "drcr", "crdr", "direction", "flow", "polarity", "kind", "nature", "indicator"
    )
    private val modeHeaderTokens = listOf(
        "payment mode", "pay mode", "mode", "method", "channel", "via", "instrument", "rail", "medium", "payment method"
    )
    private val accountHeaderTokens = listOf(
        "account", "acct", "acc", "bank", "card", "wallet", "issuer", "institution", "paid from", "source", "from account"
    )
    private val refHeaderTokens = listOf(
        "ref", "rrn", "utr", "chq", "cheque", "txn id", "transaction id", "trans id",
        "order id", "invoice", "receipt", "trace", "auth", "reference", "id"
    )
    private val balanceHeaderTokens = listOf(
        "balance", "bal", "closing", "available", "running"
    )
    private val categoryHeaderTokens = listOf(
        "category", "cat", "group", "tag", "bucket", "head", "classification", "class", "segment"
    )
    private val noteHeaderTokens = listOf(
        "note", "notes", "comment", "comments", "extra", "info", "annotation"
    )

    private val incomeKeywords = listOf(
        "salary", "payroll", "stipend", "bonus", "dividend", "interest credit",
        "interest paid", "int.pd", "int pd", "refund", "cashback", "cash back",
        "reversal", "reimbursement", "received from", "credited", "sal cr", "neft cr"
    )

    fun parseBytes(
        bytes: ByteArray,
        fileName: String? = null,
        selectedBank: String = SupportedBanks.AUTO_DETECT,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): ParsedStatementResult {
        val format = StatementFormat.detect(fileName, bytes)
        return when (format) {
            StatementFormat.EXCEL_XLSX -> parseXlsx(bytes, fileName, selectedBank, customRules)
            StatementFormat.OFX_QFX -> parseOfx(bytes.toString(Charsets.UTF_8), fileName, selectedBank, customRules)
            StatementFormat.JSON -> parseJson(bytes.toString(Charsets.UTF_8), fileName, selectedBank, customRules)
            StatementFormat.TSV_TXT, StatementFormat.CSV ->
                parseDelimitedText(bytes.toString(Charsets.UTF_8), format, fileName, selectedBank, customRules)
        }
    }

    fun parseDelimitedText(
        content: String,
        format: StatementFormat = StatementFormat.CSV,
        fileName: String? = null,
        selectedBank: String = SupportedBanks.AUTO_DETECT,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): ParsedStatementResult {
        val cleanText = content.replace("\uFEFF", "")
        val lines = cleanText.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) {
            val bank = SupportedBanks.detectBank(fileName.orEmpty(), selectedBank) ?: "Bank Statement"
            return ParsedStatementResult(format, bank, 0, emptyList())
        }

        val delimiter = detectDelimiter(lines.take(20))
        val rows = lines.map { splitDelimitedLine(it, delimiter) }
            .filter { row -> row.any { it.isNotBlank() } }
        val bannerHint = "${fileName.orEmpty()} ${rows.take(12).flatten().joinToString(" ")}"
        val fallbackBank = SupportedBanks.detectBank(bannerHint, selectedBank) ?: "Bank Statement"
        val txns = parseTableRows(rows, fallbackBank, selectedBank, format.label, customRules)
        val resolvedBank = resolveStatementBank(txns, fallbackBank, selectedBank)
        return ParsedStatementResult(format, resolvedBank, rows.size, txns)
    }

    /**
     * Pure-JVM/Android OOXML (.xlsx) reader: extracts xl/sharedStrings.xml and evaluates all
     * worksheets, choosing the sheet containing the most valid transactions.
     * Supports shared strings (t="s"), inline strings (t="inlineStr"), formula strings (t="str"),
     * ISO dates (t="d"), prefixed XML namespaces, numbers, and Excel serial dates.
     */
    fun parseXlsx(
        bytes: ByteArray,
        fileName: String? = null,
        selectedBank: String = SupportedBanks.AUTO_DETECT,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): ParsedStatementResult {
        var sharedStringsBytes: ByteArray? = null
        val sheets = mutableListOf<Pair<String, ByteArray>>()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                val lower = name.lowercase(Locale.ROOT)
                when {
                    lower == "xl/sharedstrings.xml" || lower.endsWith("/sharedstrings.xml") -> {
                        sharedStringsBytes = zis.readBytes()
                    }
                    lower.startsWith("xl/worksheets/") && lower.endsWith(".xml") -> {
                        sheets += lower to zis.readBytes()
                    }
                }
                zis.closeEntry()
            }
        }

        if (sheets.isEmpty()) {
            throw IllegalArgumentException("This .xlsx file does not contain a readable worksheet.")
        }

        val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(ByteArrayInputStream(it)) }.orEmpty()
        sheets.sortBy { (name, _) ->
            Regex("(\\d+)").find(name.substringAfterLast('/'))?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
        }

        var bestRows: List<List<String>> = emptyList()
        var bestTxns: List<MoneyTransaction> = emptyList()
        var bestFallbackBank = SupportedBanks.detectBank(fileName.orEmpty(), selectedBank) ?: "Bank Statement"

        for ((_, sheetBytes) in sheets) {
            val rows = runCatching {
                parseWorksheetRows(ByteArrayInputStream(sheetBytes), sharedStrings)
            }.getOrDefault(emptyList())
            if (rows.isEmpty()) continue
            val bannerHint = "${fileName.orEmpty()} ${rows.take(12).flatten().joinToString(" ")}"
            val fallbackBank = SupportedBanks.detectBank(bannerHint, selectedBank) ?: "Bank Statement"
            val txns = parseTableRows(rows, fallbackBank, selectedBank, StatementFormat.EXCEL_XLSX.label, customRules)
            if (txns.size > bestTxns.size || (bestRows.isEmpty() && rows.isNotEmpty())) {
                bestRows = rows
                bestTxns = txns
                bestFallbackBank = fallbackBank
            }
        }

        val resolvedBank = resolveStatementBank(bestTxns, bestFallbackBank, selectedBank)
        return ParsedStatementResult(StatementFormat.EXCEL_XLSX, resolvedBank, bestRows.size, bestTxns)
    }

    fun parseOfx(
        content: String,
        fileName: String? = null,
        selectedBank: String = SupportedBanks.AUTO_DETECT,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): ParsedStatementResult {
        val bank = SupportedBanks.detectBank("${fileName.orEmpty()} ${content.take(800)}", selectedBank)
            ?: "Bank Statement"

        val blocks = Regex("<STMTTRN>(.*?)(?:</STMTTRN>|(?=<STMTTRN>)|</BANKTRANLIST>)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(content)
            .map { it.groupValues[1] }
            .toList()

        val txns = mutableListOf<MoneyTransaction>()
        for (block in blocks) {
            val amtRaw = extractOfxTag(block, "TRNAMT") ?: continue
            val signedAmt = parseSignedAmount(amtRaw) ?: continue
            if (signedAmt == 0.0) continue

            val trnType = extractOfxTag(block, "TRNTYPE").orEmpty().uppercase(Locale.ROOT)
            val isCredit = when {
                trnType == "CREDIT" || trnType == "DEP" || trnType == "INT" -> true
                trnType == "DEBIT" || trnType == "ATM" || trnType == "POS" -> false
                else -> signedAmt > 0.0
            }
            val amount = kotlin.math.abs(signedAmt)
            val dateRaw = extractOfxTag(block, "DTPOSTED")?.take(8).orEmpty()
            val timestamp = parseDate(dateRaw) ?: System.currentTimeMillis()
            val name = extractOfxTag(block, "NAME").orEmpty()
            val memo = extractOfxTag(block, "MEMO").orEmpty()
            val fitId = extractOfxTag(block, "FITID")
            val desc = listOf(name, memo).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { "Bank Transaction" }
            val merchant = extractMerchantFromNarration(if (name.isNotBlank()) name else desc)
            val type = if (isCredit) TransactionType.CREDIT else TransactionType.DEBIT
            val mode = detectMode(desc)
            val category = TransactionCategorizer.categorize(merchant, desc, type, customRules)
            val dedupKey = buildDedupKey(fitId, dateRaw, type, amount, desc)

            txns += MoneyTransaction(
                amount = amount,
                type = type,
                merchant = merchant,
                category = category,
                paymentMode = mode,
                bankName = bank,
                accountMask = null,
                referenceId = fitId,
                balanceAfter = null,
                timestampMillis = timestamp,
                rawSms = desc,
                sender = "$bank · OFX",
                source = TransactionSource.PASTE,
                dedupKey = dedupKey
            )
        }
        return ParsedStatementResult(StatementFormat.OFX_QFX, bank, blocks.size, txns)
    }

    /**
     * Lightweight JSON parser avoiding external libraries (works identically on Android & JVM JUnit).
     * Supports top-level JSON array of objects OR {"transactions": [...]}.
     * Uses flexible key matching so arbitrary field names are recognized.
     */
    fun parseJson(
        content: String,
        fileName: String? = null,
        selectedBank: String = SupportedBanks.AUTO_DETECT,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): ParsedStatementResult {
        val fallbackBank = SupportedBanks.detectBank("${fileName.orEmpty()} ${content.take(500)}", selectedBank)
            ?: "Bank Statement"

        val objMatches = Regex("\\{[^{}]*\\}").findAll(content).map { it.value }.toList()
        val parsedObjs = objMatches.mapNotNull { obj ->
            val fields = parseFlatJsonObject(obj)
            fields.takeIf { it.size >= 2 }
        }
        val hasAnyNegative = parsedObjs.any { fields ->
            val amt = findJsonValue(fields, amountHeaderTokens, exclude = balanceHeaderTokens + refHeaderTokens)
            amt != null && (parseSignedAmount(amt) ?: 0.0) < 0.0
        }
        val hasAnyCrDrSuffix = parsedObjs.any { fields ->
            val amt = findJsonValue(fields, amountHeaderTokens, exclude = balanceHeaderTokens + refHeaderTokens)
                ?.trim()?.uppercase(Locale.ROOT).orEmpty()
            amt.endsWith("CR") || amt.endsWith("DR")
        }

        val txns = mutableListOf<MoneyTransaction>()
        for (fields in parsedObjs) {
            val rawDate = findJsonValue(fields, dateHeaderTokens).orEmpty()
            val timestamp = parseDate(rawDate) ?: continue
            val desc = findJsonValue(
                fields,
                descHeaderTokens,
                exclude = categoryHeaderTokens + modeHeaderTokens + accountHeaderTokens + refHeaderTokens
            ).orEmpty()
            if (desc.length < 2) continue

            val debitVal = parseAmount(findJsonValue(fields, debitHeaderTokens, exclude = dateHeaderTokens + balanceHeaderTokens)) ?: 0.0
            val creditVal = parseAmount(findJsonValue(fields, creditHeaderTokens, exclude = dateHeaderTokens + balanceHeaderTokens)) ?: 0.0
            val typeText = findJsonValue(fields, typeHeaderTokens).orEmpty().lowercase(Locale.ROOT)
            val noteText = findJsonValue(fields, noteHeaderTokens)?.ifBlank { null }
            val catText = findJsonValue(fields, categoryHeaderTokens).orEmpty()

            val (amount, type) = when {
                debitVal > 0.0 && creditVal <= 0.0 -> debitVal to TransactionType.DEBIT
                creditVal > 0.0 && debitVal <= 0.0 -> creditVal to TransactionType.CREDIT
                else -> {
                    val rawAmt = findJsonValue(fields, amountHeaderTokens, exclude = balanceHeaderTokens + refHeaderTokens + dateHeaderTokens) ?: continue
                    val signed = parseSignedAmount(rawAmt) ?: continue
                    if (signed == 0.0) continue
                    val resolvedType = inferTransactionType(
                        rawAmt = rawAmt,
                        signedAmt = signed,
                        typeText = typeText,
                        descAndContext = "$desc $catText ${noteText.orEmpty()}",
                        datasetHasMixedSigns = hasAnyNegative || hasAnyCrDrSuffix
                    )
                    kotlin.math.abs(signed) to resolvedType
                }
            }

            val accountText = findJsonValue(fields, accountHeaderTokens).orEmpty()
            val rowBank = SupportedBanks.detectBank(accountText, selectedBank) ?: fallbackBank
            val accountMask = extractAccountMask(accountText)
            val modeText = findJsonValue(fields, modeHeaderTokens).orEmpty()
            val mode = detectMode(if (modeText.isNotBlank()) "$modeText $desc" else desc)
            val refId = findJsonValue(fields, refHeaderTokens, exclude = dateHeaderTokens)?.ifBlank { null }
            val bal = parseAmount(findJsonValue(fields, balanceHeaderTokens))
            val merchant = extractMerchantFromNarration(desc)
            val category = resolveCategory(
                importedCategory = catText,
                merchant = merchant,
                context = "$desc ${noteText.orEmpty()}",
                type = type,
                customRules = customRules
            )

            txns += MoneyTransaction(
                amount = amount,
                type = type,
                merchant = merchant,
                category = category,
                paymentMode = mode,
                bankName = rowBank,
                accountMask = accountMask,
                referenceId = refId,
                balanceAfter = bal?.takeIf { it > 0.0 },
                timestampMillis = timestamp,
                rawSms = desc,
                sender = "$rowBank · JSON",
                source = TransactionSource.PASTE,
                dedupKey = buildDedupKey(refId, rawDate, type, amount, desc),
                note = noteText
            )
        }
        val resolvedBank = resolveStatementBank(txns, fallbackBank, selectedBank)
        return ParsedStatementResult(StatementFormat.JSON, resolvedBank, objMatches.size, txns)
    }

    private fun resolveStatementBank(
        txns: List<MoneyTransaction>,
        fallbackBank: String,
        selectedBank: String
    ): String {
        if (selectedBank != SupportedBanks.AUTO_DETECT) return selectedBank
        val banks = txns.mapNotNull { it.bankName?.takeIf { b -> b.isNotBlank() && b != "Bank Statement" } }.distinct()
        return when {
            banks.size == 1 -> banks.first()
            banks.size > 1 -> "Multi-Bank (${banks.size})"
            else -> fallbackBank
        }
    }

    private data class ColumnMap(
        val dateIdx: Int,
        val descIdx: Int,
        val debitIdx: Int?,
        val creditIdx: Int?,
        val amountIdx: Int?,
        val typeIdx: Int?,
        val modeIdx: Int?,
        val accountIdx: Int?,
        val refIdx: Int?,
        val balanceIdx: Int?,
        val categoryIdx: Int?,
        val noteIdx: Int?
    )

    private fun parseTableRows(
        rows: List<List<String>>,
        fallbackBank: String,
        selectedBank: String,
        formatLabel: String,
        customRules: Map<String, FlowCategory>
    ): List<MoneyTransaction> {
        val detected = detectColumnsUniversal(rows) ?: return emptyList()
        val (headerIdx, colMap) = detected
        val dataStart = headerIdx + 1
        if (dataStart >= rows.size) return emptyList()

        // Inspect dataset signs once so single-column all-positive ledgers classify expenses as DEBIT
        val amtCol = colMap.amountIdx
        val datasetHasMixedSigns = if (amtCol != null && colMap.typeIdx == null) {
            rows.drop(dataStart).any { cols ->
                val raw = cols.getOrNull(amtCol)?.trim().orEmpty()
                if (raw.isEmpty()) return@any false
                val upper = raw.uppercase(Locale.ROOT)
                val signed = parseSignedAmount(raw) ?: 0.0
                signed < 0.0 || upper.endsWith("CR") || upper.endsWith("DR")
            }
        } else {
            false
        }

        val results = mutableListOf<MoneyTransaction>()
        for (i in dataStart until rows.size) {
            val cols = rows[i]
            val rawDate = cols.getOrNull(colMap.dateIdx)?.trim().orEmpty()
            val timestamp = parseDate(rawDate) ?: continue
            val rawDesc = cols.getOrNull(colMap.descIdx)?.trim().orEmpty()
            if (rawDesc.length < 2) continue
            if (isSummaryFooterRow(rawDesc)) continue

            val debitVal = colMap.debitIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0
            val creditVal = colMap.creditIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0
            val catText = colMap.categoryIdx?.let { cols.getOrNull(it)?.trim().orEmpty() }.orEmpty()
            val noteText = colMap.noteIdx?.let { cols.getOrNull(it)?.trim()?.ifBlank { null } }

            val (amount, type) = when {
                debitVal > 0.0 && creditVal <= 0.0 -> debitVal to TransactionType.DEBIT
                creditVal > 0.0 && debitVal <= 0.0 -> creditVal to TransactionType.CREDIT
                amtCol != null -> {
                    val rawAmt = cols.getOrNull(amtCol)?.trim().orEmpty()
                    val signed = parseSignedAmount(rawAmt) ?: continue
                    if (signed == 0.0) continue
                    val typeText = colMap.typeIdx?.let { cols.getOrNull(it)?.lowercase(Locale.ROOT).orEmpty() }.orEmpty()
                    val resolvedType = inferTransactionType(
                        rawAmt = rawAmt,
                        signedAmt = signed,
                        typeText = typeText,
                        descAndContext = "$rawDesc $catText ${noteText.orEmpty()}",
                        datasetHasMixedSigns = datasetHasMixedSigns
                    )
                    kotlin.math.abs(signed) to resolvedType
                }
                else -> continue
            }

            val accountText = colMap.accountIdx?.let { cols.getOrNull(it)?.trim().orEmpty() }.orEmpty()
            val rowBank = if (accountText.isNotBlank()) {
                SupportedBanks.detectBank(accountText, selectedBank) ?: fallbackBank
            } else {
                fallbackBank
            }
            val accountMask = extractAccountMask(accountText)

            val modeText = colMap.modeIdx?.let { cols.getOrNull(it)?.trim().orEmpty() }.orEmpty()
            val paymentMode = detectMode(if (modeText.isNotBlank()) "$modeText $rawDesc" else rawDesc)

            val refId = colMap.refIdx?.let { cols.getOrNull(it)?.trim()?.ifBlank { null } }
            val balanceAfter = colMap.balanceIdx?.let { parseAmount(cols.getOrNull(it)) }?.takeIf { it > 0.0 }
            val merchant = extractMerchantFromNarration(rawDesc)
            val category = resolveCategory(
                importedCategory = catText,
                merchant = merchant,
                context = "$rawDesc ${noteText.orEmpty()}",
                type = type,
                customRules = customRules
            )

            val combinedNote = when {
                !noteText.isNullOrBlank() -> noteText
                accountText.isNotBlank() && SupportedBanks.detectBank(accountText) == null -> accountText
                else -> null
            }

            results += MoneyTransaction(
                amount = amount,
                type = type,
                merchant = merchant,
                category = category,
                paymentMode = paymentMode,
                bankName = rowBank,
                accountMask = accountMask,
                referenceId = refId,
                balanceAfter = balanceAfter,
                timestampMillis = timestamp,
                rawSms = rawDesc,
                sender = "$rowBank · $formatLabel",
                source = TransactionSource.PASTE,
                dedupKey = buildDedupKey(refId, rawDate, type, amount, rawDesc),
                note = combinedNote
            )
        }
        return results
    }

    /**
     * Stage 1: Flexible semantic header detection validated against actual rows below.
     * Stage 2: Content-based heuristic inference when headers are unrecognized or missing.
     * Stage 3: Enrich header-matched maps with any unlabeled Mode/Account/Category/Ref columns.
     */
    private fun detectColumnsUniversal(rows: List<List<String>>): Pair<Int, ColumnMap>? {
        val maxScan = minOf(rows.size, 40)

        // Stage 1: Header-based detection with row validation
        for (i in 0 until maxScan) {
            val row = rows[i]
            val candidate = detectColumnsByHeaders(row) ?: continue
            val sampleRows = rows.subList(minOf(i + 1, rows.size), minOf(i + 25, rows.size))
            if (sampleRows.isEmpty() || countValidSampleRows(sampleRows, candidate) > 0) {
                val enriched = enrichOptionalColumnsByContent(sampleRows, candidate)
                return i to enriched
            }
        }

        // Stage 2: Content-based detection (works even with completely custom or missing headers)
        val startRow = if (rows.size >= 2 && !rowLooksLikeData(rows[0])) 1 else 0
        val headerIdx = startRow - 1
        val sampleRows = rows.subList(startRow, minOf(startRow + 40, rows.size))
        if (sampleRows.isEmpty()) return null
        val inferred = inferColumnsByContent(sampleRows, headerRow = if (headerIdx >= 0) rows[headerIdx] else null)
            ?: return null
        return headerIdx to inferred
    }

    private fun countValidSampleRows(sampleRows: List<List<String>>, map: ColumnMap): Int {
        var valid = 0
        for (cols in sampleRows) {
            val dateOk = parseDate(cols.getOrNull(map.dateIdx).orEmpty()) != null
            val descOk = cols.getOrNull(map.descIdx)?.trim().orEmpty().length >= 2
            val amtOk = (map.debitIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0) > 0.0 ||
                (map.creditIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0) > 0.0 ||
                (map.amountIdx?.let { parseSignedAmount(cols.getOrNull(it).orEmpty()) } ?: 0.0) != 0.0
            if (dateOk && descOk && amtOk) valid++
        }
        return valid
    }

    private fun rowLooksLikeData(row: List<String>): Boolean {
        val nonBlank = row.filter { it.isNotBlank() }
        if (nonBlank.size < 2) return false
        val hasDate = nonBlank.any { parseDate(it) != null }
        val hasAmt = nonBlank.any { val v = parseSignedAmount(it); v != null && v != 0.0 && parseDate(it) == null }
        return hasDate && hasAmt
    }

    private fun detectColumnsByHeaders(headers: List<String>): ColumnMap? {
        if (headers.count { it.isNotBlank() } < 3) return null
        val norm = headers.map { normalizeHeader(it) }

        val dateIdx = bestHeaderIndex(
            norm = norm,
            tokens = dateHeaderTokens,
            exactBoost = listOf("date", "txn date", "transaction date", "value date", "value dt", "posting date"),
            exclude = listOf("update", "export", "generated", "period")
        )
        val balanceIdx = bestHeaderIndex(
            norm = norm,
            tokens = balanceHeaderTokens,
            exactBoost = listOf("balance", "closing balance", "available balance", "running balance")
        )
        val refIdx = bestHeaderIndex(
            norm = norm,
            tokens = refHeaderTokens,
            exactBoost = listOf("ref", "ref rrn", "rrn", "utr", "chq ref no", "reference", "transaction id", "txn id", "order id"),
            exclude = listOf("date", "amount", "amt")
        )
        val categoryIdx = bestHeaderIndex(
            norm = norm,
            tokens = categoryHeaderTokens,
            exactBoost = listOf("category", "cat", "group", "tag")
        )
        val modeIdx = bestHeaderIndex(
            norm = norm,
            tokens = modeHeaderTokens,
            exactBoost = listOf("payment mode", "mode", "method", "payment method", "channel")
        )
        val accountIdx = bestHeaderIndex(
            norm = norm,
            tokens = accountHeaderTokens,
            exactBoost = listOf("account", "bank", "bank name", "card", "wallet", "source"),
            exclude = listOf("date", "amount", "amt", "number of")
        )
        val typeIdx = bestHeaderIndex(
            norm = norm,
            tokens = typeHeaderTokens,
            exactBoost = listOf("type", "dr cr", "cr dr", "txn type", "transaction type"),
            exclude = listOf("account", "payment", "card", "category")
        )
        val debitIdx = bestHeaderIndex(
            norm = norm,
            tokens = debitHeaderTokens,
            exactBoost = listOf("debit", "withdrawal", "withdrawal amt", "paid out", "expense", "dr"),
            exclude = listOf("credit", "date", "card")
        )
        val creditIdx = bestHeaderIndex(
            norm = norm,
            tokens = creditHeaderTokens,
            exactBoost = listOf("credit", "deposit", "deposit amt", "paid in", "income", "cr"),
            exclude = listOf("debit", "date", "card")
        )
        val amountExclude = listOf("balance", "bal", "date", "debit", "credit", "withdrawal", "deposit", "ref", "rrn", "utr", "id", "account", "card")
        val amountIdx = bestHeaderIndex(
            norm = norm,
            tokens = amountHeaderTokens,
            exactBoost = listOf("amount", "amount inr", "txn amount", "transaction amount", "amt", "total", "value"),
            exclude = amountExclude
        )?.takeIf { it != debitIdx && it != creditIdx && it != balanceIdx && it != dateIdx }

        val usedNonDesc = setOfNotNull(dateIdx, balanceIdx, refIdx, categoryIdx, modeIdx, accountIdx, typeIdx, debitIdx, creditIdx, amountIdx)
        val descIdx = bestHeaderIndex(
            norm = norm,
            tokens = descHeaderTokens,
            exactBoost = listOf("merchant payee", "merchant", "payee", "narration", "description", "particulars", "details"),
            exclude = listOf("date", "amount", "amt", "id", "type", "mode", "method", "category", "bank", "account"),
            disallow = usedNonDesc
        ) ?: return null

        val noteIdx = bestHeaderIndex(
            norm = norm,
            tokens = noteHeaderTokens,
            exactBoost = listOf("notes", "note", "comments", "comment"),
            disallow = usedNonDesc + descIdx
        )

        if (dateIdx == null || (debitIdx == null && creditIdx == null && amountIdx == null)) {
            return null
        }

        // Handle "Dr" / "Cr" exact-word single-letter columns missed by multi-char substring tokens
        val finalDebit = debitIdx ?: norm.indexOfFirst { it == "dr" || it == "out" }.takeIf { it >= 0 && it != dateIdx && it != descIdx && it != creditIdx }
        val finalCredit = creditIdx ?: norm.indexOfFirst { it == "cr" || it == "in" }.takeIf { it >= 0 && it != dateIdx && it != descIdx && it != finalDebit }

        return ColumnMap(
            dateIdx = dateIdx,
            descIdx = descIdx,
            debitIdx = finalDebit,
            creditIdx = finalCredit,
            amountIdx = amountIdx,
            typeIdx = typeIdx,
            modeIdx = modeIdx,
            accountIdx = accountIdx,
            refIdx = refIdx,
            balanceIdx = balanceIdx,
            categoryIdx = categoryIdx,
            noteIdx = noteIdx
        )
    }

    private fun bestHeaderIndex(
        norm: List<String>,
        tokens: List<String>,
        exactBoost: List<String> = emptyList(),
        exclude: List<String> = emptyList(),
        disallow: Set<Int> = emptySet()
    ): Int? {
        var bestIdx = -1
        var bestScore = 0
        for ((idx, header) in norm.withIndex()) {
            if (idx in disallow || header.isBlank()) continue
            val words = header.split(" ").filter { it.isNotBlank() }
            if (exclude.any { ex -> hasToken(header, words, ex) }) continue

            var score = 0
            if (exactBoost.contains(header)) score += 100
            for (token in tokens) {
                if (hasToken(header, words, token)) {
                    score = maxOf(score, if (header == token) 90 else 40 + token.length)
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestIdx = idx
            }
        }
        return bestIdx.takeIf { it >= 0 }
    }

    private fun hasToken(header: String, words: List<String>, token: String): Boolean {
        return when {
            token.contains(" ") -> header.contains(token)
            token.length <= 3 -> words.any { it == token }
            else -> words.any { it == token || it.startsWith(token) } || header.contains(token)
        }
    }

    private fun normalizeHeader(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace("₹", " inr ")
            .replace("$", " usd ")
            .replace("€", " eur ")
            .replace("£", " gbp ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /**
     * Infers column roles directly from cell value distributions when headers are unknown or absent.
     */
    private fun inferColumnsByContent(sampleRows: List<List<String>>, headerRow: List<String>?): ColumnMap? {
        val maxCols = sampleRows.maxOfOrNull { it.size } ?: 0
        if (maxCols < 3) return null

        val cols = (0 until maxCols).map { c ->
            sampleRows.map { it.getOrNull(c)?.trim().orEmpty() }.filter { it.isNotEmpty() }
        }

        val used = mutableSetOf<Int>()

        // 1. Date column
        val dateIdx = (0 until maxCols).map { c ->
            val vals = cols[c]
            val ratio = if (vals.isEmpty()) 0.0 else vals.count { parseDateStrict(it) != null }.toDouble() / vals.size
            c to ratio
        }.filter { it.second >= 0.4 }.maxByOrNull { it.second }?.first ?: return null
        used += dateIdx

        // 2. Reference / RRN / ID column (long alphanumeric codes with digits)
        val refIdx = (0 until maxCols).firstOrNull { c ->
            c !in used && isRefColumn(cols[c])
        }?.also { used += it }

        // 3. Type column (DR / CR / Debit / Credit / Expense / Income)
        val typeIdx = (0 until maxCols).firstOrNull { c ->
            c !in used && isTypeColumn(cols[c])
        }?.also { used += it }

        // 4. Payment mode column
        val modeIdx = (0 until maxCols).firstOrNull { c ->
            c !in used && isModeColumn(cols[c])
        }?.also { used += it }

        // 5. Account / Bank column
        val accountIdx = (0 until maxCols).firstOrNull { c ->
            c !in used && isAccountColumn(cols[c])
        }?.also { used += it }

        // 6. Numeric columns (candidate Amount / Debit / Credit / Balance)
        val numericCols = (0 until maxCols).filter { c ->
            c !in used && isNumericAmountColumn(cols[c])
        }
        if (numericCols.isEmpty()) return null

        val balanceIdx = numericCols.firstOrNull { c ->
            val h = headerRow?.getOrNull(c).orEmpty()
            normalizeHeader(h).let { it.contains("balance") || it == "bal" }
        }?.also { used += it }

        val amtCandidates = numericCols.filter { it != balanceIdx }
        if (amtCandidates.isEmpty()) return null

        var debitIdx: Int? = null
        var creditIdx: Int? = null
        var amountIdx: Int? = null

        if (amtCandidates.size >= 2 && areComplementaryDebitCreditColumns(sampleRows, amtCandidates[0], amtCandidates[1])) {
            debitIdx = amtCandidates[0]
            creditIdx = amtCandidates[1]
            used += debitIdx
            used += creditIdx
        } else {
            amountIdx = amtCandidates.first()
            used += amountIdx
        }

        // 7. Description / Merchant column (text with highest coverage, diversity & meaningful length)
        val descIdx = (0 until maxCols).filter { c ->
            c !in used && cols[c].isNotEmpty()
        }.map { c ->
            val vals = cols[c]
            val coverage = vals.size.toDouble() / sampleRows.size.coerceAtLeast(1)
            val alphaShare = vals.count { v -> v.any { it.isLetter() } }.toDouble() / vals.size
            val uniqueRatio = vals.distinct().size.toDouble() / vals.size
            val avgLen = vals.map { it.length }.average()
            val score = coverage * 10.0 + alphaShare * 8.0 + uniqueRatio * 8.0 + minOf(avgLen, 35.0) / 10.0
            c to score
        }.filter { it.second >= 8.0 }.maxByOrNull { it.second }?.first ?: return null
        used += descIdx

        val categoryIdx = (0 until maxCols).firstOrNull { c ->
            c !in used && isCategoryColumn(cols[c])
        }?.also { used += it }

        val noteIdx = (0 until maxCols).firstOrNull { c ->
            c !in used && cols[c].any { v -> v.any { it.isLetter() } && v.length >= 3 }
        }

        return ColumnMap(
            dateIdx = dateIdx,
            descIdx = descIdx,
            debitIdx = debitIdx,
            creditIdx = creditIdx,
            amountIdx = amountIdx,
            typeIdx = typeIdx,
            modeIdx = modeIdx,
            accountIdx = accountIdx,
            refIdx = refIdx,
            balanceIdx = balanceIdx,
            categoryIdx = categoryIdx,
            noteIdx = noteIdx
        )
    }

    private fun enrichOptionalColumnsByContent(sampleRows: List<List<String>>, map: ColumnMap): ColumnMap {
        if (sampleRows.isEmpty()) return map
        val maxCols = sampleRows.maxOfOrNull { it.size } ?: return map
        val used = mutableSetOf(map.dateIdx, map.descIdx)
        map.debitIdx?.let { used += it }
        map.creditIdx?.let { used += it }
        map.amountIdx?.let { used += it }
        map.typeIdx?.let { used += it }
        map.modeIdx?.let { used += it }
        map.accountIdx?.let { used += it }
        map.refIdx?.let { used += it }
        map.balanceIdx?.let { used += it }
        map.categoryIdx?.let { used += it }
        map.noteIdx?.let { used += it }

        var modeIdx = map.modeIdx
        var accountIdx = map.accountIdx
        var refIdx = map.refIdx
        var typeIdx = map.typeIdx
        var categoryIdx = map.categoryIdx

        for (c in 0 until maxCols) {
            if (c in used) continue
            val vals = sampleRows.map { it.getOrNull(c)?.trim().orEmpty() }.filter { it.isNotEmpty() }
            if (vals.isEmpty()) continue
            when {
                typeIdx == null && isTypeColumn(vals) -> { typeIdx = c; used += c }
                modeIdx == null && isModeColumn(vals) -> { modeIdx = c; used += c }
                accountIdx == null && isAccountColumn(vals) -> { accountIdx = c; used += c }
                refIdx == null && isRefColumn(vals) -> { refIdx = c; used += c }
                categoryIdx == null && isCategoryColumn(vals) -> { categoryIdx = c; used += c }
            }
        }
        return map.copy(typeIdx = typeIdx, modeIdx = modeIdx, accountIdx = accountIdx, refIdx = refIdx, categoryIdx = categoryIdx)
    }

    private fun isRefColumn(vals: List<String>): Boolean {
        if (vals.isEmpty()) return false
        val matches = vals.count { v ->
            !v.contains(' ') && v.length in 6..36 && v.any { it.isDigit() } &&
                v.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '/' } &&
                parseDateStrict(v) == null &&
                (v.count { it.isDigit() } >= 4 && !v.contains('.'))
        }
        return matches.toDouble() / vals.size >= 0.5
    }

    private fun isTypeColumn(vals: List<String>): Boolean {
        if (vals.isEmpty() || vals.distinct().size > 8) return false
        val valid = setOf("dr", "cr", "d", "c", "debit", "credit", "expense", "income", "withdrawal", "deposit", "paid", "received", "out", "in")
        val matches = vals.count { v -> valid.contains(v.lowercase(Locale.ROOT).trim('.')) }
        return matches.toDouble() / vals.size >= 0.7
    }

    private fun isModeColumn(vals: List<String>): Boolean {
        if (vals.isEmpty() || vals.distinct().size > 12) return false
        val tokens = listOf("upi", "card", "online", "billdesk", "neft", "imps", "rtgs", "atm", "cash", "wallet", "net banking", "netbanking", "pos", "paytm", "gpay", "phonepe")
        val matches = vals.count { v -> val l = v.lowercase(Locale.ROOT); tokens.any { l.contains(it) } }
        return matches.toDouble() / vals.size >= 0.5
    }

    private fun isAccountColumn(vals: List<String>): Boolean {
        if (vals.isEmpty() || vals.distinct().size > 16) return false
        val matches = vals.count { v ->
            SupportedBanks.detectBank(v) != null ||
                v.contains("••") || v.contains("**") ||
                Regex("\\b(xx|a/c|acct|account|receipt|card|wallet)\\b", RegexOption.IGNORE_CASE).containsMatchIn(v)
        }
        return matches.toDouble() / vals.size >= 0.4
    }

    private fun isCategoryColumn(vals: List<String>): Boolean {
        if (vals.size < 3) return false
        val uniq = vals.distinct().size
        val alphaShare = vals.count { v -> v.any { it.isLetter() } }.toDouble() / vals.size
        return alphaShare >= 0.8 && uniq in 2..minOf(20, (vals.size * 0.75).toInt().coerceAtLeast(2))
    }

    private fun isNumericAmountColumn(vals: List<String>): Boolean {
        if (vals.isEmpty()) return false
        val matches = vals.count { v ->
            if (parseDateStrict(v) != null) return@count false
            val cleanedDigits = v.replace(Regex("[^0-9]"), "")
            // Exclude long reference numbers / RRNs (10+ digits with no decimal or currency sign)
            val hasCurrencyOrDecimal = v.contains('.') || v.contains(',') || v.contains('₹') ||
                v.contains('$') || v.contains('€') || v.contains('£') ||
                v.lowercase(Locale.ROOT).contains("inr") || v.lowercase(Locale.ROOT).contains("rs")
            if (cleanedDigits.length >= 10 && !hasCurrencyOrDecimal) return@count false
            parseSignedAmount(v) != null
        }
        return matches.toDouble() / vals.size >= 0.4
    }

    private fun areComplementaryDebitCreditColumns(rows: List<List<String>>, colA: Int, colB: Int): Boolean {
        var either = 0
        var bothPositive = 0
        for (row in rows) {
            val a = parseAmount(row.getOrNull(colA)) ?: 0.0
            val b = parseAmount(row.getOrNull(colB)) ?: 0.0
            if (a > 0.0 || b > 0.0) either++
            if (a > 0.0 && b > 0.0) bothPositive++
        }
        return either > 0 && bothPositive.toDouble() / either < 0.25
    }

    private fun isSummaryFooterRow(desc: String): Boolean {
        val lower = desc.lowercase(Locale.ROOT).trim()
        return lower == "total" || lower == "grand total" || lower == "sub total" ||
            lower == "subtotal" || lower.startsWith("total ") || lower.startsWith("closing balance") ||
            lower.startsWith("opening balance")
    }

    private fun inferTransactionType(
        rawAmt: String,
        signedAmt: Double,
        typeText: String,
        descAndContext: String,
        datasetHasMixedSigns: Boolean
    ): TransactionType {
        val upperAmt = rawAmt.trim().uppercase(Locale.ROOT)
        return when {
            typeText.contains("cr") || typeText.contains("credit") || typeText.contains("income") ||
                typeText.contains("deposit") || typeText == "in" || typeText == "c" -> TransactionType.CREDIT
            typeText.contains("dr") || typeText.contains("debit") || typeText.contains("expense") ||
                typeText.contains("withdrawal") || typeText == "out" || typeText == "d" -> TransactionType.DEBIT
            upperAmt.endsWith("CR") -> TransactionType.CREDIT
            upperAmt.endsWith("DR") -> TransactionType.DEBIT
            signedAmt < 0.0 -> TransactionType.DEBIT
            datasetHasMixedSigns -> TransactionType.CREDIT
            else -> {
                val lower = descAndContext.lowercase(Locale.ROOT)
                if (incomeKeywords.any { lower.contains(it) }) TransactionType.CREDIT else TransactionType.DEBIT
            }
        }
    }

    private fun resolveCategory(
        importedCategory: String,
        merchant: String,
        context: String,
        type: TransactionType,
        customRules: Map<String, FlowCategory>
    ): FlowCategory {
        // User-learned merchant rules always take highest priority
        val key = TransactionCategorizer.normalizeMerchantKey(merchant)
        if (key.isNotBlank()) {
            customRules[key]?.let { return it }
            customRules.entries.firstOrNull { (ruleKey, _) ->
                ruleKey.length >= 3 && key.contains(ruleKey)
            }?.let { return it.value }
        }
        val mapped = mapImportedCategory(importedCategory)
        if (mapped != null) return mapped
        return TransactionCategorizer.categorize(merchant, context, type, customRules)
    }

    private fun mapImportedCategory(raw: String): FlowCategory? {
        val l = raw.lowercase(Locale.ROOT).trim()
        if (l.isBlank() || l.contains("uncategorized") || l.contains("unsplit") || l == "other" || l == "misc") {
            return null
        }
        return when {
            l.contains("refund") || l.contains("cashback") || l.contains("reversal") || l.contains("reward") -> FlowCategory.REFUND
            l.contains("salary") || l.contains("payroll") || l.contains("income") || l.contains("wage") || l.contains("stipend") || l.contains("bonus") -> FlowCategory.SALARY
            l.contains("invest") || l.contains("sip") || l.contains("mutual") || l.contains("stock") || l.contains("equity") -> FlowCategory.INVESTMENTS
            l.contains("grocer") || l.contains("mart") || l.contains("supermarket") || l.contains("vegetable") -> FlowCategory.GROCERIES
            l.contains("dining") || l.contains("food") || l.contains("restaurant") || l.contains("delivery") || l.contains("cafe") || l.contains("meal") -> FlowCategory.FOOD
            l.contains("transport") || l.contains("fuel") || l.contains("petrol") || l.contains("travel") || l.contains("commute") || l.contains("cab") || l.contains("fastag") || l.contains("toll") -> FlowCategory.TRANSPORT
            l.contains("shop") || l.contains("household") || l.contains("retail") || l.contains("apparel") || l.contains("fashion") || l.contains("cloth") -> FlowCategory.SHOPPING
            l.contains("utilit") || l.contains("telecom") || l.contains("bill") || l.contains("insurance") || l.contains("lic") || l.contains("electric") || l.contains("water") || l.contains("gas") || l.contains("mobile") || l.contains("broadband") || l.contains("recharge") || l.contains("emi") || l.contains("loan") -> FlowCategory.BILLS
            l.contains("entertain") || l.contains("subscription") || l.contains("movie") || l.contains("media") || l.contains("music") || l.contains("ott") || l.contains("gaming") -> FlowCategory.ENTERTAINMENT
            l.contains("health") || l.contains("pharmac") || l.contains("medical") || l.contains("medicine") || l.contains("hospital") || l.contains("clinic") || l.contains("doctor") || l.contains("gym") || l.contains("fitness") -> FlowCategory.HEALTH
            l.contains("rent") || l.contains("housing") || l.contains("lease") || l.contains("maintenance") -> FlowCategory.RENT
            l.contains("transfer") || l.contains("p2p") -> FlowCategory.TRANSFERS
            else -> null
        }
    }

    private fun extractAccountMask(raw: String): String? {
        if (raw.isBlank()) return null
        val m = Regex("(?:••|\\*{2,}|x{2,}|X{2,})\\s*(\\d{2,4})").find(raw)
        return m?.let { "••${it.groupValues[1]}" }
    }

    private fun findJsonValue(
        fields: Map<String, String>,
        tokens: List<String>,
        exclude: List<String> = emptyList()
    ): String? {
        val normEntries = fields.entries.map { (k, v) -> normalizeHeader(k) to v }
        for ((nk, v) in normEntries) {
            val words = nk.split(" ").filter { it.isNotBlank() }
            if (exclude.any { hasToken(nk, words, it) }) continue
            if (tokens.any { hasToken(nk, words, it) }) return v
        }
        return null
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val doc = newSafeDocumentBuilder().parse(stream)
        val siNodes = elementsByLocalName(doc.documentElement, "si")
        val list = ArrayList<String>(siNodes.size)
        for (node in siNodes) {
            val tNodes = elementsByLocalName(node, "t")
            val sb = StringBuilder()
            for (t in tNodes) {
                sb.append(t.textContent.orEmpty())
            }
            list += sb.toString()
        }
        return list
    }

    private fun parseWorksheetRows(stream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val doc = newSafeDocumentBuilder().parse(stream)
        val rowNodes = elementsByLocalName(doc.documentElement, "row")
        val result = ArrayList<List<String>>()
        for (rowEl in rowNodes) {
            val cells = elementsByLocalName(rowEl, "c")
            val rowMap = sortedMapOf<Int, String>()
            var maxCol = -1
            for (cell in cells) {
                val ref = cell.getAttribute("r")
                val colIdx = columnRefToIndex(ref).takeIf { it >= 0 } ?: (maxCol + 1)
                val type = cell.getAttribute("t")
                val rawVal = firstChildByLocalName(cell, "v")?.textContent.orEmpty()
                val text = when (type) {
                    "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                    "inlineStr" -> {
                        val isNode = firstChildByLocalName(cell, "is")
                        extractText(isNode)
                    }
                    "str", "d" -> rawVal
                    else -> rawVal
                }.trim()
                if (text.isNotEmpty()) {
                    rowMap[colIdx] = text
                    if (colIdx > maxCol) maxCol = colIdx
                }
            }
            if (maxCol >= 0) {
                result += (0..maxCol).map { rowMap[it].orEmpty() }
            }
        }
        return result
    }

    private fun elementsByLocalName(parent: Element?, localName: String): List<Element> {
        if (parent == null) return emptyList()
        val out = mutableListOf<Element>()
        fun walk(list: NodeList) {
            for (i in 0 until list.length) {
                val n = list.item(i)
                if (n is Element) {
                    val name = n.localName ?: n.tagName.substringAfter(':')
                    if (name == localName) {
                        out += n
                    } else if (n.hasChildNodes()) {
                        walk(n.childNodes)
                    }
                }
            }
        }
        walk(parent.childNodes)
        return out
    }

    private fun firstChildByLocalName(parent: Element, localName: String): Element? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n is Element) {
                val name = n.localName ?: n.tagName.substringAfter(':')
                if (name == localName) return n
            }
        }
        return null
    }

    private fun extractText(node: Node?): String = node?.textContent.orEmpty()

    private fun newSafeDocumentBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newDocumentBuilder()

    private fun columnRefToIndex(cellRef: String): Int {
        var idx = 0
        var hasLetter = false
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                hasLetter = true
                idx = idx * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                hasLetter = true
                idx = idx * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return if (hasLetter) idx - 1 else -1
    }

    private fun detectDelimiter(lines: List<String>): Char {
        val candidates = listOf(',', '\t', ';', '|')
        var best = ','
        var bestScore = -1
        for (delim in candidates) {
            val score = lines.count { it.count { c -> c == delim } >= 2 }
            if (score > bestScore) {
                bestScore = score
                best = delim
            }
        }
        return best
    }

    fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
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
                c == delimiter && !inQuotes -> {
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

    private fun extractOfxTag(block: String, tag: String): String? =
        Regex("<$tag>([^<\\r\\n]+)", RegexOption.IGNORE_CASE).find(block)?.groupValues?.getOrNull(1)?.trim()

    private fun parseFlatJsonObject(obj: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val pairRegex = Regex("\"([^\"]+)\"\\s*:\\s*(?:\"((?:\\\\.|[^\"])*)\"|([0-9.\\-]+|true|false|null))")
        for (m in pairRegex.findAll(obj)) {
            val key = m.groupValues[1]
            val value = m.groupValues[2].ifEmpty { m.groupValues[3] }
            if (value != "null") {
                map[key] = value.replace("\\\"", "\"")
            }
        }
        return map
    }

    private fun extractMerchantFromNarration(narration: String): String {
        val clean = narration.replace(Regex("\\s+"), " ").trim()
        val slashMatch = Regex("UPI/(?:DR|CR|P2M|P2A)?/?\\d+/([^/]+)", RegexOption.IGNORE_CASE).find(clean)
        if (slashMatch != null) return prettyTitle(slashMatch.groupValues[1])
        val dashParts = clean.split("-").map { it.trim() }.filter { it.isNotBlank() }
        if (dashParts.size >= 2 && dashParts[0].equals("UPI", ignoreCase = true)) {
            if (dashParts[1].any { it.isLetter() }) return prettyTitle(dashParts[1])
        }
        return prettyTitle(clean.take(40))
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
            .take(40)
    }

    private fun detectMode(desc: String): PaymentMode {
        val lower = desc.lowercase(Locale.ROOT)
        return when {
            lower.contains("upi") || lower.contains("@ok") || lower.contains("@ybl") || lower.contains("@ibl") || lower.contains("gpay") || lower.contains("phonepe") -> PaymentMode.UPI
            lower.contains("atm") || lower.contains("cash wdl") -> PaymentMode.ATM
            lower.contains("pos ") || lower.contains("debit card") -> PaymentMode.DEBIT_CARD
            lower.contains("credit card") || lower.contains("cc ") -> PaymentMode.CREDIT_CARD
            lower.contains("cash") -> PaymentMode.CASH
            lower.contains("neft") || lower.contains("imps") || lower.contains("rtgs") || lower.contains("online") || lower.contains("net banking") || lower.contains("netbanking") || lower.contains("billdesk") -> PaymentMode.NET_BANKING
            lower.contains("paytm") || lower.contains("wallet") -> PaymentMode.WALLET
            else -> PaymentMode.BANK_TRANSFER
        }
    }

    private fun parseDateStrict(raw: String): Long? {
        if (raw.isBlank()) return null
        val serial = raw.toDoubleOrNull()
        if (serial != null && serial in 35000.0..65000.0) {
            return excelSerialToMillis(serial)
        }
        if (raw.none { it == '-' || it == '/' || it == '.' || it == ' ' } && raw.length != 8) {
            return null
        }
        return parseDate(raw)
    }

    private fun parseDate(raw: String): Long? {
        if (raw.isBlank()) return null
        val serial = raw.toDoubleOrNull()
        if (serial != null && serial in 20000.0..80000.0) {
            return excelSerialToMillis(serial)
        }
        val isoTrimmed = raw.substringBefore('T').substringBefore(' ').trim().ifBlank { raw }
        for (pattern in dateFormats) {
            val sdf = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
            val parsed = runCatching { sdf.parse(isoTrimmed) }.getOrNull()
                ?: runCatching { sdf.parse(raw) }.getOrNull()
            if (parsed != null) return parsed.time
        }
        return null
    }

    private fun excelSerialToMillis(serial: Double): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, serial.toInt())
        }
        return cal.timeInMillis
    }

    private fun parseAmount(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace(",", "")
            .replace(" ", "")
            .replace(Regex("[^0-9.]"), "")
        if (cleaned.isBlank() || cleaned.count { it == '.' } > 1) return null
        return cleaned.toDoubleOrNull()
    }

    private fun parseSignedAmount(raw: String): Double? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val isNeg = trimmed.contains("-") || trimmed.contains("−") || trimmed.contains("–") ||
            (trimmed.startsWith("(") && trimmed.endsWith(")"))
        val value = parseAmount(trimmed) ?: return null
        return if (isNeg) -value else value
    }

    private fun buildDedupKey(
        refId: String?,
        rawDate: String,
        type: TransactionType,
        amount: Double,
        desc: String
    ): String {
        val basis = if (!refId.isNullOrBlank()) {
            "stmtref:${refId.uppercase(Locale.ROOT)}:$type:%.2f".format(Locale.US, amount)
        } else {
            "stmt:$rawDate:$type:%.2f:${desc.lowercase(Locale.ROOT).take(64)}".format(Locale.US, amount)
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(basis.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
    }
}

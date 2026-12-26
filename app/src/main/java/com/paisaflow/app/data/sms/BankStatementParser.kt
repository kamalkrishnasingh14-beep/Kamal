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
        "gpay" to "Google Pay"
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
 * Multi-bank, multi-format statement parser supporting:
 * - CSV (comma, semicolon, pipe, tab delimited)
 * - Excel XLSX (pure-JVM OOXML zip+XML parser, zero heavy dependencies)
 * - TSV / TXT bank exports
 * - OFX / QFX bank statement files
 * - JSON transaction export arrays
 */
object BankStatementParser {

    private val dateFormats = listOf(
        "dd/MM/yyyy", "dd/MM/yy",
        "dd-MM-yyyy", "dd-MM-yy",
        "yyyy-MM-dd", "yyyy/MM/dd",
        "dd MMM yyyy", "dd MMM yy",
        "dd-MMM-yyyy", "dd-MMM-yy",
        "dd/MMM/yyyy", "dd/MMM/yy",
        "MM/dd/yyyy", "yyyyMMdd"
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

        val delimiter = detectDelimiter(lines.take(15))
        val rows = lines.map { splitDelimitedLine(it, delimiter) }
        val bannerHint = "${fileName.orEmpty()} ${lines.take(12).joinToString(" ")}"
        val bank = SupportedBanks.detectBank(bannerHint, selectedBank) ?: "Bank Statement"
        val txns = parseTableRows(rows, bank, format.label, customRules)
        return ParsedStatementResult(format, bank, rows.size, txns)
    }

    /**
     * Pure-JVM/Android OOXML (.xlsx) reader: extracts xl/sharedStrings.xml and the first worksheet.
     * Supports shared strings (t="s"), inline strings (t="inlineStr"), formula string values (t="str"),
     * numbers, and Excel serial dates.
     */
    fun parseXlsx(
        bytes: ByteArray,
        fileName: String? = null,
        selectedBank: String = SupportedBanks.AUTO_DETECT,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): ParsedStatementResult {
        var sharedStringsBytes: ByteArray? = null
        var firstSheetBytes: ByteArray? = null
        var firstSheetName: String? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name.lowercase(Locale.ROOT)
                when {
                    name == "xl/sharedstrings.xml" -> sharedStringsBytes = zis.readBytes()
                    name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> {
                        if (firstSheetName == null || name < firstSheetName!!) {
                            firstSheetName = name
                            firstSheetBytes = zis.readBytes()
                        }
                    }
                }
                zis.closeEntry()
            }
        }

        val sheetData = firstSheetBytes
            ?: throw IllegalArgumentException("This .xlsx file does not contain a readable worksheet.")

        val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(ByteArrayInputStream(it)) }.orEmpty()
        val rows = parseWorksheetRows(ByteArrayInputStream(sheetData), sharedStrings)
        val bannerHint = "${fileName.orEmpty()} ${rows.take(12).flatten().joinToString(" ")}"
        val bank = SupportedBanks.detectBank(bannerHint, selectedBank) ?: "Bank Statement"
        val txns = parseTableRows(rows, bank, StatementFormat.EXCEL_XLSX.label, customRules)
        return ParsedStatementResult(StatementFormat.EXCEL_XLSX, bank, rows.size, txns)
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
     */
    fun parseJson(
        content: String,
        fileName: String? = null,
        selectedBank: String = SupportedBanks.AUTO_DETECT,
        customRules: Map<String, FlowCategory> = emptyMap()
    ): ParsedStatementResult {
        val bank = SupportedBanks.detectBank("${fileName.orEmpty()} ${content.take(500)}", selectedBank)
            ?: "Bank Statement"

        val objMatches = Regex("\\{[^{}]*\\}").findAll(content).map { it.value }.toList()
        val txns = mutableListOf<MoneyTransaction>()
        for (obj in objMatches) {
            val fields = parseFlatJsonObject(obj)
            if (fields.isEmpty()) continue
            val lower = fields.entries.associate { it.key.lowercase(Locale.ROOT) to it.value }
            val rawDate = lower["date"] ?: lower["txndate"] ?: lower["txn_date"] ?: lower["transactiondate"] ?: ""
            val timestamp = parseDate(rawDate) ?: System.currentTimeMillis()
            val desc = lower["description"] ?: lower["narration"] ?: lower["merchant"] ?: lower["remarks"] ?: lower["memo"] ?: ""
            if (desc.isBlank()) continue

            val debit = parseAmount(lower["debit"] ?: lower["withdrawal"]) ?: 0.0
            val credit = parseAmount(lower["credit"] ?: lower["deposit"]) ?: 0.0
            val (amount, type) = when {
                debit > 0.0 && credit <= 0.0 -> debit to TransactionType.DEBIT
                credit > 0.0 && debit <= 0.0 -> credit to TransactionType.CREDIT
                else -> {
                    val rawAmt = lower["amount"] ?: lower["txnamount"] ?: continue
                    val signed = parseSignedAmount(rawAmt) ?: continue
                    if (signed == 0.0) continue
                    val t = (lower["type"] ?: lower["dr_cr"] ?: "").lowercase(Locale.ROOT)
                    val isCr = when {
                        t.contains("cr") || t.contains("credit") || t.contains("income") -> true
                        t.contains("dr") || t.contains("debit") || t.contains("expense") -> false
                        else -> signed > 0.0
                    }
                    kotlin.math.abs(signed) to if (isCr) TransactionType.CREDIT else TransactionType.DEBIT
                }
            }
            val rowBank = SupportedBanks.detectBank(lower["bank"] ?: lower["bankname"] ?: "", bank) ?: bank
            val refId = (lower["ref"] ?: lower["reference"] ?: lower["utr"] ?: lower["id"])?.ifBlank { null }
            val bal = parseAmount(lower["balance"] ?: lower["bal"])
            val merchant = extractMerchantFromNarration(lower["merchant"] ?: desc)
            val category = TransactionCategorizer.categorize(merchant, desc, type, customRules)

            txns += MoneyTransaction(
                amount = amount,
                type = type,
                merchant = merchant,
                category = category,
                paymentMode = detectMode(desc),
                bankName = rowBank,
                accountMask = null,
                referenceId = refId,
                balanceAfter = bal?.takeIf { it > 0.0 },
                timestampMillis = timestamp,
                rawSms = desc,
                sender = "$rowBank · JSON",
                source = TransactionSource.PASTE,
                dedupKey = buildDedupKey(refId, rawDate, type, amount, desc)
            )
        }
        return ParsedStatementResult(StatementFormat.JSON, bank, objMatches.size, txns)
    }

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

    private fun parseTableRows(
        rows: List<List<String>>,
        bankName: String,
        formatLabel: String,
        customRules: Map<String, FlowCategory>
    ): List<MoneyTransaction> {
        var headerIdx = -1
        var colMap: ColumnMap? = null
        val maxScan = minOf(rows.size, 30)
        for (i in 0 until maxScan) {
            val detected = detectColumns(rows[i])
            if (detected != null) {
                headerIdx = i
                colMap = detected
                break
            }
        }
        if (headerIdx == -1 || colMap == null) return emptyList()

        val results = mutableListOf<MoneyTransaction>()
        for (i in (headerIdx + 1) until rows.size) {
            val cols = rows[i]
            val rawDate = cols.getOrNull(colMap.dateIdx)?.trim().orEmpty()
            val timestamp = parseDate(rawDate) ?: continue
            val rawDesc = cols.getOrNull(colMap.descIdx)?.trim().orEmpty()
            if (rawDesc.length < 2) continue

            val debitVal = colMap.debitIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0
            val creditVal = colMap.creditIdx?.let { parseAmount(cols.getOrNull(it)) } ?: 0.0
            val amtIdx = colMap.amountIdx

            val (amount, type) = when {
                debitVal > 0.0 && creditVal <= 0.0 -> debitVal to TransactionType.DEBIT
                creditVal > 0.0 && debitVal <= 0.0 -> creditVal to TransactionType.CREDIT
                amtIdx != null -> {
                    val rawAmt = cols.getOrNull(amtIdx)?.trim().orEmpty()
                    val signed = parseSignedAmount(rawAmt) ?: continue
                    if (signed == 0.0) continue
                    val typeText = colMap.typeIdx?.let { cols.getOrNull(it)?.lowercase(Locale.ROOT).orEmpty() }.orEmpty()
                    val isCr = when {
                        typeText.contains("cr") || typeText.contains("credit") || typeText.contains("income") -> true
                        typeText.contains("dr") || typeText.contains("debit") || typeText.contains("expense") -> false
                        rawAmt.uppercase(Locale.ROOT).endsWith("CR") -> true
                        rawAmt.uppercase(Locale.ROOT).endsWith("DR") -> false
                        else -> signed > 0.0
                    }
                    kotlin.math.abs(signed) to if (isCr) TransactionType.CREDIT else TransactionType.DEBIT
                }
                else -> continue
            }

            val refId = colMap.refIdx?.let { cols.getOrNull(it)?.trim()?.ifBlank { null } }
            val balanceAfter = colMap.balanceIdx?.let { parseAmount(cols.getOrNull(it)) }?.takeIf { it > 0.0 }
            val merchant = extractMerchantFromNarration(rawDesc)
            val category = TransactionCategorizer.categorize(merchant, rawDesc, type, customRules)

            results += MoneyTransaction(
                amount = amount,
                type = type,
                merchant = merchant,
                category = category,
                paymentMode = detectMode(rawDesc),
                bankName = bankName,
                accountMask = null,
                referenceId = refId,
                balanceAfter = balanceAfter,
                timestampMillis = timestamp,
                rawSms = rawDesc,
                sender = "$bankName · $formatLabel",
                source = TransactionSource.PASTE,
                dedupKey = buildDedupKey(refId, rawDate, type, amount, rawDesc)
            )
        }
        return results
    }

    private fun detectColumns(headers: List<String>): ColumnMap? {
        if (headers.size < 3) return null
        val norm = headers.map { it.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim() }

        val dateIdx = norm.indexOfFirst {
            it == "date" || it.contains("txn date") || it.contains("transaction date") ||
                it.contains("value date") || it.contains("value dt") || it.contains("posting date")
        }
        val descIdx = norm.indexOfFirst {
            it.contains("narration") || it.contains("description") || it.contains("particular") ||
                it.contains("remarks") || it.contains("merchant") || it.contains("details") ||
                it.contains("payee")
        }
        if (dateIdx == -1 || descIdx == -1) return null

        val debitIdx = norm.indexOfFirst {
            it.contains("debit") || it.contains("withdrawal") || it == "dr" || it.contains("paid out") || it.contains("spent")
        }.takeIf { it >= 0 }
        val creditIdx = norm.indexOfFirst {
            it.contains("credit") || it.contains("deposit") || it == "cr" || it.contains("paid in") || it.contains("received")
        }.takeIf { it >= 0 }
        val amountIdx = norm.indexOfFirst {
            it == "amount" || it.contains("txn amount") || it.contains("transaction amount") || it == "inr"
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
        return ColumnMap(dateIdx, descIdx, debitIdx, creditIdx, amountIdx, typeIdx, refIdx, balanceIdx)
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val doc = newSafeDocumentBuilder().parse(stream)
        val siNodes = doc.getElementsByTagName("si")
        val list = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val node = siNodes.item(i) as? Element ?: continue
            val tNodes = node.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            list += sb.toString()
        }
        return list
    }

    private fun parseWorksheetRows(stream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val doc = newSafeDocumentBuilder().parse(stream)
        val rowNodes = doc.getElementsByTagName("row")
        val result = ArrayList<List<String>>(rowNodes.length)
        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val cells = rowEl.getElementsByTagName("c")
            val rowMap = sortedMapOf<Int, String>()
            var maxCol = -1
            for (j in 0 until cells.length) {
                val cell = cells.item(j) as? Element ?: continue
                val ref = cell.getAttribute("r")
                val colIdx = columnRefToIndex(ref).takeIf { it >= 0 } ?: (maxCol + 1)
                if (colIdx > maxCol) maxCol = colIdx
                val type = cell.getAttribute("t")
                val rawVal = cell.getElementsByTagName("v").item(0)?.textContent.orEmpty()
                val text = when (type) {
                    "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                    "inlineStr" -> {
                        val isNode = cell.getElementsByTagName("is").item(0)
                        extractText(isNode)
                    }
                    "str" -> rawVal
                    else -> rawVal
                }.trim()
                rowMap[colIdx] = text
            }
            if (maxCol >= 0) {
                result += (0..maxCol).map { rowMap[it].orEmpty() }
            }
        }
        return result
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
            lower.contains("upi") || lower.contains("@ok") || lower.contains("@ybl") || lower.contains("@ibl") -> PaymentMode.UPI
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
        // Support Excel serial dates (e.g., 46017 or 46017.5 -> 2025/2026)
        val serial = raw.toDoubleOrNull()
        if (serial != null && serial in 20000.0..80000.0) {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, serial.toInt())
            }
            return cal.timeInMillis
        }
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
        return raw.replace(Regex("[^0-9.]"), "").toDoubleOrNull()
    }

    private fun parseSignedAmount(raw: String): Double? {
        val trimmed = raw.trim()
        val isNeg = trimmed.contains("-") || (trimmed.startsWith("(") && trimmed.endsWith(")"))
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

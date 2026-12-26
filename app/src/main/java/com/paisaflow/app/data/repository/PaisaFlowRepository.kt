package com.paisaflow.app.data.repository

import android.content.Context
import com.paisaflow.app.BuildConfig
import com.paisaflow.app.data.db.PaisaFlowDatabaseHelper
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MerchantRule
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.SmsScanSummary
import com.paisaflow.app.data.model.StatementImportRecord
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.sms.BankStatementParser
import com.paisaflow.app.data.sms.CsvStatementParser
import com.paisaflow.app.data.sms.SmsInboxReader
import com.paisaflow.app.data.sms.SmsTransactionParser
import com.paisaflow.app.data.sms.SupportedBanks
import com.paisaflow.app.data.sms.TransactionCategorizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class PaisaFlowRepository(context: Context) {

    private val db = PaisaFlowDatabaseHelper(context.applicationContext)
    private val smsReader = SmsInboxReader(context.applicationContext)
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _transactions = MutableStateFlow<List<MoneyTransaction>>(emptyList())
    val transactions: StateFlow<List<MoneyTransaction>> = _transactions.asStateFlow()

    private val _rules = MutableStateFlow<List<MerchantRule>>(emptyList())
    val rules: StateFlow<List<MerchantRule>> = _rules.asStateFlow()

    private val _statementImports = MutableStateFlow<List<StatementImportRecord>>(emptyList())
    val statementImports: StateFlow<List<StatementImportRecord>> = _statementImports.asStateFlow()

    private val _lastScanSummary = MutableStateFlow<SmsScanSummary?>(loadLastScanSummary())
    val lastScanSummary: StateFlow<SmsScanSummary?> = _lastScanSummary.asStateFlow()

    private val _autoCaptureEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CAPTURE, true))
    val autoCaptureEnabled: StateFlow<Boolean> = _autoCaptureEnabled.asStateFlow()

    init {
        refreshFromDb()
    }

    fun isSmsInboxEnabled(): Boolean = BuildConfig.SMS_INBOX_ENABLED

    fun hasReadSmsPermission(): Boolean =
        BuildConfig.SMS_INBOX_ENABLED && smsReader.hasReadSmsPermission()

    fun isAutoCaptureEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_CAPTURE, true)

    fun setAutoCaptureEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CAPTURE, enabled).apply()
        _autoCaptureEnabled.value = enabled
    }

    fun refreshFromDb() {
        _transactions.value = db.getAllTransactions()
        _rules.value = db.getAllRules()
        _statementImports.value = db.getAllStatementImports()
    }

    private fun ruleMap(): Map<String, FlowCategory> =
        _rules.value.associate { it.merchantKey to it.category }

    suspend fun syncSmsInbox(maxMessages: Int = 800): SmsScanSummary = withContext(Dispatchers.IO) {
        val rawMessages = smsReader.readInboxMessages(maxMessages)
        val activeRules = db.getAllRules().associate { it.merchantKey to it.category }

        var parsedCount = 0
        var addedCount = 0
        var duplicateCount = 0
        var ignoredCount = 0

        for (msg in rawMessages) {
            val txn = SmsTransactionParser.parse(
                sender = msg.sender,
                body = msg.body,
                timestampMillis = msg.timestampMillis,
                source = TransactionSource.SMS,
                customRules = activeRules,
                smsId = msg.id
            )
            if (txn == null) {
                ignoredCount++
                continue
            }
            parsedCount++
            if (db.insertTransactionIfNew(txn)) addedCount++ else duplicateCount++
        }

        val summary = SmsScanSummary(
            totalMessagesRead = rawMessages.size,
            transactionsParsed = parsedCount,
            newlyAdded = addedCount,
            duplicatesSkipped = duplicateCount,
            ignoredNonFinancial = ignoredCount,
            scannedAtMillis = System.currentTimeMillis()
        )
        saveLastScanSummary(summary)
        _lastScanSummary.value = summary
        refreshFromDb()
        summary
    }

    /**
     * Imports CSV, Excel (.xlsx), TSV/TXT, OFX/QFX, or JSON bank statements across multiple banks,
     * auto-detects the bank & format, deduplicates entries, auto-categorizes, and logs history.
     */
    suspend fun importStatementBytes(
        bytes: ByteArray,
        fileName: String,
        selectedBank: String = SupportedBanks.AUTO_DETECT
    ): Pair<StatementImportRecord, SmsScanSummary> = withContext(Dispatchers.IO) {
        val activeRules = db.getAllRules().associate { it.merchantKey to it.category }
        val result = BankStatementParser.parseBytes(
            bytes = bytes,
            fileName = fileName,
            selectedBank = selectedBank,
            customRules = activeRules
        )

        var addedCount = 0
        var duplicateCount = 0
        for (txn in result.transactions) {
            if (db.insertTransactionIfNew(txn)) addedCount++ else duplicateCount++
        }

        val record = StatementImportRecord(
            fileName = fileName.ifBlank { "Statement.${result.format.label.lowercase()}" },
            bankName = result.detectedBank,
            formatLabel = result.format.label,
            rowsRead = result.totalRows,
            addedCount = addedCount,
            duplicatesSkipped = duplicateCount
        )
        if (result.transactions.isNotEmpty()) {
            db.insertStatementImport(record)
        }

        val summary = SmsScanSummary(
            totalMessagesRead = result.totalRows,
            transactionsParsed = result.transactions.size,
            newlyAdded = addedCount,
            duplicatesSkipped = duplicateCount,
            ignoredNonFinancial = (result.totalRows - result.transactions.size).coerceAtLeast(0),
            scannedAtMillis = System.currentTimeMillis()
        )
        saveLastScanSummary(summary)
        _lastScanSummary.value = summary
        refreshFromDb()
        record to summary
    }

    suspend fun importCsvStatement(
        csvContent: String,
        selectedBank: String = SupportedBanks.AUTO_DETECT
    ): SmsScanSummary {
        val (_, summary) = importStatementBytes(
            bytes = csvContent.toByteArray(Charsets.UTF_8),
            fileName = "Pasted Statement.txt",
            selectedBank = selectedBank
        )
        return summary
    }

    fun ingestIncomingSms(
        sender: String,
        body: String,
        timestampMillis: Long,
        source: TransactionSource = TransactionSource.SMS
    ): Boolean {
        val activeRules = db.getAllRules().associate { it.merchantKey to it.category }
        val txn = SmsTransactionParser.parse(
            sender = sender,
            body = body,
            timestampMillis = timestampMillis,
            source = source,
            customRules = activeRules
        ) ?: return false

        val inserted = db.insertTransactionIfNew(txn)
        if (inserted) refreshFromDb()
        return inserted
    }

    fun parsePreview(sender: String, body: String): MoneyTransaction? =
        SmsTransactionParser.parse(
            sender = sender,
            body = body,
            timestampMillis = System.currentTimeMillis(),
            source = TransactionSource.PASTE,
            customRules = ruleMap()
        )

    fun previewCsv(csvContent: String): List<MoneyTransaction> {
        val multi = runCatching {
            BankStatementParser.parseBytes(
                bytes = csvContent.toByteArray(Charsets.UTF_8),
                fileName = "pasted.txt",
                customRules = ruleMap()
            ).transactions
        }.getOrDefault(emptyList())
        return multi.ifEmpty { CsvStatementParser.parseCsv(csvContent, ruleMap()) }
    }

    suspend fun addTransaction(txn: MoneyTransaction): Boolean = withContext(Dispatchers.IO) {
        val inserted = db.insertTransactionIfNew(txn)
        if (inserted) refreshFromDb()
        inserted
    }

    suspend fun updateTransactionCategory(
        txn: MoneyTransaction,
        newCategory: FlowCategory,
        rememberMerchant: Boolean
    ) = withContext(Dispatchers.IO) {
        db.updateCategory(txn.id, newCategory)
        if (rememberMerchant) {
            val key = TransactionCategorizer.normalizeMerchantKey(txn.merchant)
            if (key.length >= 2) {
                db.upsertRule(
                    MerchantRule(
                        merchantKey = key,
                        displayMerchant = txn.merchant,
                        category = newCategory
                    )
                )
                for (existing in db.getAllTransactions()) {
                    if (existing.id != txn.id &&
                        TransactionCategorizer.normalizeMerchantKey(existing.merchant) == key
                    ) {
                        db.updateCategory(existing.id, newCategory)
                    }
                }
            }
        }
        refreshFromDb()
    }

    suspend fun updateTransaction(
        txnId: String,
        merchant: String,
        category: FlowCategory,
        note: String?
    ) = withContext(Dispatchers.IO) {
        db.updateTransactionDetails(txnId, merchant.trim(), category, note?.trim()?.ifBlank { null })
        refreshFromDb()
    }

    suspend fun deleteTransaction(txnId: String) = withContext(Dispatchers.IO) {
        db.deleteTransaction(txnId)
        refreshFromDb()
    }

    suspend fun deleteRule(merchantKey: String) = withContext(Dispatchers.IO) {
        db.deleteRule(merchantKey)
        refreshFromDb()
    }

    private fun saveLastScanSummary(summary: SmsScanSummary) {
        prefs.edit()
            .putInt(KEY_SCAN_TOTAL, summary.totalMessagesRead)
            .putInt(KEY_SCAN_PARSED, summary.transactionsParsed)
            .putInt(KEY_SCAN_ADDED, summary.newlyAdded)
            .putInt(KEY_SCAN_DUPES, summary.duplicatesSkipped)
            .putInt(KEY_SCAN_IGNORED, summary.ignoredNonFinancial)
            .putLong(KEY_SCAN_TIME, summary.scannedAtMillis)
            .apply()
    }

    private fun loadLastScanSummary(): SmsScanSummary? {
        val ts = prefs.getLong(KEY_SCAN_TIME, 0L)
        if (ts == 0L) return null
        return SmsScanSummary(
            totalMessagesRead = prefs.getInt(KEY_SCAN_TOTAL, 0),
            transactionsParsed = prefs.getInt(KEY_SCAN_PARSED, 0),
            newlyAdded = prefs.getInt(KEY_SCAN_ADDED, 0),
            duplicatesSkipped = prefs.getInt(KEY_SCAN_DUPES, 0),
            ignoredNonFinancial = prefs.getInt(KEY_SCAN_IGNORED, 0),
            scannedAtMillis = ts
        )
    }

    companion object {
        private const val PREFS_NAME = "paisaflow_prefs"
        private const val KEY_AUTO_CAPTURE = "auto_capture_sms"
        private const val KEY_SCAN_TOTAL = "scan_total"
        private const val KEY_SCAN_PARSED = "scan_parsed"
        private const val KEY_SCAN_ADDED = "scan_added"
        private const val KEY_SCAN_DUPES = "scan_dupes"
        private const val KEY_SCAN_IGNORED = "scan_ignored"
        private const val KEY_SCAN_TIME = "scan_time"
    }
}

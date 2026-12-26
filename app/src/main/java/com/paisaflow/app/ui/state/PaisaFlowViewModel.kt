package com.paisaflow.app.ui.state

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.paisaflow.app.PaisaFlowApp
import com.paisaflow.app.data.ai.PaisaFlowAssistant
import com.paisaflow.app.data.model.AssistantChatMessage
import com.paisaflow.app.data.model.CategoryBreakdown
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MerchantRule
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.MonthlyFlowSummary
import com.paisaflow.app.data.model.SmsScanSummary
import com.paisaflow.app.data.model.StatementImportRecord
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import com.paisaflow.app.data.sms.SupportedBanks
import com.paisaflow.app.ui.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Calendar

data class PaisaFlowUiState(
    val selectedTab: String = PaisaFlowViewModel.TAB_HOME,
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val selectedMonth: Int = Calendar.getInstance().get(Calendar.MONTH),
    val isSmsInboxEnabled: Boolean = false,
    val hasSmsPermission: Boolean = false,
    val isScanningSms: Boolean = false,
    val autoCaptureEnabled: Boolean = true,
    val lastScanSummary: SmsScanSummary? = null,
    val transactions: List<MoneyTransaction> = emptyList(),
    val monthTransactions: List<MoneyTransaction> = emptyList(),
    val monthlySummary: MonthlyFlowSummary = MonthlyFlowSummary(
        year = Calendar.getInstance().get(Calendar.YEAR),
        monthZeroIndexed = Calendar.getInstance().get(Calendar.MONTH),
        totalIncome = 0.0,
        totalExpense = 0.0,
        transactionCount = 0,
        expenseByCategory = emptyList(),
        incomeByCategory = emptyList()
    ),
    val rules: List<MerchantRule> = emptyList(),
    val statementImports: List<StatementImportRecord> = emptyList(),
    val statusMessage: String? = null,
    val statusMessageId: Long = 0L
)

class PaisaFlowViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as PaisaFlowApp).repository

    private val _selectedTab = MutableStateFlow(TAB_HOME)
    private val _selectedMonthYear = MutableStateFlow(
        Calendar.getInstance().let { it.get(Calendar.YEAR) to it.get(Calendar.MONTH) }
    )
    private val _hasPermission = MutableStateFlow(repo.hasReadSmsPermission())
    private val _isScanning = MutableStateFlow(false)
    private val _statusEvent = MutableStateFlow<Pair<Long, String>?>(null)
    private var statusSeq = 0L

    private val _pendingSharedText = MutableStateFlow<String?>(null)
    val pendingSharedText: StateFlow<String?> = _pendingSharedText.asStateFlow()

    private val _selectedBank = MutableStateFlow(SupportedBanks.AUTO_DETECT)
    val selectedBank: StateFlow<String> = _selectedBank.asStateFlow()

    private val _touchToSpeakEnabled = MutableStateFlow(false)
    val touchToSpeakEnabled: StateFlow<Boolean> = _touchToSpeakEnabled.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            AssistantChatMessage(
                text = "Hi! I'm your PaisaFlow AI Assistant. Ask me about your spending, banks, categories, or tap the mic and say \"add expense 250 Swiggy\".",
                isUser = false
            )
        )
    )
    val chatMessages: StateFlow<List<AssistantChatMessage>> = _chatMessages.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<FlowCategory?>(null)
    val selectedCategoryFilter: StateFlow<FlowCategory?> = _selectedCategoryFilter.asStateFlow()

    private val _selectedTypeFilter = MutableStateFlow<TransactionType?>(null)
    val selectedTypeFilter: StateFlow<TransactionType?> = _selectedTypeFilter.asStateFlow()

    val uiState: StateFlow<PaisaFlowUiState> = combine(
        combine(repo.transactions, repo.rules, repo.statementImports) { t, r, s -> Triple(t, r, s) },
        repo.lastScanSummary,
        repo.autoCaptureEnabled,
        combine(_selectedTab, _selectedMonthYear, _hasPermission, _isScanning, _statusEvent) { tab, my, perm, scanning, event ->
            InternalFlags(tab, my.first, my.second, perm, scanning, event?.second, event?.first ?: 0L)
        }
    ) { (allTxns, rules, imports), lastScan, autoCapture, flags ->
        val monthTxns = allTxns.filter { txn ->
            val cal = Calendar.getInstance().apply { timeInMillis = txn.timestampMillis }
            cal.get(Calendar.YEAR) == flags.year && cal.get(Calendar.MONTH) == flags.month
        }
        val summary = buildMonthlySummary(flags.year, flags.month, monthTxns)
        PaisaFlowUiState(
            selectedTab = flags.tab,
            selectedYear = flags.year,
            selectedMonth = flags.month,
            isSmsInboxEnabled = repo.isSmsInboxEnabled(),
            hasSmsPermission = flags.hasPermission,
            isScanningSms = flags.isScanning,
            autoCaptureEnabled = autoCapture,
            lastScanSummary = lastScan,
            transactions = allTxns,
            monthTransactions = monthTxns,
            monthlySummary = summary,
            rules = rules,
            statementImports = imports,
            statusMessage = flags.statusMessage,
            statusMessageId = flags.statusMessageId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PaisaFlowUiState(
            isSmsInboxEnabled = repo.isSmsInboxEnabled(),
            hasSmsPermission = repo.hasReadSmsPermission(),
            autoCaptureEnabled = repo.isAutoCaptureEnabled()
        )
    )

    private fun emitStatus(message: String) {
        statusSeq += 1L
        _statusEvent.value = statusSeq to message
    }

    fun selectBank(bank: String) {
        _selectedBank.value = bank
    }

    fun setTouchToSpeak(enabled: Boolean) {
        _touchToSpeakEnabled.value = enabled
        emitStatus(
            if (enabled) "Touch-to-Speak ON — tap any card, balance, or reply to listen."
            else "Touch-to-Speak turned OFF."
        )
    }

    fun sendAssistantMessage(query: String, onSpeakReply: ((String) -> Unit)? = null) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            emitStatus("Type a question or tap the mic button to speak.")
            return
        }

        val userMsg = AssistantChatMessage(text = trimmed, isUser = true)
        val reply = runCatching {
            val current = uiState.value
            val allTxns = repo.transactions.value.ifEmpty { current.transactions }
            val monthTxns = allTxns.filter { txn ->
                val cal = Calendar.getInstance().apply { timeInMillis = txn.timestampMillis }
                cal.get(Calendar.YEAR) == current.selectedYear && cal.get(Calendar.MONTH) == current.selectedMonth
            }
            val monthLabel = Formatters.formatMonthLabel(current.selectedYear, current.selectedMonth)
            PaisaFlowAssistant.respond(
                query = trimmed,
                allTransactions = allTxns,
                monthTransactions = monthTxns,
                selectedMonthLabel = monthLabel
            )
        }.getOrElse { err ->
            com.paisaflow.app.data.ai.AssistantReply(
                text = "Sorry, I hit a local error (${err.javaClass.simpleName}). Try asking \"summary this month\" or \"add expense 250 Swiggy\"."
            )
        }
        val botMsg = AssistantChatMessage(text = reply.text, isUser = false)
        _chatMessages.value = _chatMessages.value + userMsg + botMsg

        if (reply.createdTransaction != null) {
            viewModelScope.launch {
                runCatching { repo.addTransaction(reply.createdTransaction) }
            }
        }
        runCatching { onSpeakReply?.invoke(reply.text) }
    }

    fun clearChat() {
        _chatMessages.value = listOf(
            AssistantChatMessage(
                text = "Chat cleared. Ask anything about your money flow, categories, or banks!",
                isUser = false
            )
        )
    }

    fun refreshPermissionState() {
        _hasPermission.value = repo.hasReadSmsPermission()
    }

    fun selectTab(tabId: String) {
        _selectedTab.value = tabId
    }

    fun openTransactionsForCategory(category: FlowCategory, type: TransactionType?) {
        _selectedCategoryFilter.value = category
        _selectedTypeFilter.value = type
        _selectedTab.value = TAB_TRANSACTIONS
    }

    fun setCategoryFilter(category: FlowCategory?) {
        _selectedCategoryFilter.value = category
    }

    fun setTypeFilter(type: TransactionType?) {
        _selectedTypeFilter.value = type
    }

    fun shiftMonth(delta: Int) {
        val (year, month) = _selectedMonthYear.value
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        _selectedMonthYear.value = cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun syncSmsInbox() {
        refreshPermissionState()
        if (!_hasPermission.value) {
            emitStatus("Grant SMS permission to fetch money flow from messages.")
            return
        }
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val summary = repo.syncSmsInbox()
                emitStatus(
                    if (summary.newlyAdded > 0) {
                        "Added ${summary.newlyAdded} new transactions from ${summary.totalMessagesRead} messages."
                    } else {
                        "Scanned ${summary.totalMessagesRead} messages — everything is up to date."
                    }
                )
            } catch (e: Exception) {
                emitStatus("Could not scan SMS inbox: ${e.message ?: "Unknown error"}")
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun handleSharedText(text: String) {
        val cleaned = text.trim()
        if (cleaned.isNotEmpty()) {
            _pendingSharedText.value = cleaned
            _selectedTab.value = TAB_MESSAGES
        }
    }

    fun consumeSharedText() {
        _pendingSharedText.value = null
    }

    fun showStatusMessage(message: String) {
        emitStatus(message)
    }

    fun refreshLocalData() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { repo.refreshFromDb() }
            }.onFailure { err ->
                emitStatus("Refresh failed: ${err.message ?: err::class.java.simpleName}")
            }
        }
    }

    fun importStatementFromUri(contentResolver: ContentResolver, uri: Uri) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val bankChoice = _selectedBank.value
                val readResult = withContext(Dispatchers.IO) {
                    val fileName = resolveDisplayName(contentResolver, uri) ?: uri.lastPathSegment ?: "statement"
                    if (fileName.lowercase().endsWith(".xls")) {
                        return@withContext Result.failure<Pair<String, ByteArray>>(
                            IllegalArgumentException("Old .xls format isn't supported offline. Please re-save as .xlsx or .csv.")
                        )
                    }
                    if (fileName.lowercase().endsWith(".pdf")) {
                        return@withContext Result.failure<Pair<String, ByteArray>>(
                            IllegalArgumentException("PDF files can't be parsed directly offline. Export your statement as CSV, Excel (.xlsx), TSV, OFX, or JSON.")
                        )
                    }
                    val maxBytes = 8 * 1024 * 1024 // 8 MB safety cap
                    val input = contentResolver.openInputStream(uri)
                        ?: return@withContext Result.failure<Pair<String, ByteArray>>(
                            IllegalStateException("Could not open selected file.")
                        )
                    input.use { stream ->
                        val buffer = ByteArray(8192)
                        val out = ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) {
                                return@withContext Result.failure<Pair<String, ByteArray>>(
                                    IllegalArgumentException("File exceeds 8 MB. Please split or export a shorter date range.")
                                )
                            }
                            out.write(buffer, 0, read)
                        }
                        Result.success(fileName to out.toByteArray())
                    }
                }

                val (fileName, bytes) = readResult.getOrElse { err ->
                    emitStatus(err.message ?: "Could not read selected file.")
                    return@launch
                }

                val (record, summary) = repo.importStatementBytes(
                    bytes = bytes,
                    fileName = fileName,
                    selectedBank = bankChoice
                )
                emitStatus(
                    when {
                        summary.newlyAdded > 0 ->
                            "Imported ${summary.newlyAdded} ${record.bankName} txns (${record.formatLabel}, ${summary.duplicatesSkipped} dupes skipped)."
                        summary.transactionsParsed > 0 ->
                            "All ${summary.transactionsParsed} transactions from $fileName are already imported."
                        else ->
                            "No transactions found in $fileName (${record.formatLabel}). Check that it has Date, Description, and Debit/Credit/Amount columns."
                    }
                )
            } catch (t: Throwable) {
                emitStatus("Could not import statement: ${t.message ?: t::class.java.simpleName}")
            } finally {
                _isScanning.value = false
            }
        }
    }

    private fun resolveDisplayName(resolver: ContentResolver, uri: Uri): String? =
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()

    fun importCsvContent(csvContent: String) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val summary = repo.importCsvStatement(csvContent, _selectedBank.value)
                emitStatus(
                    when {
                        summary.newlyAdded > 0 ->
                            "Imported ${summary.newlyAdded} transactions (${summary.duplicatesSkipped} duplicates skipped)."
                        summary.transactionsParsed > 0 ->
                            "All ${summary.transactionsParsed} transactions are already in PaisaFlow."
                        else ->
                            "No bank/UPI transaction rows found in pasted text."
                    }
                )
            } catch (t: Throwable) {
                emitStatus("Could not parse pasted text: ${t.message ?: "Unknown error"}")
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun setAutoCapture(enabled: Boolean) {
        repo.setAutoCaptureEnabled(enabled)
    }

    fun previewSms(sender: String, body: String): MoneyTransaction? =
        repo.parsePreview(sender, body)

    fun previewCsv(text: String): List<MoneyTransaction> =
        if (text.contains("\n") && (text.contains(",") || text.contains("\t") || text.contains(";") || text.contains("|") || text.contains("<STMTTRN", ignoreCase = true) || text.contains("{"))) {
            repo.previewCsv(text)
        } else {
            emptyList()
        }

    fun saveParsedSms(txn: MoneyTransaction) {
        viewModelScope.launch {
            val added = repo.addTransaction(txn.copy(source = TransactionSource.PASTE))
            emitStatus(
                if (added) "Saved ${txn.merchant} under ${txn.category.displayName}."
                else "This transaction is already in PaisaFlow."
            )
        }
    }

    fun addManualTransaction(txn: MoneyTransaction) {
        viewModelScope.launch {
            repo.addTransaction(txn)
            emitStatus("Added ${txn.merchant} (${txn.category.shortName}).")
        }
    }

    fun updateTransactionDetails(
        txn: MoneyTransaction,
        merchant: String,
        category: FlowCategory,
        note: String?,
        rememberMerchant: Boolean
    ) {
        viewModelScope.launch {
            repo.updateTransaction(txn.id, merchant, category, note)
            repo.updateTransactionCategory(txn.copy(merchant = merchant), category, rememberMerchant)
            emitStatus(
                if (rememberMerchant) "Updated to ${category.displayName} & saved rule."
                else "Updated category to ${category.displayName}."
            )
        }
    }

    fun deleteTransaction(txnId: String) {
        viewModelScope.launch {
            repo.deleteTransaction(txnId)
            emitStatus("Transaction removed.")
        }
    }

    fun deleteRule(merchantKey: String) {
        viewModelScope.launch {
            repo.deleteRule(merchantKey)
            emitStatus("Merchant rule deleted.")
        }
    }

    fun clearStatusMessage() {
        _statusEvent.value = null
    }

    private fun buildMonthlySummary(
        year: Int,
        month: Int,
        txns: List<MoneyTransaction>
    ): MonthlyFlowSummary {
        val totalIncome = txns.filter { it.type == TransactionType.CREDIT }.sumOf { it.amount }
        val totalExpense = txns.filter { it.type == TransactionType.DEBIT }.sumOf { it.amount }

        val expenseByCategory = txns
            .filter { it.type == TransactionType.DEBIT }
            .groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amount }
                CategoryBreakdown(cat, sum, list.size, if (totalExpense > 0) (sum / totalExpense).toFloat() else 0f)
            }
            .sortedByDescending { it.totalAmount }

        val incomeByCategory = txns
            .filter { it.type == TransactionType.CREDIT }
            .groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amount }
                CategoryBreakdown(cat, sum, list.size, if (totalIncome > 0) (sum / totalIncome).toFloat() else 0f)
            }
            .sortedByDescending { it.totalAmount }

        return MonthlyFlowSummary(year, month, totalIncome, totalExpense, txns.size, expenseByCategory, incomeByCategory)
    }

    private data class InternalFlags(
        val tab: String,
        val year: Int,
        val month: Int,
        val hasPermission: Boolean,
        val isScanning: Boolean,
        val statusMessage: String?,
        val statusMessageId: Long
    )

    companion object {
        const val TAB_HOME = "home"
        const val TAB_TRANSACTIONS = "transactions"
        const val TAB_ASSISTANT = "assistant"
        const val TAB_MESSAGES = "messages"
        const val TAB_CATEGORIES = "categories"
    }
}

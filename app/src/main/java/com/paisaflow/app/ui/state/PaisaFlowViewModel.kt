package com.paisaflow.app.ui.state

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.paisaflow.app.PaisaFlowApp
import com.paisaflow.app.data.model.CategoryBreakdown
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MerchantRule
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.MonthlyFlowSummary
import com.paisaflow.app.data.model.SmsScanSummary
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    val pendingSharedText: StateFlow<String?> = _pendingSharedText

    private val _selectedCategoryFilter = MutableStateFlow<FlowCategory?>(null)
    val selectedCategoryFilter: StateFlow<FlowCategory?> = _selectedCategoryFilter

    private val _selectedTypeFilter = MutableStateFlow<TransactionType?>(null)
    val selectedTypeFilter: StateFlow<TransactionType?> = _selectedTypeFilter

    val uiState: StateFlow<PaisaFlowUiState> = combine(
        repo.transactions,
        repo.rules,
        repo.lastScanSummary,
        repo.autoCaptureEnabled,
        combine(
            _selectedTab,
            _selectedMonthYear,
            _hasPermission,
            _isScanning,
            _statusEvent
        ) { tab, my, perm, scanning, event ->
            InternalFlags(tab, my.first, my.second, perm, scanning, event?.second, event?.first ?: 0L)
        }
    ) { allTxns, rules, lastScan, autoCapture, flags ->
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

    fun importCsvFromUri(contentResolver: ContentResolver, uri: Uri) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val readResult = withContext(Dispatchers.IO) {
                    val maxBytes = 5 * 1024 * 1024 // 5 MB safety cap
                    val input = contentResolver.openInputStream(uri)
                        ?: return@withContext Result.failure<String>(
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
                                return@withContext Result.failure<String>(
                                    IllegalArgumentException("File is larger than 5 MB. Please export a smaller CSV statement.")
                                )
                            }
                            out.write(buffer, 0, read)
                        }
                        val bytes = out.toByteArray()
                        // Reject obvious binary files (PDF, images, XLSX zip, etc.)
                        val sampleLen = minOf(bytes.size, 512)
                        val nulCount = (0 until sampleLen).count { bytes[it] == 0.toByte() }
                        if (nulCount > 4) {
                            return@withContext Result.failure<String>(
                                IllegalArgumentException("Please select a plain text CSV statement (not PDF or Excel).")
                            )
                        }
                        val text = bytes.toString(Charsets.UTF_8)
                        Result.success(text)
                    }
                }

                val csvContent = readResult.getOrElse { err ->
                    emitStatus(err.message ?: "Could not read selected file.")
                    return@launch
                }

                val summary = repo.importCsvStatement(csvContent)
                emitStatus(
                    when {
                        summary.newlyAdded > 0 ->
                            "Imported ${summary.newlyAdded} transactions (${summary.duplicatesSkipped} duplicates skipped)."
                        summary.transactionsParsed > 0 ->
                            "All ${summary.transactionsParsed} transactions in this CSV are already in PaisaFlow."
                        else ->
                            "No bank/UPI transaction rows found. Check that the file is a CSV statement."
                    }
                )
            } catch (t: Throwable) {
                emitStatus("Could not import CSV: ${t.message ?: t::class.java.simpleName}")
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun importCsvContent(csvContent: String) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val summary = repo.importCsvStatement(csvContent)
                emitStatus(
                    when {
                        summary.newlyAdded > 0 ->
                            "Imported ${summary.newlyAdded} transactions (${summary.duplicatesSkipped} duplicates skipped)."
                        summary.transactionsParsed > 0 ->
                            "All ${summary.transactionsParsed} transactions in this CSV are already in PaisaFlow."
                        else ->
                            "No bank/UPI transaction rows found in this CSV file."
                    }
                )
            } catch (t: Throwable) {
                emitStatus("Could not read CSV statement: ${t.message ?: "Unknown error"}")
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
        if (text.contains("\n") && text.contains(",")) repo.previewCsv(text) else emptyList()

    fun saveParsedSms(txn: MoneyTransaction) {
        viewModelScope.launch {
            val added = repo.addTransaction(txn.copy(source = TransactionSource.PASTE))
            emitStatus(
                if (added) {
                    "Saved ${txn.merchant} under ${txn.category.displayName}."
                } else {
                    "This transaction is already in PaisaFlow."
                }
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
                if (rememberMerchant) {
                    "Updated to ${category.displayName} & saved merchant rule."
                } else {
                    "Updated category to ${category.displayName}."
                }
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
                CategoryBreakdown(
                    category = cat,
                    totalAmount = sum,
                    count = list.size,
                    shareFraction = if (totalExpense > 0) (sum / totalExpense).toFloat() else 0f
                )
            }
            .sortedByDescending { it.totalAmount }

        val incomeByCategory = txns
            .filter { it.type == TransactionType.CREDIT }
            .groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amount }
                CategoryBreakdown(
                    category = cat,
                    totalAmount = sum,
                    count = list.size,
                    shareFraction = if (totalIncome > 0) (sum / totalIncome).toFloat() else 0f
                )
            }
            .sortedByDescending { it.totalAmount }

        return MonthlyFlowSummary(
            year = year,
            monthZeroIndexed = month,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            transactionCount = txns.size,
            expenseByCategory = expenseByCategory,
            incomeByCategory = incomeByCategory
        )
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
        const val TAB_CATEGORIES = "categories"
        const val TAB_MESSAGES = "messages"
    }
}

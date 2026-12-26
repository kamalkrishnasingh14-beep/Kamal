package com.paisaflow.app.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MerchantRule
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.StatementImportRecord
import com.paisaflow.app.data.model.TransactionSource
import com.paisaflow.app.data.model.TransactionType

class PaisaFlowDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TXNS (
                id TEXT PRIMARY KEY,
                amount REAL NOT NULL,
                type TEXT NOT NULL,
                merchant TEXT NOT NULL,
                category TEXT NOT NULL,
                payment_mode TEXT NOT NULL,
                bank_name TEXT,
                account_mask TEXT,
                reference_id TEXT,
                balance_after REAL,
                timestamp_ms INTEGER NOT NULL,
                raw_sms TEXT,
                sender TEXT,
                source TEXT NOT NULL,
                dedup_key TEXT UNIQUE NOT NULL,
                note TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_txns_time ON $TABLE_TXNS(timestamp_ms DESC)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_RULES (
                merchant_key TEXT PRIMARY KEY,
                display_merchant TEXT NOT NULL,
                category TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        createStatementImportsTable(db)
    }

    private fun createStatementImportsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_IMPORTS (
                id TEXT PRIMARY KEY,
                file_name TEXT NOT NULL,
                bank_name TEXT NOT NULL,
                format_label TEXT NOT NULL,
                rows_read INTEGER NOT NULL,
                added_count INTEGER NOT NULL,
                duplicates_skipped INTEGER NOT NULL,
                imported_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createStatementImportsTable(db)
        }
    }

    fun insertTransactionIfNew(txn: MoneyTransaction): Boolean {
        val values = txn.toContentValues()
        val rowId = writableDatabase.insertWithOnConflict(
            TABLE_TXNS,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
        return rowId != -1L
    }

    fun getAllTransactions(): List<MoneyTransaction> {
        val list = mutableListOf<MoneyTransaction>()
        readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_TXNS ORDER BY timestamp_ms DESC",
            null
        ).use { c ->
            val idIdx = c.getColumnIndexOrThrow("id")
            val amountIdx = c.getColumnIndexOrThrow("amount")
            val typeIdx = c.getColumnIndexOrThrow("type")
            val merchantIdx = c.getColumnIndexOrThrow("merchant")
            val categoryIdx = c.getColumnIndexOrThrow("category")
            val modeIdx = c.getColumnIndexOrThrow("payment_mode")
            val bankIdx = c.getColumnIndexOrThrow("bank_name")
            val maskIdx = c.getColumnIndexOrThrow("account_mask")
            val refIdx = c.getColumnIndexOrThrow("reference_id")
            val balIdx = c.getColumnIndexOrThrow("balance_after")
            val tsIdx = c.getColumnIndexOrThrow("timestamp_ms")
            val rawIdx = c.getColumnIndexOrThrow("raw_sms")
            val senderIdx = c.getColumnIndexOrThrow("sender")
            val sourceIdx = c.getColumnIndexOrThrow("source")
            val dedupIdx = c.getColumnIndexOrThrow("dedup_key")
            val noteIdx = c.getColumnIndexOrThrow("note")

            while (c.moveToNext()) {
                list += MoneyTransaction(
                    id = c.getString(idIdx),
                    amount = c.getDouble(amountIdx),
                    type = runCatching { TransactionType.valueOf(c.getString(typeIdx)) }
                        .getOrDefault(TransactionType.DEBIT),
                    merchant = c.getString(merchantIdx),
                    category = FlowCategory.fromId(c.getString(categoryIdx)),
                    paymentMode = runCatching { PaymentMode.valueOf(c.getString(modeIdx)) }
                        .getOrDefault(PaymentMode.UNKNOWN),
                    bankName = c.getString(bankIdx),
                    accountMask = c.getString(maskIdx),
                    referenceId = c.getString(refIdx),
                    balanceAfter = if (c.isNull(balIdx)) null else c.getDouble(balIdx),
                    timestampMillis = c.getLong(tsIdx),
                    rawSms = c.getString(rawIdx),
                    sender = c.getString(senderIdx),
                    source = runCatching { TransactionSource.valueOf(c.getString(sourceIdx)) }
                        .getOrDefault(TransactionSource.SMS),
                    dedupKey = c.getString(dedupIdx),
                    note = c.getString(noteIdx)
                )
            }
        }
        return list
    }

    fun updateCategory(transactionId: String, category: FlowCategory) {
        val values = ContentValues().apply {
            put("category", category.id)
        }
        writableDatabase.update(TABLE_TXNS, values, "id = ?", arrayOf(transactionId))
    }

    fun updateTransactionDetails(
        transactionId: String,
        merchant: String,
        category: FlowCategory,
        note: String?
    ) {
        val values = ContentValues().apply {
            put("merchant", merchant)
            put("category", category.id)
            put("note", note)
        }
        writableDatabase.update(TABLE_TXNS, values, "id = ?", arrayOf(transactionId))
    }

    fun deleteTransaction(transactionId: String) {
        writableDatabase.delete(TABLE_TXNS, "id = ?", arrayOf(transactionId))
    }

    fun clearAllTransactions() {
        writableDatabase.delete(TABLE_TXNS, null, null)
    }

    fun upsertRule(rule: MerchantRule) {
        val values = ContentValues().apply {
            put("merchant_key", rule.merchantKey)
            put("display_merchant", rule.displayMerchant)
            put("category", rule.category.id)
            put("updated_at_ms", rule.updatedAtMillis)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_RULES,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getAllRules(): List<MerchantRule> {
        val list = mutableListOf<MerchantRule>()
        readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_RULES ORDER BY updated_at_ms DESC",
            null
        ).use { c ->
            val keyIdx = c.getColumnIndexOrThrow("merchant_key")
            val dispIdx = c.getColumnIndexOrThrow("display_merchant")
            val catIdx = c.getColumnIndexOrThrow("category")
            val updIdx = c.getColumnIndexOrThrow("updated_at_ms")
            while (c.moveToNext()) {
                list += MerchantRule(
                    merchantKey = c.getString(keyIdx),
                    displayMerchant = c.getString(dispIdx),
                    category = FlowCategory.fromId(c.getString(catIdx)),
                    updatedAtMillis = c.getLong(updIdx)
                )
            }
        }
        return list
    }

    fun deleteRule(merchantKey: String) {
        writableDatabase.delete(TABLE_RULES, "merchant_key = ?", arrayOf(merchantKey))
    }

    fun insertStatementImport(record: StatementImportRecord) {
        val values = ContentValues().apply {
            put("id", record.id)
            put("file_name", record.fileName)
            put("bank_name", record.bankName)
            put("format_label", record.formatLabel)
            put("rows_read", record.rowsRead)
            put("added_count", record.addedCount)
            put("duplicates_skipped", record.duplicatesSkipped)
            put("imported_at_ms", record.importedAtMillis)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_IMPORTS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getAllStatementImports(): List<StatementImportRecord> {
        val list = mutableListOf<StatementImportRecord>()
        readableDatabase.rawQuery(
            "SELECT * FROM $TABLE_IMPORTS ORDER BY imported_at_ms DESC",
            null
        ).use { c ->
            val idIdx = c.getColumnIndexOrThrow("id")
            val nameIdx = c.getColumnIndexOrThrow("file_name")
            val bankIdx = c.getColumnIndexOrThrow("bank_name")
            val fmtIdx = c.getColumnIndexOrThrow("format_label")
            val rowsIdx = c.getColumnIndexOrThrow("rows_read")
            val addedIdx = c.getColumnIndexOrThrow("added_count")
            val dupesIdx = c.getColumnIndexOrThrow("duplicates_skipped")
            val tsIdx = c.getColumnIndexOrThrow("imported_at_ms")
            while (c.moveToNext()) {
                list += StatementImportRecord(
                    id = c.getString(idIdx),
                    fileName = c.getString(nameIdx),
                    bankName = c.getString(bankIdx),
                    formatLabel = c.getString(fmtIdx),
                    rowsRead = c.getInt(rowsIdx),
                    addedCount = c.getInt(addedIdx),
                    duplicatesSkipped = c.getInt(dupesIdx),
                    importedAtMillis = c.getLong(tsIdx)
                )
            }
        }
        return list
    }

    private fun MoneyTransaction.toContentValues(): ContentValues = ContentValues().apply {
        put("id", id)
        put("amount", amount)
        put("type", type.name)
        put("merchant", merchant)
        put("category", category.id)
        put("payment_mode", paymentMode.name)
        put("bank_name", bankName)
        put("account_mask", accountMask)
        put("reference_id", referenceId)
        if (balanceAfter != null) put("balance_after", balanceAfter) else putNull("balance_after")
        put("timestamp_ms", timestampMillis)
        put("raw_sms", rawSms)
        put("sender", sender)
        put("source", source.name)
        put("dedup_key", dedupKey)
        put("note", note)
    }

    companion object {
        private const val DB_NAME = "paisaflow.db"
        private const val DB_VERSION = 2
        private const val TABLE_TXNS = "transactions"
        private const val TABLE_RULES = "merchant_rules"
        private const val TABLE_IMPORTS = "statement_imports"
    }
}

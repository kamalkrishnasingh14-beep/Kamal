package com.paisaflow.app.data.sms

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvStatementParserTest {

    @Test
    fun parsesHdfcStyleCsvWithBannerAndUpiNarrations() {
        val csv = """
            Account Statement for HDFC XX1234
            Period: Dec 2026
            Date,Narration,Chq./Ref.No.,Withdrawal Amt.,Deposit Amt.,Closing Balance
            26/12/2026,"UPI-SWIGGY-swiggy@icici-634289104215",634289104215,"485.00","","42,310.50"
            25/12/2026,"NEFT CR-ACME SALARY-25DEC26",NEFT990011,"","85,000.00","42,795.50"
            24/12/2026,"UPI/DR/771122/Zepto/AXIS",771122,"642.50","","14,820.00"
        """.trimIndent()

        val txns = CsvStatementParser.parseCsv(csv)
        assertEquals(3, txns.size)

        val swiggy = txns[0]
        assertEquals(TransactionType.DEBIT, swiggy.type)
        assertEquals(485.0, swiggy.amount, 0.001)
        assertEquals(FlowCategory.FOOD, swiggy.category)
        assertEquals(PaymentMode.UPI, swiggy.paymentMode)
        assertEquals("634289104215", swiggy.referenceId)
        assertEquals(42310.50, swiggy.balanceAfter!!, 0.001)

        val salary = txns[1]
        assertEquals(TransactionType.CREDIT, salary.type)
        assertEquals(85000.0, salary.amount, 0.001)
        assertEquals(FlowCategory.SALARY, salary.category)

        val zepto = txns[2]
        assertEquals(TransactionType.DEBIT, zepto.type)
        assertEquals(642.50, zepto.amount, 0.001)
        assertEquals(FlowCategory.GROCERIES, zepto.category)
        assertTrue(zepto.merchant.contains("Zepto", ignoreCase = true))
    }

    @Test
    fun parsesSingleAmountColumnWithDrCrType() {
        val csv = """
            Txn Date,Description,Amount,DR/CR
            2026-12-20,UPI-Uber India-123456,318.00,DR
            2026-12-21,Paytm Cashback Order 99102,150.00,CR
        """.trimIndent()

        val txns = CsvStatementParser.parseCsv(csv)
        assertEquals(2, txns.size)

        assertEquals(TransactionType.DEBIT, txns[0].type)
        assertEquals(FlowCategory.TRANSPORT, txns[0].category)
        assertEquals(318.0, txns[0].amount, 0.001)

        assertEquals(TransactionType.CREDIT, txns[1].type)
        assertEquals(FlowCategory.REFUND, txns[1].category)
        assertEquals(150.0, txns[1].amount, 0.001)
    }

    @Test
    fun appliesCustomRulesAndProducesStableDedupKeys() {
        val csv = """
            Date,Narration,Debit,Credit
            22/12/2026,Local Chaiwala,40.00,
        """.trimIndent()

        val rules = mapOf("local chaiwala" to FlowCategory.ENTERTAINMENT)
        val first = CsvStatementParser.parseCsv(csv, rules)
        val second = CsvStatementParser.parseCsv(csv, rules)

        assertEquals(1, first.size)
        assertEquals(FlowCategory.ENTERTAINMENT, first[0].category)
        assertEquals(first[0].dedupKey, second[0].dedupKey)
    }

    @Test
    fun handlesMalformedCsvSafely() {
        assertTrue(CsvStatementParser.parseCsv("").isEmpty())
        assertTrue(CsvStatementParser.parseCsv("foo,bar,baz\n1,2,3").isEmpty())
    }
}

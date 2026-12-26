package com.paisaflow.app.data.ai

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.MoneyTransaction
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaisaFlowAssistantTest {

    private val sampleTxns = listOf(
        MoneyTransaction(
            amount = 85000.0,
            type = TransactionType.CREDIT,
            merchant = "Salary Credit",
            category = FlowCategory.SALARY,
            paymentMode = PaymentMode.BANK_TRANSFER,
            bankName = "SBI",
            accountMask = "••5678",
            referenceId = "R1",
            balanceAfter = null,
            timestampMillis = 1_766_600_000_000L
        ),
        MoneyTransaction(
            amount = 485.0,
            type = TransactionType.DEBIT,
            merchant = "Swiggy",
            category = FlowCategory.FOOD,
            paymentMode = PaymentMode.UPI,
            bankName = "HDFC Bank",
            accountMask = "••1234",
            referenceId = "R2",
            balanceAfter = null,
            timestampMillis = 1_766_700_000_000L
        ),
        MoneyTransaction(
            amount = 2799.0,
            type = TransactionType.DEBIT,
            merchant = "Amazon India",
            category = FlowCategory.SHOPPING,
            paymentMode = PaymentMode.CREDIT_CARD,
            bankName = "ICICI Bank",
            accountMask = "••4321",
            referenceId = "R3",
            balanceAfter = null,
            timestampMillis = 1_766_720_000_000L
        )
    )

    @Test
    fun answersCategoryAndBankQueries() {
        val food = PaisaFlowAssistant.respond("How much did I spend on food?", sampleTxns, sampleTxns, "Dec 2026")
        assertTrue(food.text.contains("485"))
        assertTrue(food.text.contains("Food & Dining"))

        val hdfc = PaisaFlowAssistant.respond("HDFC bank summary", sampleTxns, sampleTxns, "Dec 2026")
        assertTrue(hdfc.text.contains("HDFC Bank"))
        assertTrue(hdfc.text.contains("485"))
    }

    @Test
    fun answersTopCategoryAndSavingTips() {
        val top = PaisaFlowAssistant.respond("What is my top category?", sampleTxns, sampleTxns, "Dec 2026")
        assertTrue(top.text.contains("Shopping"))

        val tip = PaisaFlowAssistant.respond("Give me saving tips", sampleTxns, sampleTxns, "Dec 2026")
        assertTrue(tip.text.contains("saved"))
    }

    @Test
    fun executesAddExpenseVoiceCommand() {
        val reply = PaisaFlowAssistant.respond("Add expense 320 Zomato", sampleTxns, sampleTxns, "Dec 2026")
        assertNotNull(reply.createdTransaction)
        val created = reply.createdTransaction!!
        assertEquals(TransactionType.DEBIT, created.type)
        assertEquals(320.0, created.amount, 0.001)
        assertEquals(FlowCategory.FOOD, created.category)
        assertTrue(created.merchant.contains("Zomato", ignoreCase = true))
    }
}

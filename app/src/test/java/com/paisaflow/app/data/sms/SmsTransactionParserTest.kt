package com.paisaflow.app.data.sms

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsTransactionParserTest {

    private val now = 1_766_770_000_000L

    @Test
    fun parsesHdfcSwiggyUpiDebitAndCategorizesFood() {
        val sms = "Sent Rs.485.00 from HDFC Bank A/C XX1234 to SWIGGY on 26/12/26. UPI Ref 634289104215. Avl Bal Rs.42,310.50"
        val txn = SmsTransactionParser.parse("AD-HDFCBK", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(TransactionType.DEBIT, txn.type)
        assertEquals(485.0, txn.amount, 0.001)
        assertEquals(FlowCategory.FOOD, txn.category)
        assertEquals(PaymentMode.UPI, txn.paymentMode)
        assertEquals("HDFC Bank", txn.bankName)
        assertEquals("••1234", txn.accountMask)
        assertEquals("634289104215", txn.referenceId)
        assertEquals(42310.50, txn.balanceAfter!!, 0.001)
        assertTrue(txn.merchant.contains("Swiggy", ignoreCase = true))
    }

    @Test
    fun parsesSbiSalaryCredit() {
        val sms = "Dear Customer, your A/c X5678 is credited by Rs.85,000.00 on 25Dec26 by NEFT Salary Credit. Avl Bal Rs.1,18,450.25"
        val txn = SmsTransactionParser.parse("JD-SBIINB", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(TransactionType.CREDIT, txn.type)
        assertEquals(85000.0, txn.amount, 0.001)
        assertEquals(FlowCategory.SALARY, txn.category)
        assertEquals("SBI", txn.bankName)
        assertEquals(118450.25, txn.balanceAfter!!, 0.001)
    }

    @Test
    fun parsesIciciAmazonCreditCardSpend() {
        val sms = "Alert: INR 2,799.00 spent on ICICI Bank Credit Card XX4321 at AMAZON INDIA on 24-Dec-26. Avl Limit INR 87,201.00"
        val txn = SmsTransactionParser.parse("VM-ICICIB", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(TransactionType.DEBIT, txn.type)
        assertEquals(2799.0, txn.amount, 0.001)
        assertEquals(FlowCategory.SHOPPING, txn.category)
        assertEquals(PaymentMode.CREDIT_CARD, txn.paymentMode)
        assertEquals("ICICI Bank", txn.bankName)
        assertEquals("Amazon India", txn.merchant)
    }

    @Test
    fun parsesAxisZeptoGroceryUpi() {
        val sms = "INR 642.50 debited from Axis Bank A/c no. XX8901 via UPI to zepto@okaxis. Ref no. 712345678901. Avl Bal: INR 14,820.00"
        val txn = SmsTransactionParser.parse("AX-AXISBK", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(TransactionType.DEBIT, txn.type)
        assertEquals(642.50, txn.amount, 0.001)
        assertEquals(FlowCategory.GROCERIES, txn.category)
        assertEquals(PaymentMode.UPI, txn.paymentMode)
    }

    @Test
    fun parsesKotakUberUpiSlashFormat() {
        val sms = "Rs.318.00 debited from Kotak A/c XX3344 via UPI/62900412/Uber India. Avl Bal Rs.9,412.00"
        val txn = SmsTransactionParser.parse("VK-KOTAKB", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(TransactionType.DEBIT, txn.type)
        assertEquals(318.0, txn.amount, 0.001)
        assertEquals(FlowCategory.TRANSPORT, txn.category)
        assertEquals("Uber India", txn.merchant)
    }

    @Test
    fun parsesGrowwSipInvestment() {
        val sms = "Rs.5,000.00 debited from A/c XX1234 towards Groww Mutual Fund SIP on 20-Dec-26. Ref 882134560123."
        val txn = SmsTransactionParser.parse("AD-HDFCBK", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(FlowCategory.INVESTMENTS, txn.category)
        assertEquals(5000.0, txn.amount, 0.001)
    }

    @Test
    fun parsesPaytmCashbackCredit() {
        val sms = "Congratulations! Cashback of Rs.150.00 credited to your Paytm Wallet from Order #99102. Avl Bal Rs.1,150.00"
        val txn = SmsTransactionParser.parse("VM-PAYTMB", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(TransactionType.CREDIT, txn.type)
        assertEquals(FlowCategory.REFUND, txn.category)
        assertEquals(PaymentMode.WALLET, txn.paymentMode)
        assertEquals(150.0, txn.amount, 0.001)
    }

    @Test
    fun parsesAirtelBillPayment() {
        val sms = "Payment of Rs.799.00 made to Airtel Postpaid from A/c XX8901 on 18-Dec-26. Ref 442910384712."
        val txn = SmsTransactionParser.parse("AX-AXISBK", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(TransactionType.DEBIT, txn.type)
        assertEquals(FlowCategory.BILLS, txn.category)
        assertEquals(799.0, txn.amount, 0.001)
    }

    @Test
    fun parsesRentMentioningFlatWithoutFalseBlock() {
        val sms = "Rs.18,000.00 paid to Sharma Landlord for flat 302 rent via UPI Ref 556677889900."
        val txn = SmsTransactionParser.parse("AD-HDFCBK", sms, now)
        assertNotNull(txn)
        txn!!
        assertEquals(FlowCategory.RENT, txn.category)
        assertEquals(18000.0, txn.amount, 0.001)
    }

    @Test
    fun ignoresOtpAndPromosAndFailedTransactions() {
        assertNull(
            SmsTransactionParser.parse(
                "AD-HDFCBK",
                "482910 is your OTP for Rs.1,200.00 txn at Swiggy. Do not share this code.",
                now
            )
        )
        assertNull(
            SmsTransactionParser.parse(
                "VM-ICICIB",
                "Transaction of Rs.950.00 at Zomato failed due to insufficient balance.",
                now
            )
        )
        assertNull(
            SmsTransactionParser.parse(
                "AX-LOANIN",
                "Pre-approved instant loan of Rs.5,00,000 credited in 5 minutes! Apply now.",
                now
            )
        )
        assertNull(
            SmsTransactionParser.parse(
                "VK-PHNPE",
                "Ramesh has requested Rs.500.00 on PhonePe. Approve collect request to pay.",
                now
            )
        )
    }

    @Test
    fun appliesCustomMerchantRuleOverride() {
        val rules = mapOf("local chaiwala" to FlowCategory.ENTERTAINMENT)
        val sms = "Sent Rs.40.00 from HDFC Bank A/C XX1234 to LOCAL CHAIWALA via UPI Ref 112233445566."
        val txn = SmsTransactionParser.parse("AD-HDFCBK", sms, now, customRules = rules)
        assertNotNull(txn)
        assertEquals(FlowCategory.ENTERTAINMENT, txn!!.category)
    }

    @Test
    fun generatesSameDedupKeyForDuplicateReference() {
        val sms = "Rs.250.00 debited from A/c XX1234 to Zomato UPI Ref 998877665544."
        val first = SmsTransactionParser.parse("AD-HDFCBK", sms, now)
        val second = SmsTransactionParser.parse("AD-HDFCBK", sms, now + 10_000L)
        assertNotNull(first)
        assertNotNull(second)
        assertEquals(first!!.dedupKey, second!!.dedupKey)
    }
}

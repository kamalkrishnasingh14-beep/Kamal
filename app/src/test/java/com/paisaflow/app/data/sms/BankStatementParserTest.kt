package com.paisaflow.app.data.sms

import com.paisaflow.app.data.model.FlowCategory
import com.paisaflow.app.data.model.PaymentMode
import com.paisaflow.app.data.model.TransactionType
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BankStatementParserTest {

    @Test
    fun parsesRealXlsxWithSharedStringsAndExcelSerialDate() {
        val sharedStringsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst>
              <si><t>HDFC Bank Statement</t></si>
              <si><t>Date</t></si>
              <si><t>Narration</t></si>
              <si><t>Debit</t></si>
              <si><t>Credit</t></si>
              <si><t>UPI-SWIGGY-634289104215</t></si>
              <si><t>NEFT SALARY CREDIT</t></si>
            </sst>
        """.trimIndent()

        // 46017 = 2025-12-26 in Excel serial dates
        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet><sheetData>
              <row r="1"><c r="A1" t="s"><v>0</v></c></row>
              <row r="2">
                <c r="A2" t="s"><v>1</v></c>
                <c r="B2" t="s"><v>2</v></c>
                <c r="C2" t="s"><v>3</v></c>
                <c r="D2" t="s"><v>4</v></c>
              </row>
              <row r="3">
                <c r="A3"><v>46017</v></c>
                <c r="B3" t="s"><v>5</v></c>
                <c r="C3"><v>520.50</v></c>
                <c r="D3"><v>0</v></c>
              </row>
              <row r="4">
                <c r="A4"><v>46016</v></c>
                <c r="B4" t="s"><v>6</v></c>
                <c r="C4"><v>0</v></c>
                <c r="D4"><v>90000</v></c>
              </row>
            </sheetData></worksheet>
        """.trimIndent()

        val xlsxBytes = buildZip(
            "xl/sharedStrings.xml" to sharedStringsXml,
            "xl/worksheets/sheet1.xml" to sheetXml
        )

        val result = BankStatementParser.parseBytes(xlsxBytes, fileName = "HDFC_Dec.xlsx")
        assertEquals(StatementFormat.EXCEL_XLSX, result.format)
        assertEquals("HDFC Bank", result.detectedBank)
        assertEquals(2, result.transactions.size)

        val first = result.transactions[0]
        assertEquals(TransactionType.DEBIT, first.type)
        assertEquals(520.50, first.amount, 0.001)
        assertEquals(FlowCategory.FOOD, first.category)
        assertEquals(PaymentMode.UPI, first.paymentMode)

        val second = result.transactions[1]
        assertEquals(TransactionType.CREDIT, second.type)
        assertEquals(90000.0, second.amount, 0.001)
        assertEquals(FlowCategory.SALARY, second.category)
    }

    @Test
    fun parsesTabDelimitedTsvWithBankAutoDetection() {
        val tsv = "Date\tDescription\tWithdrawal\tDeposit\tRef\n" +
            "26/12/2026\tUPI-ZEPTO-1234\t410.00\t\tREF7711\n" +
            "25/12/2026\tUPI-UBER INDIA\t280.00\t\tREF7712\n"

        val result = BankStatementParser.parseBytes(tsv.toByteArray(), fileName = "ICICI_statement.tsv")
        assertEquals(StatementFormat.TSV_TXT, result.format)
        assertEquals("ICICI Bank", result.detectedBank)
        assertEquals(2, result.transactions.size)
        assertEquals(FlowCategory.GROCERIES, result.transactions[0].category)
        assertEquals(FlowCategory.TRANSPORT, result.transactions[1].category)
    }

    @Test
    fun parsesOfxStatement() {
        val ofx = """
            <OFX>
              <BANKTRANLIST>
                <STMTTRN>
                  <TRNTYPE>DEBIT
                  <DTPOSTED>20261224120000
                  <TRNAMT>-1499.00
                  <FITID>FIT001
                  <NAME>AMAZON INDIA
                  <MEMO>Online shopping
                </STMTTRN>
                <STMTTRN>
                  <TRNTYPE>CREDIT
                  <DTPOSTED>20261225120000
                  <TRNAMT>150.00
                  <FITID>FIT002
                  <NAME>Paytm Cashback
                  <MEMO>Reward
                </STMTTRN>
              </BANKTRANLIST>
            </OFX>
        """.trimIndent()

        val result = BankStatementParser.parseBytes(ofx.toByteArray(), fileName = "Axis_Dec.ofx")
        assertEquals(StatementFormat.OFX_QFX, result.format)
        assertEquals("Axis Bank", result.detectedBank)
        assertEquals(2, result.transactions.size)
        assertEquals(FlowCategory.SHOPPING, result.transactions[0].category)
        assertEquals(FlowCategory.REFUND, result.transactions[1].category)
    }

    @Test
    fun parsesJsonTransactionsArray() {
        val json = """
            {
              "bank": "SBI",
              "transactions": [
                {"date":"2026-12-20","description":"Airtel Postpaid Bill","amount":"-799.00","type":"DR","ref":"J1"},
                {"date":"2026-12-21","description":"Groww Mutual Fund SIP","debit":"5000.00","credit":"0","ref":"J2"}
              ]
            }
        """.trimIndent()

        val result = BankStatementParser.parseBytes(json.toByteArray(), fileName = "sbi_export.json")
        assertEquals(StatementFormat.JSON, result.format)
        assertEquals("SBI", result.detectedBank)
        assertEquals(2, result.transactions.size)
        assertEquals(FlowCategory.BILLS, result.transactions[0].category)
        assertEquals(FlowCategory.INVESTMENTS, result.transactions[1].category)
        assertTrue(result.transactions[0].dedupKey != result.transactions[1].dedupKey)
    }

    private fun buildZip(vararg entries: Pair<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}

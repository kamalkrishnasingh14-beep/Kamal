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

    @Test
    fun parsesCustomHeadersWithAmountInrCategoryAccountAndMode() {
        val ss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst>
              <si><t>Date</t></si>
              <si><t>Merchant / Payee</t></si>
              <si><t>Category</t></si>
              <si><t>Amount (INR)</t></si>
              <si><t>Account</t></si>
              <si><t>Payment Mode</t></si>
              <si><t>Ref / RRN</t></si>
              <si><t>Notes</t></si>
              <si><t>2026-12-09</t></si>
              <si><t>Udupi Sagar Hotel</t></si>
              <si><t>Dining &amp; Delivery</t></si>
              <si><t>Kotak ••3048</t></si>
              <si><t>UPI</t></si>
              <si><t>634370617850</t></si>
              <si><t>2026-12-10</t></si>
              <si><t>Apollo Pharmacy</t></si>
              <si><t>Healthcare &amp; Pharmacy</t></si>
              <si><t>HDFC ••8417</t></si>
              <si><t>Monthly meds</t></si>
              <si><t>2026-12-11</t></si>
              <si><t>LIC of India</t></si>
              <si><t>Insurance</t></si>
              <si><t>BillDesk</t></si>
              <si><t>Online</t></si>
              <si><t>BBPS1234567890</t></si>
            </sst>
        """.trimIndent()

        val sheet = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet><sheetData>
              <row r="1">
                <c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c>
                <c r="C1" t="s"><v>2</v></c><c r="D1" t="s"><v>3</v></c>
                <c r="E1" t="s"><v>4</v></c><c r="F1" t="s"><v>5</v></c>
                <c r="G1" t="s"><v>6</v></c><c r="H1" t="s"><v>7</v></c>
              </row>
              <row r="2">
                <c r="A2" t="s"><v>8</v></c><c r="B2" t="s"><v>9</v></c>
                <c r="C2" t="s"><v>10</v></c><c r="D2"><v>165.0</v></c>
                <c r="E2" t="s"><v>11</v></c><c r="F2" t="s"><v>12</v></c>
                <c r="G2" t="s"><v>13</v></c>
              </row>
              <row r="3">
                <c r="A3" t="s"><v>14</v></c><c r="B3" t="s"><v>15</v></c>
                <c r="C3" t="s"><v>16</v></c><c r="D3"><v>279.0</v></c>
                <c r="E3" t="s"><v>17</v></c><c r="F3" t="s"><v>12</v></c>
                <c r="H3" t="s"><v>18</v></c>
              </row>
              <row r="4">
                <c r="A4" t="s"><v>19</v></c><c r="B4" t="s"><v>20</v></c>
                <c r="C4" t="s"><v>21</v></c><c r="D4"><v>5135.0</v></c>
                <c r="E4" t="s"><v>22</v></c><c r="F4" t="s"><v>23</v></c>
                <c r="G4" t="s"><v>24</v></c>
              </row>
              <row r="5"></row>
              <row r="6"></row>
            </sheetData></worksheet>
        """.trimIndent()

        val bytes = buildZip("xl/sharedStrings.xml" to ss, "xl/worksheets/sheet1.xml" to sheet)
        val result = BankStatementParser.parseBytes(bytes, fileName = "December_2026_Transactions_(4).xlsx")
        assertEquals(StatementFormat.EXCEL_XLSX, result.format)
        assertEquals(4, result.totalRows) // excludes blank trailing rows
        assertEquals(3, result.transactions.size)

        val hotel = result.transactions[0]
        assertEquals(TransactionType.DEBIT, hotel.type)
        assertEquals(165.0, hotel.amount, 0.001)
        assertEquals(FlowCategory.FOOD, hotel.category)
        assertEquals("Kotak Bank", hotel.bankName)
        assertEquals("••3048", hotel.accountMask)
        assertEquals(PaymentMode.UPI, hotel.paymentMode)
        assertEquals("634370617850", hotel.referenceId)

        val pharmacy = result.transactions[1]
        assertEquals(TransactionType.DEBIT, pharmacy.type)
        assertEquals(FlowCategory.HEALTH, pharmacy.category)
        assertEquals("HDFC Bank", pharmacy.bankName)
        assertEquals("••8417", pharmacy.accountMask)
        assertEquals("Monthly meds", pharmacy.note)

        val lic = result.transactions[2]
        assertEquals(TransactionType.DEBIT, lic.type)
        assertEquals(FlowCategory.BILLS, lic.category)
        assertEquals(PaymentMode.NET_BANKING, lic.paymentMode)
    }

    @Test
    fun parsesUnknownHeadersAndHeaderlessTablesByContentInference() {
        val weirdHeaders = """
            Col1,Col2,Col3,Col4,Col5
            2026-12-01,Swiggy Order,₹420.50,UPI,634370617850
            2026-12-02,Blinkit Fresh,₹310.00,UPI,634370617851
            2026-12-03,Acme Salary Credit,₹85000.00,NEFT,634370617852
        """.trimIndent()

        val res1 = BankStatementParser.parseBytes(weirdHeaders.toByteArray(), fileName = "export.csv")
        assertEquals(3, res1.transactions.size)
        assertEquals(TransactionType.DEBIT, res1.transactions[0].type)
        assertEquals(420.50, res1.transactions[0].amount, 0.001)
        assertEquals(FlowCategory.FOOD, res1.transactions[0].category)
        assertEquals(PaymentMode.UPI, res1.transactions[0].paymentMode)
        assertEquals(TransactionType.CREDIT, res1.transactions[2].type)
        assertEquals(FlowCategory.SALARY, res1.transactions[2].category)

        val headerless = """
            09/12/2026,Zomato Dining,350,Kotak ••3048
            10/12/2026,Uber Ride,220,HDFC ••8417
        """.trimIndent()

        val res2 = BankStatementParser.parseBytes(headerless.toByteArray(), fileName = "raw.csv")
        assertEquals(2, res2.transactions.size)
        assertEquals(FlowCategory.FOOD, res2.transactions[0].category)
        assertEquals("Kotak Bank", res2.transactions[0].bankName)
        assertEquals(FlowCategory.TRANSPORT, res2.transactions[1].category)
        assertEquals("HDFC Bank", res2.transactions[1].bankName)
    }

    @Test
    fun selectsTransactionSheetWhenFirstXlsxSheetIsSummary() {
        val summarySheet = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet><sheetData>
              <row r="1"><c r="A1" t="inlineStr"><is><t>Summary</t></is></c></row>
              <row r="2"><c r="A2" t="inlineStr"><is><t>Total Spent</t></is></c><c r="B2"><v>500</v></c></row>
            </sheetData></worksheet>
        """.trimIndent()
        val txnSheet = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet><sheetData>
              <row r="1">
                <c r="A1" t="inlineStr"><is><t>When</t></is></c>
                <c r="B1" t="inlineStr"><is><t>Paid To</t></is></c>
                <c r="C1" t="inlineStr"><is><t>₹ Value</t></is></c>
              </row>
              <row r="2">
                <c r="A2" t="inlineStr"><is><t>2026-12-20</t></is></c>
                <c r="B2" t="inlineStr"><is><t>Netflix</t></is></c>
                <c r="C2"><v>199</v></c>
              </row>
            </sheetData></worksheet>
        """.trimIndent()

        val bytes = buildZip(
            "xl/worksheets/sheet1.xml" to summarySheet,
            "xl/worksheets/sheet2.xml" to txnSheet
        )
        val result = BankStatementParser.parseBytes(bytes, fileName = "workbook.xlsx")
        assertEquals(1, result.transactions.size)
        assertEquals(199.0, result.transactions[0].amount, 0.001)
        assertEquals(FlowCategory.ENTERTAINMENT, result.transactions[0].category)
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

package com.ringgitwise.app.data

import org.junit.Assert.*
import org.junit.Test

class StatementParserTest {
    private fun line(s: String) = StatementParser.parseLine(s)

    private fun check(text: String, amount: Double, type: String) {
        val tx = line(text)
        assertNotNull(text, tx)
        assertEquals(text, amount, tx!!.amount, 0.0)
        assertEquals(text, type, tx.type)
    }

    @Test fun statementRows() {
        check("16/10/2026 RENT 1,250.00", 1250.0, "debit")
        check("16/10/2026 | DuitNow | Harvey Norman | 1,250.00 | 3,450.00", 1250.0, "debit")
        check("20/10/2026 | Grab | 15.00 | 200.00", 15.0, "debit")
        check("20/10/2026 14:30 Lot 10 15.00", 15.0, "debit")
        check("20/10/2026 14:30 GrabFood Order 12345 25.00", 25.0, "debit")
        check("20/10/2026 KFC RM12.50 RM300.00", 12.5, "debit")
        check("20/10/2026 Mamak 14.50- 200.00", 14.5, "debit")
        check("20/10/2026 Mamak 15.00 DR", 15.0, "debit")
        check("20/10/2026 Ali 50.00 CR", 50.0, "credit")
        check("20/10/2026 Lunch 12", 12.0, "debit")
        check("20/10/2026 14:30 DuitNow QR Refund Shopee RM 25.00 RM 325.00", 25.0, "credit")
        check("20/10/2026 14:30 Quick Reload Payment RM 100.00 RM 300.00", 100.0, "transfer")
        check("18 2026-10-16 99 Speedmart 8.40", 8.4, "debit")
    }

    @Test fun failedRowsAreSkipped() {
        assertNull(line("20/10/2026 14:30 DuitNow QR Payment Failed KFC RM 25.00 RM 325.00"))
        assertTrue(StatementParser.parseFinancialText("20/10/2026 KFC Failed RM 25.00").isEmpty())
    }

    @Test fun dates() {
        assertEquals("2026-12-25", StatementParser.normalizeDate("25/12/2026"))
        assertEquals("2026-12-25", StatementParser.normalizeDate("12/25/2026"))
        assertEquals("2026-10-20", StatementParser.normalizeDate("20 Oct 26"))
        assertEquals("2026-10-20", StatementParser.normalizeDate("20 October 2026"))
        assertTrue(StatementParser.normalizeDate("45/45/2026").matches(Regex("""\d{4}-\d{2}-\d{2}""")))
    }

    @Test fun receiptUsesTheTotalActuallyPaid() {
        val r = StatementParser.parseSingleReceipt("ZUS COFFEE\nSubtotal RM 20.80\nSST 6% RM 1.25\nGrand Total RM 22.05\nCash 50.00\nChange 27.95")!!
        assertEquals(22.05, r.amount, 0.0)
        assertEquals("ZUS COFFEE", r.title)
        assertEquals(10.6, StatementParser.parseSingleReceipt("KEDAI KOPI AH SENG\nSubtotal 10.00\nTotal\n10.60")!!.amount, 0.0)
        assertEquals(1310.0, StatementParser.parseSingleReceipt("HARVEY NORMAN\nTotal RM 1,310.00")!!.amount, 0.0)
        assertEquals("LOTUS'S STORES", StatementParser.parseSingleReceipt("LOTUS'S STORES\nTotal 14.50")!!.title)
        assertEquals("Ali Bin Abu", StatementParser.parseSingleReceipt("DuitNow Transfer\nRecipient: Ali Bin Abu\nAmount RM 14.50")!!.title)
    }

    @Test fun typedNotes() {
        assertEquals(14.5, StatementParser.parseFinancialText("Mamak lunch RM 14.50").single().amount, 0.0)
        assertEquals(14.0, StatementParser.parseFinancialText("Mamak lunch RM 14").single().amount, 0.0)
        for (typed in listOf("Mamak lunch RM 14.50", "Mamak lunch RM14", "Mamak lunch - RM 14.50", "Mamak lunch 14.50"))
            assertEquals("Mamak lunch", StatementParser.parseFinancialText(typed).single().title)
        assertEquals("Uniqlo 1 Utama", StatementParser.parseFinancialText("Uniqlo 1 Utama RM 1,259.90").single().title)
    }
}

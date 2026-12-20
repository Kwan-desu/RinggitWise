package com.ringgitwise.app.ui

import com.ringgitwise.app.data.GeminiModels
import com.ringgitwise.app.data.PaymentSourceRegistry
import com.ringgitwise.app.data.ServiceBrands
import com.ringgitwise.app.data.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLogicTest {
    private fun tx(title: String, date: String, time: String = "", amount: Double = 1.0) =
        Transaction(id = title, title = title, date = date, time = time, amount = amount)

    @Test fun entriesSortByDayThenRealTimeOfDay() {
        val list = listOf(tx("noon", "2026-12-01", "12:05 PM"), tx("early", "2026-12-01", "9:30 AM"), tx("night", "2026-12-01", "21:10:09"), tx("older", "2026-11-30", "23:59"), tx("midnight", "2026-12-01", "12:10 AM"))
        assertEquals(listOf("night", "noon", "early", "midnight", "older"), list.newestFirst().map { it.title })
        assertEquals("9:10 PM", prettyTime("21:10:09"))
        assertEquals("12:10 AM", prettyTime("00:10"))
        assertEquals("", prettyTime(""))
    }

    @Test fun monthsStepAcrossYears() {
        assertEquals("2025-12", shiftMonth("2026-01", -1))
        assertEquals("2027-01", shiftMonth("2026-12", 1))
        assertEquals(29, daysInMonth("2028-02"))
        assertEquals("All time", formatDisplayMonth("all"))
    }

    @Test fun claimMessageListsItemsAndTotal() {
        val text = claimMessage("Mei", listOf(tx("Boba", "2026-12-01", amount = 12.5), tx("Rice", "2026-12-02", amount = 1000.0)), "", "012-345 6789")
        assertTrue(text.startsWith("Hi Mei"))
        assertTrue("Total: RM 1,012.50" in text)
        assertTrue("Pay me at: 012-345 6789" in text)
        assertFalse("Total" in claimMessage("", listOf(tx("Boba", "2026-12-01")), "", ""))
    }

    @Test fun receiptsFindTheirService() {
        assertEquals("tng", ServiceBrands.forMethod("Touch 'n Go eWallet").id)
        assertEquals("mae", ServiceBrands.forMethod("Maybank").id)
        assertEquals("cimb", ServiceBrands.of(tx("a", "2026-12-01").copy(method = "Card", sourceId = "cimb")).id)
    }

    @Test fun spendingCardsSplitTheTotalByPaymentMethod() {
        val cards = spendByService(
            listOf(
                tx("a", "2026-12-20", amount = 10.0).copy(method = "Maybank"),
                tx("b", "2026-12-19", amount = 5.0).copy(sourceId = "mae"),
                tx("c", "2026-12-20", amount = 40.0).copy(method = "Touch 'n Go eWallet"),
                tx("salary", "2026-12-20", amount = 900.0).copy(method = "Maybank", type = "credit"),
                tx("top up", "2026-12-20", amount = 50.0).copy(method = "CIMB OCTO", type = "transfer")
            ), "2026-12-20"
        )
        assertEquals(listOf("tng", "mae"), cards.map { it.brand.id })
        assertEquals(listOf(40.0, 15.0), cards.map { it.amount })
        assertEquals(listOf(1, 2), cards.map { it.payments })
        assertEquals(10.0, cards[1].today, 0.0)
    }

    @Test fun everyCaptureSourceHasALogoAndMatchesItsApp() {
        PaymentSourceRegistry.sources.forEach { source ->
            val brand = ServiceBrands.forSource(source.id, source.methodLabel)
            assertEquals(source.id, brand.id)
            assertTrue("${source.id} has no logo", brand.logo != 0)
        }
        // Package names as published on Google Play Malaysia
        mapOf(
            "com.cimb.cimbocto" to "cimb", "com.tpaay.bigpay" to "bigpay", "com.personal.adb" to "aeon_bank",
            "co.myboostbank.boostberhad" to "boost_bank", "my.rytbank.app" to "ryt_bank", "com.irakyatmob.bkrm" to "bank_rakyat",
            "air.app.scb.breeze.android.main.my.prod" to "scb", "com.alliance.AOPMobileApp" to "alliance",
            "com.affin.mobilebanking" to "affin", "com.bsn.mybsn" to "bsn", "com.uob.mightymy" to "uob"
        ).forEach { (pkg, id) -> assertEquals(id, PaymentSourceRegistry.findByPackage(pkg)?.id) }
    }

    @Test fun retiredGeminiModelsMoveToTheDefault() {
        listOf("", "gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-pro").forEach { assertEquals(GeminiModels.DEFAULT, GeminiModels.current(it)) }
        assertEquals("gemini-3.8-flash", GeminiModels.current("gemini-3.8-flash"))
    }
}

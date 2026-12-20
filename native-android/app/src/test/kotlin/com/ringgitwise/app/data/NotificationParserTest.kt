package com.ringgitwise.app.data

import com.ringgitwise.app.notification.AutoCaptureDeduplicator
import org.junit.Assert.*
import org.junit.Test

class NotificationParserTest {
    private fun parse(source: String, text: String, title: String = "Transaction Alert") =
        NotificationTransactionParser.parseWithSource(PaymentSourceRegistry.sources.first { it.id == source }, title, text)

    private fun amount(text: String, source: String = "mae") = parse(source, text)?.amount

    @Test fun amountsAreNeverCutShort() {
        assertEquals(1250.0, amount("You have paid RM1250.00 to ABC Trading")!!, 0.0)
        assertEquals(1250.0, amount("You have paid RM 1,250.00 to ABC Trading")!!, 0.0)
        assertEquals(10000.0, amount("Paid RM 10000.00 to ABC Trading")!!, 0.0)
        assertEquals(18.5, amount("You have paid RM 18.50 to Nasi Kandar Pelita.")!!, 0.0)
    }

    @Test fun balancesReferencesAndRewardsAreNotThePayment() {
        assertEquals(12.0, amount("Balance RM500.00. You paid RM12.00 at KFC")!!, 0.0)
        assertEquals(18.5, amount("Available balance: RM 1,234.56. You paid RM 18.50 to Pelita.")!!, 0.0)
        assertEquals(15.0, amount("Ref RM123456: Paid RM 15.00 to Mamak.")!!, 0.0)
        assertEquals(12.5, amount("You earned RM 0.50 cashback. Paid RM 12.50 at Tealive.", "tng")!!, 0.0)
        assertEquals(25.0, amount("RM 25.00 spent at Grab with Credit Card. Available credit limit: RM 8,000.00.", "cimb")!!, 0.0)
    }

    @Test fun moneyComingInIsNotSpending() {
        listOf(
            "Ali has transferred RM50.00 to you via DuitNow",
            "DuitNow transfer of RM 100.00 from SITI AMINAH to your account.",
            "Transfer of RM 50.00 from AHMAD was successful.",
            "You have received RM 20.00 from Ali",
            "RM 5.00 refunded to your card"
        ).forEach { assertNull(it, parse("mae", it)) }
    }

    @Test fun paymentsThatHaveNotHappenedAreIgnored() {
        listOf(
            "Your CIMB Credit Card bill payment of RM 1,200.00 is due on 25 Dec.",
            "Upcoming auto-debit of RM 149.00 for Unifi on 28 Dec.",
            "Your payment of RM 50.00 for Astro bill is scheduled for 25 Dec.",
            "RM 200.00 temporary hold at Shell, card ending 1234.",
            "Payment of RM 30.00 to KFC failed.",
            "Your OTP for payment of RM 30.00 is 123456"
        ).forEach { assertNull(it, parse("cimb", it)) }
    }

    @Test fun receiptsMentioningRewardsAreKeptButPromosAreNot() {
        assertEquals(15.0, amount("You paid RM 15.00 to ZUS COFFEE and earned 15 reward points!", "tng")!!, 0.0)
        assertEquals(18.0, amount("Paid RM 18.00 to KFC with RM 2.00 voucher discount.", "shopee")!!, 0.0)
        assertEquals(18.5, parse("samsung_pay", "RM 18.50 • Mastercard 9999 • Cashback 5%", "ZUS COFFEE")!!.amount, 0.0)
        assertNull(parse("tng", "Spend RM 50 and win RM 1,000 cashback voucher today!"))
        assertNull(parse("grab", "Enjoy RM 5 cashback voucher when you pay with GrabPay"))
    }

    @Test fun bankPaymentIntoOwnWalletIsATransfer() {
        assertEquals("transfer", parse("mae", "You have paid RM 100.00 to Touch 'n Go eWallet via FPX.")!!.type)
        assertEquals("transfer", parse("cimb", "You transferred RM 50.00 to GrabPay.")!!.type)
        assertEquals("debit", parse("cimb", "You paid RM 50.00 to Boost Juice Bars.")!!.type)
        assertEquals("debit", parse("cimb", "RM 20.00 was charged at Grab on 30 Nov.")!!.type)
    }

    @Test fun categoryComesFromTheShopNotTheWallet() {
        assertEquals("Groceries", parse("tng", "Paid RM 12.80 at 99 Speedmart using Touch 'n Go eWallet.")!!.category)
        assertEquals("Drinks & Cafe", parse("tng", "Paid RM 12.80 at Starbucks using Touch 'n Go eWallet.")!!.category)
        assertEquals(CATEGORY_OTHER, parse("cimb", "RM 120.00 charged to your CIMB Credit Card ending 1234 at AEON")!!.category)
        assertEquals("Parking & Tolls", parse("tng", "Paid RM 2.30 for RFID toll at PLUS")!!.category)
    }

    @Test fun merchantNamesAreClean() {
        assertEquals("MR. D.I.Y. TRADING SDN. BHD.", parse("mae", "You have paid RM 20.00 to MR. D.I.Y. TRADING SDN. BHD.")!!.title)
        assertEquals("Nasi Kandar Pelita", parse("mae", "You have paid RM 18.50 to Nasi Kandar Pelita via DuitNow QR.")!!.title)
        assertEquals("Petronas Mesra", parse("cimb", "RM 65.00 was charged at Petronas Mesra on 30 Nov.")!!.title)
        assertEquals("Jaya Grocer", parse("gxbank", "You spent RM 24.90 at Jaya Grocer with your GX Card.")!!.title)
        assertEquals("ZUS COFFEE", parse("samsung_pay", "RM 13.90 • Visa •••• 4812", "ZUS COFFEE")!!.title)
        assertEquals("Ahmad", parse("mae", "Anda telah membayar RM 20.00 kepada Ahmad.")!!.title)
        assertEquals("Siti", parse("mae", "DuitNow RM 30.00 kepada Siti berjaya.")!!.title)
    }

    @Test fun duplicateGuard() {
        val start = 1_764_600_000_000L
        fun check(seen: List<RecentCaptureFingerprint>, amount: Double, at: Long, key: String, src: String, shop: String) =
            AutoCaptureDeduplicator.evaluate(seen, amount, at, key, src, shop, nowMs = at)
        val seen = check(emptyList(), 5.0, start, "k1", "mae", "Kedai A").updatedFingerprints
        fun dup(amount: Double, gap: Long, key: String, src: String, shop: String = "Kedai A") =
            check(seen, amount, start + gap, key, src, shop).isDuplicate
        assertTrue("wallet and bank both report one payment", dup(5.0, 20_000, "k2", "samsung_pay"))
        assertTrue("same notification posted again", dup(5.0, 20_000, "k1", "mae"))
        assertFalse("RM 5 at two shops in one app", dup(5.0, 40_000, "k2", "mae", "Bakery B"))
        assertFalse("reused notification with a new amount", dup(7.0, 20_000, "k1", "mae"))
    }

    @Test fun groupedAndHiddenNotifications() {
        val tng = PaymentSourceRegistry.sources.first { it.id == "tng" }
        val grouped = NotificationTransactionParser.parseWithSource(tng, "Touch 'n Go", "2 new messages", extraTextLines = listOf("You have paid RM18.50 to Pelita"))
        assertEquals(18.5, grouped!!.amount, 0.0)
        assertNull(NotificationTransactionParser.parseWithSource(tng, "", "Sensitive notification content hidden"))
    }
}

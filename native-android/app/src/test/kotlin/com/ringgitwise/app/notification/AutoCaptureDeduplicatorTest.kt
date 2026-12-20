package com.ringgitwise.app.notification

import com.ringgitwise.app.data.NotificationTransactionParser
import com.ringgitwise.app.data.PaymentSourceRegistry
import com.ringgitwise.app.data.RecentCaptureFingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCaptureDeduplicatorTest {

    private val baseTime = 1_764_600_000_000L

    @Test
    fun sameKeyRepostAfterHours_isDuplicate() {
        val first = AutoCaptureDeduplicator.evaluate(
            existing = emptyList(),
            amount = 15.90,
            timestampMs = baseTime,
            notifKey = "0|my.com.maybank2u.life|42|null|10123",
            sourceId = "mae",
            merchant = "ZUS COFFEE",
            rawSnippet = "Paid RM 15.90 to ZUS COFFEE",
            nowMs = baseTime
        )
        assertFalse(first.isDuplicate)

        val twoHoursLater = baseTime + 2 * 3_600_000L
        val repost = AutoCaptureDeduplicator.evaluate(
            existing = first.updatedFingerprints,
            amount = 15.90,
            timestampMs = twoHoursLater,
            notifKey = "0|my.com.maybank2u.life|42|null|10123",
            sourceId = "mae",
            merchant = "ZUS COFFEE",
            rawSnippet = "Paid RM 15.90 to ZUS COFFEE",
            nowMs = twoHoursLater
        )
        assertTrue(repost.isDuplicate)
        assertEquals("same_key", repost.reason)
    }

    @Test
    fun sameContentNewKeyWithinSixHours_isDuplicate() {
        val first = AutoCaptureDeduplicator.evaluate(
            existing = emptyList(),
            amount = 28.50,
            timestampMs = baseTime,
            notifKey = "0|my.com.tngdigital.ewallet|10|null|10100",
            sourceId = "tng",
            merchant = "VILLAGE GROCER",
            rawSnippet = "Payment of RM 28.50 to VILLAGE GROCER was successful",
            nowMs = baseTime
        )
        assertFalse(first.isDuplicate)

        val oneHourLater = baseTime + 3_600_000L
        val replay = AutoCaptureDeduplicator.evaluate(
            existing = first.updatedFingerprints,
            amount = 28.50,
            timestampMs = oneHourLater,
            notifKey = "0|my.com.tngdigital.ewallet|99|null|10100",
            sourceId = "tng",
            merchant = "VILLAGE GROCER",
            rawSnippet = "Payment of RM 28.50 to VILLAGE GROCER was successful",
            nowMs = oneHourLater
        )
        assertTrue(replay.isDuplicate)
        assertEquals("same_content", replay.reason)
    }

    @Test
    fun crossAppSamsungPayAndBankWithinFiveMin_isDuplicate() {
        val spay = AutoCaptureDeduplicator.evaluate(
            existing = emptyList(),
            amount = 15.90,
            timestampMs = baseTime,
            notifKey = "0|com.samsung.android.spay|1|null|1001",
            sourceId = "samsung_pay",
            merchant = "Samsung Pay Payment",
            rawSnippet = "RM 15.90 used with Visa ending 1234",
            nowMs = baseTime
        )
        assertFalse(spay.isDuplicate)

        val fourMinLater = baseTime + 4 * 60_000L
        val bank = AutoCaptureDeduplicator.evaluate(
            existing = spay.updatedFingerprints,
            amount = 15.90,
            timestampMs = fourMinLater,
            notifKey = "0|my.com.maybank2u.life|5|null|1002",
            sourceId = "mae",
            merchant = "ZUS COFFEE SDN BHD",
            rawSnippet = "Card spent RM 15.90 at ZUS COFFEE SDN BHD",
            nowMs = fourMinLater
        )
        assertTrue(bank.isDuplicate)
        assertEquals("cross_app_amount", bank.reason)
    }

    @Test
    fun crossAppDelayedBankWithMatchingMerchantWithinFifteenMin_isDuplicate() {
        val spay = AutoCaptureDeduplicator.evaluate(
            existing = emptyList(),
            amount = 42.00,
            timestampMs = baseTime,
            notifKey = "0|com.samsung.android.spay|1|null|1001",
            sourceId = "samsung_pay",
            merchant = "ZUS COFFEE",
            rawSnippet = "Paid RM 42.00 at ZUS COFFEE",
            nowMs = baseTime
        )
        assertFalse(spay.isDuplicate)

        val eightMinLater = baseTime + 8 * 60_000L
        val bank = AutoCaptureDeduplicator.evaluate(
            existing = spay.updatedFingerprints,
            amount = 42.00,
            timestampMs = eightMinLater,
            notifKey = "0|com.cimbmalaysia.octo|9|null|1003",
            sourceId = "cimb",
            merchant = "ZUS COFFEE SDN BHD",
            rawSnippet = "CIMB debit RM 42.00 at ZUS COFFEE SDN BHD",
            nowMs = eightMinLater
        )
        assertTrue(bank.isDuplicate)
        assertEquals("cross_app_merchant", bank.reason)
    }

    @Test
    fun crossAppDifferentMerchantAfterFiveMin_isNotDuplicate() {
        val first = AutoCaptureDeduplicator.evaluate(
            existing = emptyList(),
            amount = 10.00,
            timestampMs = baseTime,
            notifKey = "0|com.samsung.android.spay|1|null|1001",
            sourceId = "samsung_pay",
            merchant = "FAMILY MART",
            rawSnippet = "Paid RM 10.00 at FAMILY MART",
            nowMs = baseTime
        )
        val eightMinLater = baseTime + 8 * 60_000L
        val second = AutoCaptureDeduplicator.evaluate(
            existing = first.updatedFingerprints,
            amount = 10.00,
            timestampMs = eightMinLater,
            notifKey = "0|my.com.tngdigital.ewallet|2|null|1002",
            sourceId = "tng",
            merchant = "7-ELEVEN",
            rawSnippet = "Paid RM 10.00 to 7-ELEVEN",
            nowMs = eightMinLater
        )
        assertFalse(second.isDuplicate)
    }

    @Test
    fun sameAppDifferentMerchantAfterOneMin_isNotDuplicate() {
        val first = AutoCaptureDeduplicator.evaluate(
            existing = emptyList(),
            amount = 5.00,
            timestampMs = baseTime,
            notifKey = "0|my.com.tngdigital.ewallet|1|null|1002",
            sourceId = "tng",
            merchant = "KEDAI KOPI A",
            rawSnippet = "Paid RM 5.00 to KEDAI KOPI A",
            nowMs = baseTime
        )
        val oneMinLater = baseTime + 60_000L
        val second = AutoCaptureDeduplicator.evaluate(
            existing = first.updatedFingerprints,
            amount = 5.00,
            timestampMs = oneMinLater,
            notifKey = "0|my.com.tngdigital.ewallet|2|null|1002",
            sourceId = "tng",
            merchant = "BAKERY B",
            rawSnippet = "Paid RM 5.00 to BAKERY B",
            nowMs = oneMinLater
        )
        assertFalse(second.isDuplicate)
    }

    @Test
    fun sameAppSameMerchantWithinTwoMin_isDuplicate() {
        val first = AutoCaptureDeduplicator.evaluate(
            existing = emptyList(),
            amount = 12.00,
            timestampMs = baseTime,
            notifKey = "0|my.com.maybank2u.life|1|null|1002",
            sourceId = "mae",
            merchant = "MIXUE",
            rawSnippet = "DuitNow QR RM 12.00 to MIXUE (Ref 111)",
            nowMs = baseTime
        )
        val twoMinLater = baseTime + 120_000L
        val second = AutoCaptureDeduplicator.evaluate(
            existing = first.updatedFingerprints,
            amount = 12.00,
            timestampMs = twoMinLater,
            notifKey = "0|my.com.maybank2u.life|2|null|1002",
            sourceId = "mae",
            merchant = "MIXUE SDN BHD",
            rawSnippet = "DuitNow QR RM 12.00 to MIXUE SDN BHD (Ref 222)",
            nowMs = twoMinLater
        )
        assertTrue(second.isDuplicate)
        assertEquals("same_app_merchant", second.reason)
    }

    @Test
    fun legacyFingerprintWithoutOptionalFields_stillDeduplicates() {
        val legacy = listOf(
            RecentCaptureFingerprint(
                amountCents = 1990L,
                timestampMs = baseTime,
                notifKey = "legacy_key",
                sourceId = "mae"
            )
        )
        val result = AutoCaptureDeduplicator.evaluate(
            existing = legacy,
            amount = 19.90,
            timestampMs = baseTime + 60_000L,
            notifKey = "legacy_key",
            sourceId = "mae",
            merchant = "GRABFOOD",
            rawSnippet = "Paid RM 19.90",
            nowMs = baseTime + 60_000L
        )
        assertTrue(result.isDuplicate)
    }

    @Test
    fun parser_handlesInboxStyleLinesAndIgnoresRedactedContent() {
        val mae = PaymentSourceRegistry.sources.first { it.id == "mae" }
        val redacted = NotificationTransactionParser.parseWithSource(
            source = mae,
            title = "MAE",
            text = "Sensitive notification content hidden",
            timestampMs = baseTime
        )
        assertNull(redacted)

        val inboxParsed = NotificationTransactionParser.parseWithSource(
            source = mae,
            title = "MAE",
            text = "2 new notifications",
            extraTextLines = listOf(
                "Paid RM 8.50 to TEALIVE",
                "Paid RM 14.20 to ORIENTAL KOPI"
            ),
            timestampMs = baseTime
        )
        assertNotNull(inboxParsed)
        assertEquals(14.20, inboxParsed!!.amount, 0.001)
        assertEquals("ORIENTAL KOPI", inboxParsed.title)
    }
}

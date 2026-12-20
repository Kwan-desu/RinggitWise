package com.ringgitwise.app.data

import org.junit.Assert.*
import org.junit.Test

class DataSafetyTest {
    @Test fun unrelatedFilesAreNotBackups() {
        listOf("{}", "[]", "hello", """{"name":"x","items":[1]}""", """{"transactions":"nope"}""", """{"transactions":[]}""")
            .forEach { assertTrue(it, Backups.parse(it).isFailure) }
    }

    @Test fun oldBackupWithoutEmptyListsStillWorks() {
        val b = Backups.parse("""{"monthlyBudget":2000.0,"transactions":[{"id":"a","date":"2026-01-01","title":"x","amount":5.0}]}""").getOrThrow()
        assertEquals(1, b.transactions.size)
        assertEquals(2000.0, b.monthlyBudget, 0.0)
    }

    @Test fun oneBadEntryDoesNotLoseTheRest() {
        val raw = """[{"id":"a","date":"2026-01-01","title":"ok","amount":5.0},{"id":"b","title":"no date"}]"""
        val d = SafeJson.decodeList(raw, Transaction.serializer())
        assertTrue(d.damaged)
        assertEquals(listOf("a"), d.items.map { it.id })
        assertTrue(SafeJson.decodeList("[{", Transaction.serializer()).damaged)
        assertFalse(SafeJson.decodeList(null, Transaction.serializer()).damaged)
    }

    @Test fun brands() {
        fun id(m: String) = ServiceBrands.forMethod(m).id
        assertEquals("tng", id("Touch 'n Go eWallet"))
        assertEquals("mae", id("MAE by Maybank"))
        assertEquals("cimb", id("CIMB OCTO"))
        assertEquals("duitnow", id("DuitNow QR"))
        assertEquals("card", id("Card Payment"))
        assertEquals("boost_bank", id("Boost Bank"))
        assertEquals("cash", id("Cash"))
        assertTrue(id("Campus thing").startsWith("other"))
        // Every capture source has its own look
        PaymentSourceRegistry.sources.forEach { assertTrue(it.id, ServiceBrands.all.any { b -> b.id == it.id }) }
    }

    @Test fun csvIsSafeToOpen() {
        val csv = ExportManager.buildCsv(listOf(Transaction(date = "2026-01-01", title = "=HYPERLINK(1)", amount = 5.0, note = "a,b")))
        assertTrue(csv.contains("'=HYPERLINK(1)"))
        assertTrue(csv.contains("\"a,b\""))
    }
}

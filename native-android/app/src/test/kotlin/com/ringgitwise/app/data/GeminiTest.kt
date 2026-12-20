package com.ringgitwise.app.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class GeminiTest {
    private fun reply(text: String, finish: String = "STOP") = buildJsonObject {
        putJsonArray("candidates") {
            addJsonObject {
                put("finishReason", finish)
                putJsonObject("content") {
                    putJsonArray("parts") {
                        addJsonObject { put("thought", true); put("text", "private reasoning") }
                        addJsonObject { put("text", text) }
                    }
                }
            }
        }
    }.toString()

    private val none = """{"summary":"ok","actions":[]}"""

    /** Answers with each status in turn and records which models were asked. */
    private class Server(vararg val statuses: Int, val ok: String) {
        val asked = mutableListOf<String>()
        val client = GeminiClient { model, _, _ ->
            val status = statuses[asked.size]
            asked += model
            GeminiClient.Reply(status, if (status == 200) ok else """{"error":{"message":"raw server text"}}""")
        }
    }

    private fun ask(server: Server, model: String = GeminiModels.HELIUM, fallback: Boolean = true) =
        runBlocking { server.client.ask("k", model, fallback, pauseMs = 0) { "{}" } }

    private fun failure(server: Server, fallback: Boolean = true) =
        assertThrows(GeminiException::class.java) { ask(server, fallback = fallback) }

    @Test fun heliumIsTheDefaultAndOldChoicesMove() {
        assertEquals("gemini-helium", GeminiModels.DEFAULT)
        listOf("", "gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-pro", "gemini-4-argon").forEach { assertEquals(GeminiModels.HELIUM, GeminiModels.current(it)) }
        assertEquals(GeminiModels.HELIUM, GeminiModels.upgraded(GeminiModels.LITE))
        assertEquals("Flash-Lite can be chosen again", GeminiModels.LITE, GeminiModels.current(GeminiModels.LITE))
        assertEquals("gemini-3.8-flash", GeminiModels.upgraded("gemini-3.8-flash"))
    }

    @Test fun busyOrUsedUpModelsFallBack() {
        val h = GeminiModels.HELIUM; val y = GeminiModels.HYDROGEN
        Server(503, 200, ok = reply(none)).let { assertEquals(h, ask(it).model); assertEquals(listOf(h, h), it.asked) }
        Server(503, 503, 200, ok = reply(none)).let { assertEquals(y, ask(it).model); assertEquals(listOf(h, h, y), it.asked) }
        Server(429, 200, ok = reply(none)).let { assertEquals(y, ask(it).model) }
        Server(429, 200, ok = reply(none)).let { assertEquals(h, ask(it, y).model) }
    }

    @Test fun otherErrorsStopAndReadWell() {
        Server(403, ok = "").let { assertTrue("didn't accept your key" in failure(it).message!!); assertEquals(1, it.asked.size) }
        Server(429, 429, ok = "").let { assertTrue("limit for Gemini Helium" in failure(it).message!!) }
        Server(429, ok = "").let { failure(it, fallback = false); assertEquals("a key test only tries its model", 1, it.asked.size) }
        Server(503, 503, 503, 503, ok = "").let { assertFalse("raw server text" in failure(it).message!!) }
    }

    @Test fun reasoningIsSkippedAndCutOffAnswersAreRefused() {
        assertEquals(none, GeminiClient.answerText(reply(none)))
        assertThrows(GeminiException::class.java) { GeminiClient.answerText(reply("""{"summary":"o""", "MAX_TOKENS")) }
        assertThrows(GeminiException::class.java) { GeminiClient.answerText("""{"promptFeedback":{"blockReason":"SAFETY"}}""") }
        assertThrows(GeminiException::class.java) { GeminiLedger.parse(GeminiAnswer("not json", "m"), addOnly = true) }
    }

    @Test fun requestKeepsInstructionsApartAndIsNotStored() {
        val schema = GeminiLedger.schema(listOf("Groceries"))
        val r = Json.parseToJsonElement(GeminiClient.request(GeminiModels.HELIUM, "rules", "read this", schema, "LOW", "image/jpeg" to "AAAA")).jsonObject
        assertEquals(false, r["store"]!!.jsonPrimitive.boolean)
        assertFalse("rules" in r["contents"].toString())
        assertEquals("LOW", r["generationConfig"]!!.jsonObject["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)
        assertFalse("thinkingConfig" in GeminiClient.request("gemini-2.5-flash-lite", "", "", schema, "LOW"))
    }

    @Test fun filesCanOnlyAddEntries() {
        val text = """{"summary":"2 found","actions":[
            {"actionType":"ADD","title":"ZUS Coffee","amount":13.9,"category":"Drinks & Cafe","date":"2026-12-03"},
            {"actionType":"DELETE","title":"Rent","amount":0,"targetId":"tx1"},
            {"actionType":"ADD","title":"Bad","amount":1e300}]}"""
        val fromFile = GeminiLedger.parse(GeminiAnswer(text, GeminiModels.HYDROGEN), addOnly = true)
        assertEquals(listOf("ZUS Coffee", "Bad"), fromFile.actions.map { it.title })
        assertEquals(listOf(13.9, 0.0), fromFile.actions.map { it.amount })
        assertEquals(GeminiModels.HYDROGEN, fromFile.model)
        assertEquals("tx1", GeminiLedger.parse(GeminiAnswer(text, "m"), addOnly = false).actions[1].targetId)
    }

    @Test fun questionsGetExactTotals() {
        fun tx(id: String, date: String, amount: Double) = Transaction(id = id, title = id, date = date, amount = amount, category = "Groceries", method = "Maybank")
        val text = GeminiLedger.ledger(
            List(250) { tx("g$it", "2026-11-05", 2.0) } + tx("dec", "2026-12-01", 40.0) + tx("pay", "2026-12-02", 900.0).copy(type = "credit") +
                tx("boba", "2026-12-03", 12.0).copy(isHelpBuy = true, claimRecipient = "Mei"), budget = 400.0
        )
        assertTrue("2026-12: spent 52.00 in 2 payments, received 900.00" in text)
        assertTrue("entries past the limit still count", "2026-11: spent 500.00 in 250 payments" in text)
        assertTrue("MAE by Maybank 52.00" in text)
        assertTrue("OWED TO THE USER: RM 12.00 (Mei 12.00)" in text)
        assertEquals(GeminiLedger.MAX_ENTRIES, text.lines().count { " | debit | " in it || " | credit | " in it })
    }
}

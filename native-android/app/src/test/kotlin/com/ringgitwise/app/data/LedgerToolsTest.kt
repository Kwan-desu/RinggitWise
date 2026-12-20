package com.ringgitwise.app.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LedgerToolsTest {
    private fun tx(id: String, date: String, amount: Double, title: String = id, category: String = "Groceries", method: String = "Maybank") =
        Transaction(id = id, title = title, date = date, amount = amount, category = category, method = method)

    private val saved = List(60) { tx("g$it", "2026-11-05", 2.0, "Jaya Grocer") } +
        tx("zus", "2026-12-01", 13.9, "ZUS Coffee", "Drinks & Cafe", "Touch 'n Go eWallet") +
        tx("dec", "2026-12-02", 40.1) +
        tx("pay", "2026-12-02", 900.0, "Salary").copy(type = "credit") +
        tx("boba", "2026-12-03", 12.0, "Tealive").copy(isHelpBuy = true, claimRecipient = "Mei") +
        tx("old", "2026-12-03", 5.0, "Cendol").copy(isHelpBuy = true, claimRecipient = "Mei", isSettled = true)

    private val bills = listOf(
        RecurringBill(name = "Unifi", amount = 99.0, dueDay = 25, startPeriod = "2026-12"),
        RecurringBill(name = "Old gym", amount = 80.0, isActive = false)
    )

    private fun tools() = LedgerTools(saved, bills, 400.0, "2026-12-20", listOf("Groceries", "Drinks & Cafe"))
    private fun args(json: String) = Json.parseToJsonElement(json).jsonObject
    private fun JsonObject.num(name: String) = this[name]!!.jsonPrimitive.double
    private fun JsonObject.str(name: String) = this[name]!!.jsonPrimitive.content
    private fun JsonObject.list(name: String) = this[name]!!.jsonArray.map { it.jsonObject }

    @Test fun totalsAreExactAndFollowTheAppsRules() {
        val december = tools().run("get_spending", args("""{"from":"2026-12-01","to":"2026-12-31","group_by":"category"}"""))
        assertEquals("money in and paid back claims don't count", 66.0, december.num("spent_rm"), 0.0)
        assertEquals(900.0, december.num("received_rm"), 0.0)
        assertEquals(listOf(52.1, 13.9), december.list("groups").map { it.num("spent_rm") })
        val months = tools().run("get_spending", args("""{"from":"2026-01-01","to":"2026-12-31","group_by":"month"}""")).list("groups")
        assertEquals(listOf("2026-12" to 66.0, "2026-11" to 120.0), months.map { it.str("month") to it.num("spent_rm") })
        assertEquals(13.9, tools().run("get_spending", args("""{"from":"2026-12-01","to":"2026-12-31","method":"TNG"}""")).num("spent_rm"), 0.0)
    }

    @Test fun searchIsLimitedButCountsEverything() {
        val t = tools()
        val all = t.run("find_entries", args("""{"text":"jaya","limit":5000}"""))
        assertEquals(60.0, all.num("found"), 0.0)
        assertEquals(LedgerTools.MAX_ENTRIES, all.list("entries").size)
        assertEquals(120.0, all.num("spent_rm"), 0.0)
        assertEquals("pay", t.run("find_entries", args("""{"sort":"largest","limit":1}""")).list("entries").single().str("id"))
        assertEquals(0.0, t.run("find_entries", args("""{"text":"nothing like this"}""")).num("found"), 0.0)
        assertEquals("51 entries", t.lookedAt)
    }

    @Test fun budgetBillsAndClaims() {
        val t = tools()
        val budget = t.run("check_budget", args("{}"))
        assertEquals(334.0, budget.num("left_rm"), 0.0)
        assertEquals(12.0, budget.num("days_left_with_today"), 0.0)
        assertEquals(27.83, budget.num("can_spend_per_day_rm"), 0.0)
        val bill = t.run("list_bills", args("{}")).list("bills").single()
        assertEquals(listOf("Unifi", "2026-12-25", "5", "false"), listOf("name", "next_due", "days_until_due", "paid_for_now").map { bill.str(it) })
        val owed = t.run("who_owes_me", args("{}"))
        assertEquals(12.0, owed.num("total_rm"), 0.0)
        assertEquals("Mei", owed.list("people").single().str("name"))
        assertEquals("your budget, your bills and who owes you", t.lookedAt)
    }

    @Test fun mistakesComeBackAsErrors() {
        val t = tools()
        listOf(
            "get_spending" to """{"from":"last month","to":"2026-12-31"}""", "get_spending" to "{}",
            "get_spending" to """{"from":"2026-12-31","to":"2026-12-01"}""", "suggest_changes" to "{}", "delete_everything" to "{}"
        ).forEach { (name, a) -> assertTrue("$name $a", "error" in t.run(name, args(a))) }
        assertEquals("", t.lookedAt)
    }

    @Test fun changesAreOnlySuggestedAndNeedARealEntry() {
        val t = tools()
        val result = t.run("suggest_changes", args("""{"actions":[
            {"actionType":"DELETE","title":"ZUS","amount":0,"targetId":"zus"},
            {"actionType":"DELETE","title":"ZUS","amount":0,"targetId":"zus"},
            {"actionType":"DELETE","title":"ZUS Coffee","amount":0,"targetId":"made-up"},
            {"actionType":"ADD","title":"Lunch","amount":0},
            {"actionType":"ADD","title":"Lunch","amount":12}]}"""))
        assertEquals("false", result.str("saved"))
        assertEquals(2, result["problems"]!!.jsonArray.size)
        assertEquals(listOf("DELETE" to "zus", "ADD" to ""), t.proposed.map { it.actionType to it.targetId })
    }

    // ---------------------------------------------------------
    // The conversation
    // ---------------------------------------------------------

    private fun reply(vararg parts: String) = """{"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[${parts.joinToString()}]}}]}"""
    private fun call(name: String, a: String = "{}", id: String = "c1") = """{"functionCall":{"id":"$id","name":"$name","args":$a},"thoughtSignature":"sig-$id"}"""

    private val sent = mutableListOf<Pair<String, JsonObject>>()
    private fun chat(vararg replies: Any): Pair<GeminiAnswer, LedgerTools> {
        sent.clear()
        val client = GeminiClient { model, _, body ->
            val r = replies[minOf(sent.size, replies.lastIndex)]
            sent += model to Json.parseToJsonElement(body).jsonObject
            if (r is Int) GeminiClient.Reply(r, "{}") else GeminiClient.Reply(200, r as String)
        }
        return runBlocking { client.chat("k", GeminiModels.HELIUM, GeminiLedger.askingInstructions("2026-12-20"), "How much on coffee?", pauseMs = 0, tools = ::tools) }
    }

    @Test fun looksThingsUpThenAnswers() {
        val first = reply(call("find_entries", """{"text":"zus"}""", "a"), call("check_budget", id = "b"))
        val (answer, used) = chat(first, reply("""{"text":"RM 13.90"}"""))
        assertEquals("RM 13.90", answer.text)
        assertEquals("your budget and 1 entry", used.lookedAt)
        assertFalse("records stay on the phone until asked for", "ZUS" in sent[0].second.toString() || "Jaya" in sent[0].second.toString())
        val turns = sent[1].second["contents"]!!.jsonArray.map { it.jsonObject }
        assertEquals("signatures go back untouched", Json.parseToJsonElement(first).jsonObject["candidates"]!!.jsonArray[0].jsonObject["content"], turns[1])
        val results = turns[2].list("parts").map { it["functionResponse"]!!.jsonObject }
        assertEquals(listOf("a" to "find_entries", "b" to "check_budget"), results.map { it.str("id") to it.str("name") })
        assertFalse("other entries aren't sent", "Jaya" in sent[1].second.toString())
        assertEquals(false, sent[1].second["store"]!!.jsonPrimitive.boolean)
    }

    @Test fun backupModelStartsOver() {
        val change = call("suggest_changes", """{"actions":[{"actionType":"ADD","title":"Lunch","amount":12}]}""")
        val (answer, used) = chat(reply(change), 429, reply(change), reply("""{"text":"Check this"}"""))
        assertEquals(GeminiModels.HYDROGEN, answer.model)
        assertEquals("nothing carried over", 1, sent[2].second["contents"]!!.jsonArray.size)
        assertEquals(1, used.proposed.size)
    }

    @Test fun stopsAskingAfterAFewSteps() {
        assertThrows(GeminiException::class.java) { chat(reply(call("check_budget"))) }
        assertEquals(GeminiClient.MAX_STEPS, sent.size)
        assertTrue("\"NONE\"" in sent.last().second["toolConfig"].toString())
        assertNull(sent.first().second["toolConfig"])
    }

    @Test fun suggestionsSurviveAnEmptyClosingReply() {
        val (answer, used) = chat(reply(call("suggest_changes", """{"actions":[{"actionType":"DELETE","title":"","amount":0,"targetId":"zus"}]}""")), reply())
        assertEquals("", answer.text)
        assertEquals("zus", used.proposed.single().targetId)
    }
}

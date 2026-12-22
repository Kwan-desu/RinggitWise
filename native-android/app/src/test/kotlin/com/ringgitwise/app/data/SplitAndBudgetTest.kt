package com.ringgitwise.app.data

import com.ringgitwise.app.ui.SplitDraft
import com.ringgitwise.app.ui.SplitFriend
import com.ringgitwise.app.ui.claimMessage
import com.ringgitwise.app.ui.spendByService
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SplitAndBudgetTest {
    private fun tx(amount: Double, category: String = "Mamak & Dining", date: String = "2026-12-20", id: String = "t") =
        Transaction(id = id, title = "Dinner", date = date, amount = amount, category = category, method = "Maybank")
    private fun split(amount: Double, vararg names: String) =
        tx(amount).copy(shares = names.map { SplitShare(it, Split.even(amount, names.size)) })

    @Test fun evenSplitsAlwaysAddUpToTheSen() {
        for (sen in listOf(1L, 2L, 99L, 100L, 10_000L, 12_345L, 999_999L)) for (friends in 1..12) {
            val total = sen / 100.0
            val shares = List(friends) { SplitShare("f$it", Split.even(total, friends)) }
            assertEquals(sen, shares.sumOf { Split.sen(it.amount) } + Split.sen(Split.yours(total, shares)))
            assertTrue("the user takes what can't be divided", Split.yours(total, shares) >= shares[0].amount)
            assertTrue(Split.isEven(total, shares))
        }
        assertEquals(33.33, Split.even(100.0, 2), 0.0)
    }

    @Test fun onlyYourShareCountsWhetherOrNotFriendsHavePaid() {
        val t = split(100.0, "Mei", "Ali")
        assertEquals(33.34, t.spent, 0.0)
        assertEquals(33.34, t.settled(setOf(t.claims[0].id), true).spent, 0.0)
        assertEquals(33.34, spendByService(listOf(t), "2026-12-20").single().amount, 0.0)
        val allTheirs = tx(50.0).copy(shares = listOf(SplitShare("Mei", 50.0)))
        assertFalse(allTheirs.countsAsSpend)
        assertEquals(0.0, tx(5.0).copy(type = "credit").spent, 0.0)
        assertEquals("old claims keep their rule", 5.0, tx(5.0).copy(isHelpBuy = true).spent, 0.0)
        assertEquals(0.0, tx(5.0).copy(isHelpBuy = true, isSettled = true).spent, 0.0)
    }

    @Test fun eachFriendIsOwedAndSettledOnTheirOwn() {
        val t = split(90.0, "Mei", "Ali")
        val whole = tx(12.0, id = "w").copy(isHelpBuy = true, claimRecipient = "mei")
        val owed = listOf(t, whole, tx(1.0, id = "x")).owed()
        assertEquals(listOf("Mei" to 30.0, "Ali" to 30.0, "mei" to 12.0), owed.map { it.claimRecipient to it.amount })
        assertEquals(owed.size, owed.map { it.id }.toSet().size)
        assertEquals("t", Split.paymentId(owed[1].id))
        val paid = t.settled(setOf(owed[1].id), true)
        assertEquals(listOf(false, true), paid.shares.map { it.isSettled })
        assertEquals(t, paid.settled(setOf(owed[1].id), false))
        assertTrue(whole.settled(setOf("w"), true).isSettled)
        assertEquals(listOf("Mei", "Ali"), listOf(t, whole).friends())
    }

    @Test fun changingTheTotalKeepsSharesPossible() {
        assertEquals(listOf(20.0, 20.0), split(90.0, "Mei", "Ali").withAmount(60.0).shares.map { it.amount })
        val custom = tx(90.0).copy(shares = listOf(SplitShare("Mei", 50.0, true)))
        assertEquals(50.0, custom.withAmount(70.0).shares[0].amount, 0.0)
        val smaller = custom.withAmount(40.0)
        assertEquals(20.0, smaller.shares[0].amount, 0.0)
        assertTrue(smaller.shares[0].isSettled)
    }

    @Test fun draftsSayWhatIsMissing() {
        assertNotNull(SplitDraft().problem(10.0))
        val typed = SplitDraft(typing = " Mei  Ling ").finished()
        assertEquals("Mei Ling", typed.friends.single().name)
        assertEquals("no one twice", 1, typed.add("mei ling").friends.size)
        assertNull(typed.problem(10.0))
        assertNotNull("one sen can't be shared", typed.problem(0.01))
        val amounts = typed.inAmounts(10.0)
        assertEquals("5", amounts.friends[0].amount)
        assertTrue("Ali" in amounts.add("Ali").problem(10.0)!!)
        assertTrue("RM 2.00" in amounts.copy(friends = listOf(SplitFriend("Mei", "12"))).problem(10.0)!!)
        val saved = tx(10.0).copy(shares = listOf(SplitShare("Mei", 7.5, true)))
        assertEquals(saved.shares, SplitDraft.of(10.0, saved.shares).shares(10.0))
        assertFalse(SplitDraft.of(10.0, saved.shares).even)
    }

    @Test fun messagesAndExportsShowTheShare() {
        val t = split(90.0, "Mei", "Ali")
        val text = claimMessage("Mei", listOf(t.claims[0]), "", "")
        assertTrue("your share" in text && "RM 30.00" in text)
        assertFalse("90" in text)
        val csv = ExportManager.buildCsv(listOf(t, tx(5.0, id = "b"))).trim().lines()
        assertTrue(csv[1], csv[1].endsWith(",30.00,Mei 30.00; Ali 30.00"))
        assertEquals("every row has every column", csv[0].count { it == ',' }, csv[2].count { it == ',' })
    }

    @Test fun oldRecordsLoadAndSplitsSurviveBackup() {
        val old = SafeJson.decodeList("""[{"id":"a","date":"2026-01-01","title":"x","amount":5.0}]""", Transaction.serializer())
        assertEquals(5.0, old.items.single().spent, 0.0)
        val bundle = BackupBundle(transactions = listOf(split(90.0, "Mei")), categoryBudgets = listOf(CategoryBudget("Groceries", 200.0), CategoryBudget("groceries", 5.0), CategoryBudget("Bad", -1.0)))
        val back = Backups.parse(Json.encodeToString(BackupBundle.serializer(), bundle)).getOrThrow()
        assertEquals(bundle.transactions, back.transactions)
        assertEquals(listOf(CategoryBudget("Groceries", 200.0)), back.categoryBudgets)
        assertNull(Backups.parse("""{"transactions":[{"date":"2026-01-01","title":"x","amount":5.0}]}""").getOrThrow().categoryBudgets)
    }

    @Test fun limitsUseYourShareOfThisMonthOnly() {
        val list = listOf(split(90.0, "Mei", "Ali"), tx(10.0, "mamak & dining", id = "b"), tx(500.0, date = "2026-11-30", id = "c"), tx(7.0, "Groceries", id = "d"))
        val uses = CategoryBudgets.use(listOf(CategoryBudget("Groceries", 100.0), CategoryBudget("Mamak & Dining", 50.0)), list, "2026-12")
        assertEquals(listOf("Mamak & Dining", "Groceries"), uses.map { it.category })
        assertEquals(40.0, uses[0].spent, 0.0)
        assertEquals(CategoryBudgets.NEAR, uses[0].level)
        assertEquals(0, uses[1].level)
        assertEquals(0, BudgetUse("a", 100.0, 79.99).level)
        assertEquals(CategoryBudgets.NEAR, BudgetUse("a", 100.0, 99.99).level)
        assertTrue("reached" in BudgetUse("a", 100.0, 100.0).message)
        assertTrue("RM 0.01 over" in BudgetUse("a", 100.0, 100.01).message)
        assertFalse(CategoryBudgets.canLimit("Tolong Beli (Help Buy)"))
    }

    @Test fun eachLevelIsAnnouncedOnceAMonth() {
        fun use(spent: Double) = listOf(BudgetUse("Food", 100.0, spent))
        val (none, a) = AnnouncedBudgets().next(use(50.0), "2026-12")
        assertTrue(none.isEmpty())
        val (near, b) = a.next(use(85.0), "2026-12")
        assertEquals(1, near.size)
        assertTrue("still 80%", b.next(use(90.0), "2026-12").first.isEmpty())
        val (full, c) = b.next(use(120.0), "2026-12")
        assertEquals(1, full.size)
        assertTrue("deleted, then put back", c.next(use(10.0), "2026-12").second.next(use(120.0), "2026-12").first.isEmpty())
        assertEquals("new month", 1, c.next(use(120.0), "2027-01").first.size)
        assertTrue("set while already over", AnnouncedBudgets().reset(use(120.0)[0], "2026-12").next(use(130.0), "2026-12").first.isEmpty())
        assertEquals("a raised limit can be reached again", 1, c.reset(use(20.0)[0], "2026-12").next(use(85.0), "2026-12").first.size)
    }

    @Test fun assistantsSeeSharesAndLimits() {
        val tools = LedgerTools(listOf(split(90.0, "Mei", "Ali")), emptyList(), 400.0, "2026-12-20", listOf("Mamak & Dining"), listOf(CategoryBudget("Mamak & Dining", 100.0)))
        fun run(name: String, args: String = "{}") = tools.run(name, Json.parseToJsonElement(args).jsonObject)
        assertEquals(30.0, run("get_spending", """{"from":"2026-12-01","to":"2026-12-31"}""")["spent_rm"]!!.jsonPrimitive.double, 0.0)
        assertEquals(60.0, run("who_owes_me")["total_rm"]!!.jsonPrimitive.double, 0.0)
        assertEquals(70.0, run("check_budget")["category_limits"]!!.jsonArray[0].jsonObject["left_rm"]!!.jsonPrimitive.double, 0.0)
        assertEquals("t", run("find_entries", """{"text":"mei"}""")["entries"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
    }
}

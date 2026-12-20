package com.ringgitwise.app.data

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar

class MoneyAndBillsTest {
    private fun day(y: Int, m: Int, d: Int): Calendar = GregorianCalendar(y, m - 1, d, 10, 0)

    @Test fun moneyInput() {
        assertEquals("4200", MoneyInput.sanitize("4,200"))
        assertEquals("12.34", MoneyInput.sanitize("12.34.56"))
        assertEquals("12.34", MoneyInput.sanitize("RM 12.345"))
        assertEquals(8, MoneyInput.sanitize("9".repeat(400)).length)
        assertNull(MoneyInput.parse(""))
        assertNull(MoneyInput.parse("0"))
        assertEquals(4200.0, MoneyInput.parse("4,200")!!, 0.0)
        assertEquals("3500.50", MoneyInput.format(3500.5))
    }

    @Test fun missedBillStaysOverdueIntoTheNextMonth() {
        val rent = RecurringBill(name = "Rent", amount = 900.0, dueDay = 28, startPeriod = "2027-01")
        assertEquals(-3, rent.daysUntilDue(day(2027, 1, 31)))
        assertEquals(-4, rent.daysUntilDue(day(2027, 2, 1)))
        val paid = rent.paid("tx1", day(2027, 2, 1))
        assertEquals("2027-01", paid.lastPaidPeriod)
        assertFalse(paid.isPaidThisPeriod(day(2027, 2, 1)))
        assertEquals(27, paid.daysUntilDue(day(2027, 2, 1)))
        val both = paid.paid("tx2", day(2027, 2, 1))
        assertTrue(both.isPaidThisPeriod(day(2027, 2, 1)))
        assertEquals("2027-01", both.unpaid().lastPaidPeriod)
    }

    @Test fun yearlyBillStaysOverdueAcrossNewYear() {
        val ins = RecurringBill(name = "Insurance", amount = 900.0, frequency = "yearly", dueDay = 31, dueMonth = 12, startPeriod = "2026")
        assertEquals(-1, ins.daysUntilDue(day(2027, 1, 1)))
        assertTrue(ins.paid("t", day(2027, 1, 1)).daysUntilDue(day(2027, 1, 1)) > 360)
    }

    @Test fun oldBillsDoNotSuddenlyShowYearsOfMissedPayments() {
        val old = RecurringBill(name = "Netflix", amount = 55.0, dueDay = 5, lastPaidPeriod = "2026-03")
        assertEquals(-15, old.migrated(day(2026, 12, 20)).daysUntilDue(day(2026, 12, 20)))
        val paidNow = old.copy(lastPaidPeriod = "2026-12").migrated(day(2026, 12, 20))
        assertTrue(paidNow.isPaidThisPeriod(day(2026, 12, 20)))
        assertFalse(paidNow.unpaid().isPaidThisPeriod(day(2026, 12, 20)))
    }

    @Test fun newBillWithPassedDueDayStartsNextMonth() {
        val b = RecurringBill(name = "Rent", amount = 1.0, dueDay = 1).withFreshStart(day(2026, 12, 20))
        assertEquals(12, b.daysUntilDue(day(2026, 12, 20)))
        assertEquals(0, RecurringBill(name = "Rent", amount = 1.0, dueDay = 20).withFreshStart(day(2026, 12, 20)).daysUntilDue(day(2026, 12, 20)))
    }

    @Test fun shortMonthsUseTheirLastDay() {
        val b = RecurringBill(name = "Rent", amount = 1.0, dueDay = 31, startPeriod = "2027-02")
        assertEquals(28, b.nextDueDate(day(2027, 2, 10)).get(Calendar.DAY_OF_MONTH))
    }

    @Test fun whatCountsAsSpending() {
        val tx = Transaction(date = "2026-12-20", title = "x", amount = 10.0)
        assertTrue(tx.countsAsSpend)
        assertFalse(tx.copy(type = "credit").countsAsSpend)
        assertFalse(tx.copy(type = "transfer").countsAsSpend)
        assertTrue(tx.copy(isHelpBuy = true).countsAsSpend)
        assertFalse(tx.copy(isHelpBuy = true, isSettled = true).countsAsSpend)
    }
}

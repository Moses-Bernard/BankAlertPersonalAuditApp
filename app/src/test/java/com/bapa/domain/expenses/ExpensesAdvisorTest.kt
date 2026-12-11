package com.bapa.domain.expenses

import com.bapa.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ExpensesAdvisorTest {
    private val advisor = ExpensesAdvisor()
    private val period = SpendingPeriod(1L, 100L)
    private fun tx(id: String = "a", amount: Long = 100L, description: String = "Food",
        type: TransactionType = TransactionType.PURCHASE,
        direction: TransactionDirection = TransactionDirection.DEBIT,
        time: Long = 10L, category: String? = null): BankTransaction =
        BankTransaction(id, "account", amount, direction, type, description, null, null,
            time, time, null, null, TransactionSource.SMS, category, false, null, null)
    private fun analyze(vararg t: BankTransaction) = advisor.analyze("account", t.toList(), period)

    @Test fun empty() { assertEquals(0, analyze().transactionCount) }
    @Test fun food() { assertEquals(100L, analyze(tx()).consumptionKobo) }
    @Test fun transferNotConsumption() {
        assertEquals(0L, analyze(tx(description = "NIP transfer", type = TransactionType.TRANSFER)).consumptionKobo)
    }
    @Test fun withdrawalNotConsumption() {
        assertEquals(0L, analyze(tx(type = TransactionType.WITHDRAWAL)).consumptionKobo)
    }
    @Test fun savingsNotConsumption() {
        assertEquals(0L, analyze(tx(description = "Thrift savings")).consumptionKobo)
    }
    @Test fun loanNotConsumption() {
        assertEquals(0L, analyze(tx(type = TransactionType.REPAYMENT)).consumptionKobo)
    }
    @Test fun feeSeparate() {
        val r = analyze(tx(description = "Commission on NIP transfer"))
        assertEquals(100L, r.categoryTotals[ExpenseCategory.BANK_CHARGES])
        assertEquals(0L, r.consumptionKobo)
    }
    @Test fun override() {
        assertEquals(100L, analyze(tx(category = "HEALTHCARE")).categoryTotals[ExpenseCategory.HEALTHCARE])
    }
    @Test fun unknownNotConsumption() {
        assertEquals(0L, analyze(tx(description = "Unknown merchant")).consumptionKobo)
    }
    @Test fun creditsNotIncomeAssumption() {
        val r = analyze(tx(direction = TransactionDirection.CREDIT))
        assertEquals(100L, r.totalInflowsKobo)
        assertEquals(0L, r.consumptionKobo)
    }
    @Test fun cashFlow() {
        assertEquals(400L, analyze(tx(), tx("b", 500L, direction = TransactionDirection.CREDIT)).netCashFlowKobo)
    }
    @Test fun refundCreditNotNetAgainstUnlinkedExpense() {
        val r = analyze(tx(), tx("b", type = TransactionType.REFUND, direction = TransactionDirection.CREDIT))
        assertEquals(100L, r.consumptionKobo)
        assertEquals(0L, r.netCashFlowKobo)
    }
    @Test fun periodBoundary() {
        assertEquals(1, analyze(tx(time = 1L), tx("b", time = 100L)).transactionCount)
    }
    @Test fun duplicateIdentity() {
        assertEquals(1, analyze(tx(), tx()).excludedCount)
    }
    @Test fun invalidAmount() { assertEquals(1, analyze(tx(amount = -1L)).excludedCount) }
    @Test fun budget() {
        val r = advisor.analyze("account", listOf(tx()), period, listOf(BudgetLimit(ExpenseCategory.FOOD, 80L)))
        assertTrue(r.budgets.single().exceeded)
        assertEquals(-20L, r.budgets.single().remainingKobo)
    }
    @Test fun comparison() {
        val r = advisor.compare("account", listOf(tx(time = 10L), tx("b", 150L, time = 110L)),
            SpendingPeriod(100L, 200L), period)
        assertEquals(50L, r.consumptionChangeKobo)
        assertEquals(50.0, requireNotNull(r.consumptionChangePercent), 0.001)
    }
    @Test fun zeroBaseline() {
        assertNull(advisor.compare("account", emptyList(), SpendingPeriod(100L, 200L), period).consumptionChangePercent)
    }
    @Test fun recurringWeekly() {
        val day = 86400000L
        val list = (0..2).map { tx(it.toString(), time = 1L + it * 7 * day) }
        assertEquals(7L, RecurringPaymentDetector().detect(list).single().approximateIntervalDays)
    }
    @Test fun twoPaymentsNotRecurring() {
        assertTrue(RecurringPaymentDetector().detect(listOf(tx(), tx("b", time = 20L))).isEmpty())
    }
    @Test fun lagosMonth() {
        assertEquals(Instant.parse("2026-05-31T23:00:00Z").toEpochMilli(), SpendingPeriods.month(2026, 6).startInclusive)
    }
    @Test fun mondayWeek() {
        assertEquals(SpendingPeriods.week(LocalDate.of(2026, 6, 15)), SpendingPeriods.week(LocalDate.of(2026, 6, 21)))
    }
    @Test(expected = IllegalArgumentException::class)
    fun mixedAccounts() { analyze(tx().copy(accountId = "other")) }
}

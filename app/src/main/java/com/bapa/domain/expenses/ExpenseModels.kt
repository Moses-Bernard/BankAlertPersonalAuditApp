package com.bapa.domain.expenses

enum class ExpenseCategory(val consumption: Boolean) {
    FOOD(true), TRANSPORT(true), HOUSING(true), UTILITIES(true),
    AIRTIME_DATA(true), EDUCATION(true), HEALTHCARE(true), SHOPPING(true),
    ENTERTAINMENT(true), BANK_CHARGES(false), GIFTS_DONATIONS(false),
    SAVINGS_INVESTMENTS(false), TRANSFERS(false), CASH_WITHDRAWALS(false),
    LOAN_REPAYMENTS(false), UNCATEGORISED(false)
}
data class SpendingPeriod(val startInclusive: Long, val endExclusive: Long) {
    init { require(startInclusive >= 0 && endExclusive > startInclusive) }
    operator fun contains(time: Long): Boolean = time >= startInclusive && time < endExclusive
}
data class BudgetLimit(val category: ExpenseCategory, val limitKobo: Long) {
    init { require(limitKobo > 0) }
}
data class BudgetStatus(val category: ExpenseCategory, val limitKobo: Long, val spentKobo: Long) {
    val remainingKobo: Long get() = limitKobo - spentKobo
    val exceeded: Boolean get() = spentKobo > limitKobo
}
data class RecurringCandidate(val description: String, val amountKobo: Long,
    val occurrences: Int, val approximateIntervalDays: Long)
data class ExpenseSummary(
    val accountId: String, val period: SpendingPeriod,
    val transactionCount: Int, val totalInflowsKobo: Long, val totalOutflowsKobo: Long,
    val consumptionKobo: Long, val categoryTotals: Map<ExpenseCategory, Long>,
    val budgets: List<BudgetStatus>, val recurringCandidates: List<RecurringCandidate>,
    val insights: List<String>, val excludedCount: Int
) {
    val netCashFlowKobo: Long get() = totalInflowsKobo - totalOutflowsKobo
}
data class SpendingComparison(val current: ExpenseSummary, val previous: ExpenseSummary) {
    val consumptionChangeKobo: Long get() = current.consumptionKobo - previous.consumptionKobo
    val consumptionChangePercent: Double? get() =
        if (previous.consumptionKobo == 0L) null
        else consumptionChangeKobo.toDouble() / previous.consumptionKobo * 100.0
}

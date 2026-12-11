package com.bapa.domain.expenses

import com.bapa.domain.model.*

class ExpensesAdvisor(
    private val categorizer: ExpenseCategorizer = ExpenseCategorizer(),
    private val recurringDetector: RecurringPaymentDetector = RecurringPaymentDetector()
) {
    fun analyze(accountId: String, transactions: List<BankTransaction>,
                period: SpendingPeriod, budgets: List<BudgetLimit> = emptyList()): ExpenseSummary {
        require(accountId.isNotBlank())
        require(transactions.all { it.accountId == accountId }) { "Mixed accounts" }
        require(budgets.map { it.category }.distinct().size == budgets.size) { "Duplicate budget category" }
        val inPeriod = transactions.filter { it.occurredAt in period }
        val valid = inPeriod.filter {
            it.transactionId.isNotBlank() && it.amountKobo > 0 && it.occurredAt > 0 &&
                it.direction != TransactionDirection.UNKNOWN
        }.distinctBy { it.transactionId }
        val totals = linkedMapOf<ExpenseCategory, Long>()
        val recurring = mutableListOf<BankTransaction>()
        var inflows = 0L
        var outflows = 0L
        var consumption = 0L
        for (t in valid) {
            if (t.direction == TransactionDirection.CREDIT) {
                inflows = Math.addExact(inflows, t.amountKobo)
            } else {
                outflows = Math.addExact(outflows, t.amountKobo)
                val category = if (t.transactionType == TransactionType.REVERSAL ||
                    t.transactionType == TransactionType.REFUND) ExpenseCategory.UNCATEGORISED
                    else categorizer.classify(t)
                totals[category] = Math.addExact(totals[category] ?: 0L, t.amountKobo)
                if (category.consumption) {
                    consumption = Math.addExact(consumption, t.amountKobo)
                    if (!t.isReversed) recurring += t
                }
            }
        }
        val statuses = budgets.map { BudgetStatus(it.category, it.limitKobo, totals[it.category] ?: 0L) }
        val candidates = recurringDetector.detect(recurring)
        val excluded = inPeriod.size - valid.size
        val insights = buildList {
            if (valid.isEmpty()) add("No valid recorded transactions for this period.")
            if (outflows > inflows) add("Recorded outflows exceed recorded inflows.")
            if (inflows > outflows) add("Recorded net cash flow is positive; this is not confirmed savings.")
            totals.filterKeys { it.consumption }.maxByOrNull { it.value }?.let {
                add("Largest classified consumption category: " + it.key.name)
            }
            if ((totals[ExpenseCategory.BANK_CHARGES] ?: 0L) > 0L) add("Review recorded bank charges.")
            if ((totals[ExpenseCategory.UNCATEGORISED] ?: 0L) > 0L) add("Review uncategorised outflows.")
            if (statuses.any { it.exceeded }) add("One or more category budgets were exceeded.")
            if (candidates.isNotEmpty()) add("Possible recurring payments found; verify before treating them as subscriptions.")
            if (excluded > 0) add("Invalid or repeated transaction identities were excluded.")
        }
        return ExpenseSummary(accountId, period, valid.size, inflows, outflows, consumption,
            totals.toMap(), statuses, candidates, insights, excluded)
    }

    fun compare(accountId: String, transactions: List<BankTransaction>,
                current: SpendingPeriod, previous: SpendingPeriod): SpendingComparison {
        require(previous.endExclusive <= current.startInclusive) { "Periods overlap or are out of order" }
        return SpendingComparison(analyze(accountId, transactions, current),
            analyze(accountId, transactions, previous))
    }
}

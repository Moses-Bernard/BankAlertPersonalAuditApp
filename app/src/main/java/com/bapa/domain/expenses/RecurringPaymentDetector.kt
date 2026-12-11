package com.bapa.domain.expenses

import com.bapa.domain.model.BankTransaction
import java.util.Locale

class RecurringPaymentDetector {
    fun detect(transactions: List<BankTransaction>): List<RecurringCandidate> {
        val day = 86_400_000L
        return transactions.filter { it.description.isNotBlank() }
            .groupBy { it.description.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ") to it.amountKobo }
            .mapNotNull { (key, group) ->
                val times = group.map { it.occurredAt }.distinct().sorted()
                if (times.size < 3) return@mapNotNull null
                val gaps = times.zipWithNext { a, b -> (b - a).toDouble() / day }
                val weekly = gaps.all { it in 6.0..8.0 }
                val monthly = gaps.all { it in 27.0..32.0 }
                if (!weekly && !monthly) null
                else RecurringCandidate(key.first, key.second, times.size, if (weekly) 7L else 30L)
            }.sortedByDescending { it.amountKobo }
    }
}

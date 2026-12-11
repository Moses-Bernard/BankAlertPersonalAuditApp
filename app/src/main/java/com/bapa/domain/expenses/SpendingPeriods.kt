package com.bapa.domain.expenses

import java.time.LocalDate
import java.time.ZoneId

object SpendingPeriods {
    private val zone = ZoneId.of("Africa/Lagos")
    private fun between(start: LocalDate, end: LocalDate) = SpendingPeriod(
        start.atStartOfDay(zone).toInstant().toEpochMilli(),
        end.atStartOfDay(zone).toInstant().toEpochMilli()
    )
    fun month(year: Int, month: Int): SpendingPeriod {
        val start = LocalDate.of(year, month, 1)
        return between(start, start.plusMonths(1))
    }
    fun week(date: LocalDate): SpendingPeriod {
        val start = date.minusDays((date.dayOfWeek.value - 1).toLong())
        return between(start, start.plusWeeks(1))
    }
}

package com.example.dailyexpenses

import com.example.dailyexpenses.viewmodel.fillMonths
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class MonthTotalsTest {
    @Test fun fillsGapsAcrossYearEnd() {
        val filled = fillMonths(listOf(MonthTotal("2026-11", 900.0), MonthTotal("2027-02", 400.0)))
        assertEquals(
            listOf(
                YearMonth.of(2026, 11) to 900.0, YearMonth.of(2026, 12) to 0.0,
                YearMonth.of(2027, 1) to 0.0, YearMonth.of(2027, 2) to 400.0
            ),
            filled
        )
    }

    @Test fun emptyAndSingle() {
        assertEquals(emptyList<Pair<YearMonth, Double>>(), fillMonths(emptyList()))
        assertEquals(listOf(YearMonth.of(2026, 5) to 10.0), fillMonths(listOf(MonthTotal("2026-05", 10.0))))
    }
}

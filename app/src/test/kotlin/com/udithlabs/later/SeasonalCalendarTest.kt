package com.udithlabs.later

import com.udithlabs.later.core.SeasonalCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SeasonalCalendarTest {

    @Test
    fun christmasLeadInAndCutoff() {
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 12, 20)))
        assertEquals("christmas", SeasonalCalendar.getActive(LocalDate.of(2026, 12, 21))?.id)
        assertEquals("christmas", SeasonalCalendar.getActive(LocalDate.of(2026, 12, 25))?.id)
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun newYearWrapsAcrossDecemberAndJanuary() {
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 12, 27)))
        assertEquals("new-year", SeasonalCalendar.getActive(LocalDate.of(2026, 12, 28))?.id)
        assertEquals("new-year", SeasonalCalendar.getActive(LocalDate.of(2027, 1, 1))?.id)
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2027, 1, 2)))
    }

    @Test
    fun easterComputusMatchesKnownYears() {
        assertEquals(LocalDate.of(2026, 4, 5), SeasonalCalendar.getEasterDate(2026))
        assertEquals(LocalDate.of(2027, 3, 28), SeasonalCalendar.getEasterDate(2027))
        assertEquals("easter", SeasonalCalendar.getActive(LocalDate.of(2026, 4, 5))?.id)
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 4, 6)))
    }

    @Test
    fun halloweenAndStPatricksBoundaries() {
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 10, 25)))
        assertEquals("halloween", SeasonalCalendar.getActive(LocalDate.of(2026, 10, 26))?.id)
        assertEquals("halloween", SeasonalCalendar.getActive(LocalDate.of(2026, 10, 31))?.id)
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 11, 1)))

        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 3, 11)))
        assertEquals("friday-13", SeasonalCalendar.getActive(LocalDate.of(2026, 3, 12))?.id)
        assertEquals("friday-13", SeasonalCalendar.getActive(LocalDate.of(2026, 3, 13))?.id)
        assertEquals("st-patricks", SeasonalCalendar.getActive(LocalDate.of(2026, 3, 14))?.id)
        assertEquals("st-patricks", SeasonalCalendar.getActive(LocalDate.of(2026, 3, 17))?.id)
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 3, 18)))
    }

    @Test
    fun nationalLazyDayAndThanksgiving() {
        assertEquals("lazy-day", SeasonalCalendar.getActive(LocalDate.of(2026, 8, 10))?.id)
        assertEquals(LocalDate.of(2026, 11, 26), SeasonalCalendar.getThanksgivingDate(2026))
        assertEquals("thanksgiving", SeasonalCalendar.getActive(LocalDate.of(2026, 11, 26))?.id)
        assertNull(SeasonalCalendar.getActive(LocalDate.of(2026, 11, 27)))
    }
}

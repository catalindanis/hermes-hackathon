package app.unscroll.engine.plus

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class PlusPricesTest {
    @Test
    fun theDefaultYearSavesThirtySevenPercentRoundedDown() {
        // 12 × 3.99 = 47.88, and 29.99 is 62.6 % of it: 37.4 % saved.
        assertEquals(37, savePercent("€3.99", "€29.99"))
    }

    @Test
    fun itIsWorkedOutFromThePricesNotALiteral() {
        assertEquals(50, savePercent("€10", "€60"))
        // 1 - 40 / 48 = 16.7 %: rounded down, never up.
        assertEquals(16, savePercent("4 lei", "40 lei"))
    }

    @Test
    fun aDecimalCommaAndTheCurrencyAfterTheAmountAreRead() {
        assertEquals(37, savePercent("3,99 €", "29,99 €"))
    }

    @Test
    fun noBadgeWithoutANumberAFreeMonthOrNoSaving() {
        assertNull(savePercent("free", "€29.99"))
        assertNull(savePercent("€0", "€29.99"))
        assertNull(savePercent("€2", "€24"))
        assertNull(savePercent("€2", "€30"))
    }
}

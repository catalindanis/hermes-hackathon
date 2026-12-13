package app.unscroll.engine.plus

import java.math.BigDecimal
import java.math.RoundingMode

private val AMOUNT = Regex("""\d+(?:[.,]\d+)?""")
private const val MONTHS_PER_YEAR = 12

/**
 * The first number in a config price such as "€3.99", "3,99 €" or "40 lei", or null when there is none. A comma is a
 * decimal separator, so a thousands separator ("1,299.00") is not read correctly: keep config prices without one.
 */
fun priceAmount(price: String): BigDecimal? = AMOUNT.find(price)?.value?.replace(',', '.')?.toBigDecimalOrNull()

/**
 * How much the yearly plan saves against twelve months, in whole percent, rounded down so it never says more than it
 * is. Null when a price has no number, the monthly price is 0, or the year saves nothing.
 */
fun savePercent(monthlyPrice: String, yearlyPrice: String): Int? {
    val monthly = priceAmount(monthlyPrice) ?: return null
    val yearly = priceAmount(yearlyPrice) ?: return null
    val twelveMonths = monthly.multiply(BigDecimal(MONTHS_PER_YEAR))
    if (twelveMonths.signum() <= 0) return null
    val saved = BigDecimal.ONE.subtract(yearly.divide(twelveMonths, 6, RoundingMode.HALF_EVEN))
        .multiply(BigDecimal(100))
        .setScale(0, RoundingMode.FLOOR)
        .toInt()
    return saved.takeIf { it > 0 }
}

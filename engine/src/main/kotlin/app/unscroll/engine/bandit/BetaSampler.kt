package app.unscroll.engine.bandit

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** A draw from Beta([alpha], [beta]). Both must be at least 1. */
internal fun Random.nextBeta(alpha: Int, beta: Int): Double {
    val x = nextGamma(alpha)
    return x / (x + nextGamma(beta))
}

/** Marsaglia and Tsang's method for Gamma([shape], 1) with shape >= 1. */
private fun Random.nextGamma(shape: Int): Double {
    val d = shape - 1.0 / 3.0
    val c = 1.0 / sqrt(9.0 * d)
    while (true) {
        val x = nextGaussian()
        val v = (1.0 + c * x).pow(3)
        if (v > 0 && ln(1.0 - nextDouble()) < x * x / 2 + d * (1.0 - v + ln(v))) return d * v
    }
}

/** Box-Muller. `1 - nextDouble()` keeps the argument of [ln] above zero. */
private fun Random.nextGaussian(): Double = sqrt(-2.0 * ln(1.0 - nextDouble())) * cos(2.0 * PI * nextDouble())

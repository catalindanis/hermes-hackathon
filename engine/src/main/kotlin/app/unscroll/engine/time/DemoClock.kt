package app.unscroll.engine.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * The real clock until [start] is called. From that moment on, elapsed time runs [timeScale] times faster, so
 * the demo doesn't wait real minutes or days. [stop] goes back to the real clock.
 */
class DemoClock(private val real: Clock, private val timeScale: Int) : Clock {
    @Volatile private var startedAt: Instant? = null

    override val zone: ZoneId get() = real.zone

    override fun now(): Instant = toClockTime(real.now())

    /** The time without any speed-up. */
    fun realNow(): Instant = real.now()

    /** [at] is a real time. Passing a saved one keeps demo time across a process restart. */
    fun start(at: Instant = real.now()) {
        startedAt = at
    }

    fun stop() {
        startedAt = null
    }

    /** This clock's time for a real one, such as a usage event timestamp. Times before the start don't change. */
    fun toClockTime(realTime: Instant): Instant {
        val start = startedAt ?: return realTime
        if (realTime.isBefore(start)) return realTime
        return start.plus(Duration.between(start, realTime).multipliedBy(timeScale.toLong()))
    }
}

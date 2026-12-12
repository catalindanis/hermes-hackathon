package app.unscroll.engine.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The only source of time in the app. Demo mode and tests swap the implementation. */
interface Clock {
    fun now(): Instant

    val zone: ZoneId
}

class SystemClock(override val zone: ZoneId = ZoneId.systemDefault()) : Clock {
    override fun now(): Instant = Instant.now()
}

class FakeClock(private var instant: Instant = Instant.EPOCH, override var zone: ZoneId = ZoneId.of("UTC")) : Clock {
    override fun now(): Instant = instant

    fun set(instant: Instant) {
        this.instant = instant
    }

    fun advance(duration: Duration) {
        instant = instant.plus(duration)
    }
}

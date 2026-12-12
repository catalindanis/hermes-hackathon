package app.unscroll.engine.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The only source of time in the app. Demo mode and tests swap the implementation. */
interface Clock {
    fun now(): Instant

    val zone: ZoneId
}

class SystemClock : Clock {
    /** Read each time, so day boundaries follow the phone when its time zone changes. */
    override val zone: ZoneId get() = ZoneId.systemDefault()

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

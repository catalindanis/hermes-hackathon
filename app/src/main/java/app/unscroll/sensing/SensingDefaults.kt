package app.unscroll.sensing

/**
 * Sensing tunables until the config loader exists. Keys mirror `assets/config/defaults.json`
 * (`targets.defaultPackages`, `poll.activeMs`, `poll.idleMs`, `poll.queryOverlapMs`); the config issue replaces this with `AppConfig`.
 */
object SensingDefaults {
    val targetPackages: Set<String> = setOf("com.instagram.android", "com.zhiliaoapp.musically")

    /** Poll interval while a target app is in the foreground. */
    const val POLL_ACTIVE_MS: Long = 1_000

    /** Poll interval while no target app is open. Sets how fast an open is detected. */
    const val POLL_IDLE_MS: Long = 1_500

    /** How far each usage query re-reads before the previous one, to catch late-written events. */
    const val QUERY_OVERLAP_MS: Long = 2_000
}

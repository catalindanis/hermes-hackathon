package app.unscroll.engine.interventions

import app.unscroll.engine.config.AppConfig

/** The one list of interventions. Its order is the order of the decisions. */
object InterventionRegistry {
    fun create(config: AppConfig): List<Intervention> = listOf(
        TimeBar(),
        HapticPulse(config.haptic),
        TintFade(config.fade),
        SystemGrayscaleAtFadeEnd(config.fade),
        OpenPause(config.openPause),
        WindDown(config.windDown),
        StoppingPoint(),
        SoftLanding()
    )
}

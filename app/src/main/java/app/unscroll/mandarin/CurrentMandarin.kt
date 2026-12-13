package app.unscroll.mandarin

import app.unscroll.data.local.Settings
import app.unscroll.engine.config.AppConfig
import app.unscroll.engine.mandarin.MandarinGrowth
import app.unscroll.engine.mandarin.MandarinState
import app.unscroll.engine.model.DayUsage
import app.unscroll.engine.plan.PlanSchedule
import app.unscroll.engine.progress.ForgivingProgress
import java.time.LocalDate

/**
 * The mandarin as it is on [today]: the Today screen shows it and the referral report sends it, so both work it out
 * here. Pass the [days] from a week before the install date.
 */
fun currentMandarin(
    settings: Settings,
    today: LocalDate,
    days: List<DayUsage>,
    config: AppConfig,
    progress: ForgivingProgress
): MandarinState {
    val installDate = settings.installDate ?: today
    return MandarinGrowth.state(
        goodDays = progress.goodDays(days, settings.targetPackages, installDate, today).count { it.value },
        planWeek = PlanSchedule.week(installDate, today),
        storedMaxStage = settings.mandarinMaxStage,
        c = config.mandarin
    )
}

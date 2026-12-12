package app.unscroll.ui.nav

/** Every navigation route, in one place. */
object Routes {
    const val TODAY = "today"
    const val QUESTS = "quests"
    const val GROUPS = "groups"
    const val SETTINGS = "settings"
    const val ONBOARDING = "onboarding"
    const val REFLECTION = "reflection"

    const val ARG_ID = "id"
    const val ARG_CODE = "code"
    const val GROUP = "group/{$ARG_ID}"
    const val JOIN = "join/{$ARG_CODE}"

    /** Must match the intent filter in AndroidManifest.xml. */
    const val JOIN_DEEP_LINK = "unscroll://$JOIN"

    fun group(id: String) = "group/$id"

    fun join(code: String) = "join/$code"
}

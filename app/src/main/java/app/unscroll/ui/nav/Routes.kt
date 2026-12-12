package app.unscroll.ui.nav

/** Every navigation route, in one place. */
object Routes {
    const val TODAY = "today"
    const val QUESTS = "quests"
    const val GROUPS = "groups"
    const val SETTINGS = "settings"
    const val REFLECTION = "reflection"

    const val ARG_ID = "id"
    const val ARG_CODE = "code"
    const val GROUP = "group/{$ARG_ID}"
    const val JOIN = "join/{$ARG_CODE}"
    const val CREATE_GROUP = "groups/create"

    /** Joining by typing the code; [JOIN] is the same screen with the code from a link. */
    const val JOIN_BY_CODE = "groups/join"

    /** Must match the intent filter in AndroidManifest.xml. */
    const val JOIN_DEEP_LINK = "unscroll://$JOIN"

    fun group(id: String) = "group/$id"

    fun join(code: String) = "join/$code"
}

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

    /** Joining by code or creating a group; [JOIN] is the same screen with the code from a link. */
    const val GROUP_START = "groups/start"

    /** Picking a goal for a group. */
    const val GROUP_GOAL = "group/{$ARG_ID}/goal"

    /** The deep-link scheme. Must match the intent filter in AndroidManifest.xml. */
    const val SCHEME = "clemio"

    /** Matched by the join intent filter in AndroidManifest.xml. */
    const val JOIN_DEEP_LINK = "$SCHEME://$JOIN"

    /** Opened by friend notifications through an explicit intent, so it needs no intent filter. */
    const val GROUP_DEEP_LINK = "$SCHEME://$GROUP"

    fun group(id: String) = "group/$id"

    fun groupDeepLink(id: String) = "$SCHEME://${group(id)}"

    fun groupGoal(id: String) = "group/$id/goal"

    fun join(code: String) = "join/$code"

    /** The invite link people share. */
    fun joinLink(code: String) = "$SCHEME://${join(code)}"
}

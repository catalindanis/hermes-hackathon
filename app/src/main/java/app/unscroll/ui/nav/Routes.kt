package app.unscroll.ui.nav

/** Every navigation route, in one place. */
object Routes {
    const val TODAY = "today"
    const val QUESTS = "quests"
    const val GROUPS = "groups"
    const val SETTINGS = "settings"
    const val REFLECTION = "reflection"

    /** The Plus plans screen. */
    const val PLUS = "plus"

    /** The invite screen: the person's referral code and Share (#80). */
    const val INVITE = "invite"

    const val ARG_ID = "id"
    const val ARG_CODE = "code"
    const val GROUP = "group/{$ARG_ID}"
    const val JOIN = "join/{$ARG_CODE}"

    /** Opened by an invite link. Codes are entered only during onboarding (#80), so after it this only explains that. */
    const val INVITE_CODE = "invite/{$ARG_CODE}"

    /** Joining by code or creating a group; [JOIN] is the same screen with the code from a link. */
    const val GROUP_START = "groups/start"

    /** Picking a goal for a group. */
    const val GROUP_GOAL = "group/{$ARG_ID}/goal"

    /** The deep-link scheme. Must match the intent filter in AndroidManifest.xml. */
    const val SCHEME = "clemio"

    /** Matched by the join intent filter in AndroidManifest.xml. */
    const val JOIN_DEEP_LINK = "$SCHEME://$JOIN"

    /** Matched by the invite intent filter in AndroidManifest.xml. */
    const val INVITE_DEEP_LINK = "$SCHEME://$INVITE_CODE"

    /** Opened by friend notifications through an explicit intent, so it needs no intent filter. */
    const val GROUP_DEEP_LINK = "$SCHEME://$GROUP"

    fun group(id: String) = "group/$id"

    fun groupDeepLink(id: String) = "$SCHEME://${group(id)}"

    fun groupGoal(id: String) = "group/$id/goal"

    fun join(code: String) = "join/$code"

    /** The invite link people share. */
    fun joinLink(code: String) = "$SCHEME://${join(code)}"

    fun invite(code: String) = "$INVITE/$code"

    /** The referral link people share from the invite screen. */
    fun inviteLink(code: String) = "$SCHEME://${invite(code)}"

    /** The code in a referral link (`clemio://invite/<code>`), or null for any other link or an empty code. */
    fun inviteCodeOf(link: String): String? {
        val prefix = "$SCHEME://$INVITE/"
        if (!link.startsWith(prefix, ignoreCase = true)) return null
        return link.substring(prefix.length).substringBefore('?').substringBefore('#').trim('/').ifBlank { null }
    }
}

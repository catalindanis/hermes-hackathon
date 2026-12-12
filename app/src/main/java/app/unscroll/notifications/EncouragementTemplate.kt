package app.unscroll.notifications

import androidx.annotation.StringRes
import app.unscroll.R

/**
 * The Encourage messages a person can send: the registry of `encouragements.template_key` values. The key is what
 * the server stores; the text is local, so a friend never types anything. Add a message here and in `strings.xml`.
 */
enum class EncouragementTemplate(val key: String, @StringRes val text: Int) {
    KEEP_GOING("keep_going", R.string.encourage_keep_going),
    PROUD_OF_YOU("proud_of_you", R.string.encourage_proud_of_you),
    YOU_GOT_THIS("you_got_this", R.string.encourage_you_got_this),
    TAKE_A_BREATH("take_a_breath", R.string.encourage_take_a_breath);

    companion object {
        /** The template stored as [key], or null for a key this version of the app does not know. */
        fun fromKey(key: String): EncouragementTemplate? = entries.firstOrNull { it.key == key }
    }
}

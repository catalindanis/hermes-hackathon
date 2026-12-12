package app.unscroll.ui.onboarding

import androidx.annotation.StringRes
import app.unscroll.R

/** The hobbies offered in onboarding. [id] is what gets stored, so don't change it. */
enum class Hobby(val id: String, @StringRes val label: Int) {
    READING("reading", R.string.hobby_reading),
    DRAWING("drawing", R.string.hobby_drawing),
    MUSIC("music", R.string.hobby_music),
    WALKING("walking", R.string.hobby_walking),
    COOKING("cooking", R.string.hobby_cooking)
}

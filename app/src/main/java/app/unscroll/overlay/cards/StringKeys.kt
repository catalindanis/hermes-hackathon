package app.unscroll.overlay.cards

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log

/** Turns the string keys of the catalogs (`textKey`, `nextKey`) into string resources. */
class StringKeys(private val context: Context) {
    /** Returns the resource id, or 0 when [key] has no string (logged, so a catalog typo shows up). */
    // Catalog keys are data, so a lookup by name is the point here.
    @SuppressLint("DiscouragedApi")
    fun resId(key: String): Int {
        val id = context.resources.getIdentifier(key, "string", context.packageName)
        if (id == 0) Log.w(TAG, "No string resource for catalog key $key")
        return id
    }

    private companion object {
        const val TAG = "StringKeys"
    }
}

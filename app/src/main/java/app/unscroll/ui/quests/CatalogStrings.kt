package app.unscroll.ui.quests

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

/**
 * The text for a string key from a catalog. Looking it up by name lets a new catalog entry ship without code
 * changes; CatalogParserTest checks that every shipped key exists.
 */
@SuppressLint("DiscouragedApi")
@Composable
fun catalogString(key: String): String {
    val context = LocalContext.current
    val id = remember(key) { context.resources.getIdentifier(key, "string", context.packageName) }
    return if (id == 0) key else stringResource(id)
}

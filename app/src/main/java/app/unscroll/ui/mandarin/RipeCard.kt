package app.unscroll.ui.mandarin

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.unscroll.R
import app.unscroll.ui.components.ClemiMood
import app.unscroll.ui.components.drawClemiMascot
import app.unscroll.ui.theme.Fraunces
import app.unscroll.ui.theme.UnscrollColors
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The card is a square, so it fits a chat and a story alike. */
internal const val RIPE_CARD_PX = 1080

private const val SHARE_DIR = "share"
private const val CARD_FILE = "clemi-ripe.png"

/** Where things sit, as a fraction of the card's side: Clemi's top edge and size, then the two lines of text. */
private const val CLEMI_TOP = 0.14f
private const val CLEMI_SIDE = 0.5f
private const val TITLE_TOP = 0.7f
private const val BRAND_TOP = 0.88f
private const val TEXT_WIDTH = 0.84f

/**
 * Everything the card says. It is only words from `strings.xml`: no numbers, apps or minutes ever reach the picture.
 */
internal data class RipeCardText(val title: String, val brand: String)

internal fun ripeCardText(context: Context): RipeCardText =
    RipeCardText(context.getString(R.string.ripe_card_title), context.getString(R.string.ripe_card_brand))

/** The authority of the `FileProvider` in the manifest. */
internal fun ripeCardAuthority(context: Context): String = "${context.packageName}.fileprovider"

/**
 * Draws the card without a screen: Clemi ripe and smiling, "My clementine is ripe" and the app's name. The density is
 * fixed, so the picture looks the same whatever the phone's font size is.
 */
internal fun renderRipeCard(text: RipeCardText, measurer: TextMeasurer, density: Density): ImageBitmap {
    val bitmap = ImageBitmap(RIPE_CARD_PX, RIPE_CARD_PX)
    val side = RIPE_CARD_PX.toFloat()
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(side, side)) {
        drawRect(UnscrollColors.AmberSoft)
        val clemi = side * CLEMI_SIDE
        val left = (side - clemi) / 2
        val top = side * CLEMI_TOP
        inset(left, top, left, side - top - clemi) { drawClemiMascot(ClemiMood.SMILE) }

        val width = (side * TEXT_WIDTH).toInt()
        val title = measurer.measure(
            text.title,
            TextStyle(
                fontFamily = Fraunces,
                fontWeight = FontWeight.SemiBold,
                fontSize = 92.sp,
                color = UnscrollColors.Ink,
                textAlign = TextAlign.Center
            ),
            constraints = Constraints(maxWidth = width)
        )
        drawText(title, topLeft = Offset((side - title.size.width) / 2, side * TITLE_TOP))
        val brand = measurer.measure(
            text.brand,
            TextStyle(fontWeight = FontWeight.Bold, fontSize = 40.sp, color = UnscrollColors.AmberText),
            constraints = Constraints(maxWidth = width)
        )
        drawText(brand, topLeft = Offset((side - brand.size.width) / 2, side * BRAND_TOP))
    }
    return bitmap
}

/** One fixed file in the cache, so sharing again replaces it and nothing piles up. */
internal fun ripeCardFile(context: Context): File =
    File(File(context.cacheDir, SHARE_DIR).apply { mkdirs() }, CARD_FILE)

/** The `content://` address the share sheet reads the card from. */
internal fun ripeCardUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, ripeCardAuthority(context), file)

/** Makes the card and returns the address the share sheet can read it from. */
internal suspend fun writeRipeCard(context: Context): Uri = withContext(Dispatchers.Default) {
    val app = context.applicationContext
    val density = Density(1f)
    val measurer = TextMeasurer(createFontFamilyResolver(app), density, LayoutDirection.Ltr)
    val bitmap = renderRipeCard(ripeCardText(app), measurer, density).asAndroidBitmap()
    val file = ripeCardFile(app)
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    ripeCardUri(app, file)
}

/** Opens the share sheet with the card. The sheet gets read access to this one file only. */
internal fun shareRipeCard(context: Context, card: Uri) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, card)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri("", card)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.ripe_card_chooser)))
}

/** Makes the card and shares it. Any failure becomes a short message, because this is a nicety, not a feature. */
internal suspend fun makeAndShareRipeCard(context: Context) {
    try {
        shareRipeCard(context, writeRipeCard(context))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Toast.makeText(context, R.string.ripe_card_failed, Toast.LENGTH_SHORT).show()
    }
}

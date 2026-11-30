/**
 * File: CampsiteImage.kt
 * Purpose: The optional campsite photo (US 02.01.02). Lets an owner pick one photo from their
 * gallery, shrinks it to a small JPEG, and turns it into Base64 text so it can be saved as its own
 * document in the Firestore "images" collection. The campsite only stores that document's ID
 * (Campsite.image_id). We are on the free Spark plan, so Firebase Storage is not used.
 *
 * User Stories Addressed:
 * - US 02.01.02: As a campsite owner, I want to provide campsite details including an optional image.
 * - US 02.01.03: As a campsite owner, I want to update details about my campsite.
 *
 * Outstanding Issues:
 * - Only one photo per campsite.
 * - Admin removal of images (US 03.03.01) is not connected to the "images" collection yet.
 */
// Name: Arham Ahmed
// Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28

package com.example.sakuraevents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.io.encoding.Base64
import kotlin.math.roundToInt

/** The longest side, in pixels, a saved campsite photo may have. */
const val IMAGE_MAX_SIDE = 800

/**
 * The most Base64 characters a saved photo may have. Firestore documents can be at most 1 MB,
 * so this leaves plenty of room for the image document's other fields.
 */
const val IMAGE_MAX_BASE64_CHARS = 700_000

/** JPEG qualities to try, best first, until the photo is small enough. */
private val JPEG_QUALITIES = listOf(85, 75, 65, 50, 35)

// ---------- Plain Kotlin logic (covered by CampsiteImageTest unit tests) ----------

/**
 * Works out the size to shrink an image to so that its longest side is at most max_side,
 * keeping its shape. Images that are already small enough keep their size (they are never enlarged).
 *
 * @param width the image's width in pixels. Must be above 0.
 * @param height the image's height in pixels. Must be above 0.
 * @param max_side the longest side allowed, in pixels. Must be above 0.
 * @return the new (width, height), each at least 1.
 */
fun scaledSize(width: Int, height: Int, max_side: Int = IMAGE_MAX_SIDE): Pair<Int, Int> {
    require(width > 0 && height > 0 && max_side > 0) { "Sizes must be above 0." }
    val longest = maxOf(width, height)
    if (longest <= max_side) return width to height
    val scale = max_side.toDouble() / longest
    return maxOf(1, (width * scale).roundToInt()) to maxOf(1, (height * scale).roundToInt())
}

/**
 * Picks how much to shrink a photo while it is being read (Android's inSampleSize), so a large
 * phone photo is never loaded at full size. The result is the biggest power of 2 that still
 * leaves the longest side at least max_side, so the final resize only has to shrink a little more.
 *
 * @param width the photo's width in pixels.
 * @param height the photo's height in pixels.
 * @param max_side the longest side wanted in the end, in pixels.
 * @return a power of 2 (1 means read at full size).
 */
fun sampleSizeFor(width: Int, height: Int, max_side: Int = IMAGE_MAX_SIDE): Int {
    val longest = maxOf(width, height)
    var sample = 1
    while (longest / (sample * 2) >= max_side) {
        sample *= 2
    }
    return sample
}

/**
 * Turns image bytes into Base64 text that can be stored in a Firestore string field.
 *
 * @param bytes the image bytes (e.g. a JPEG).
 * @return the bytes as Base64 text.
 */
fun encodeImageBase64(bytes: ByteArray): String {
    return Base64.Default.encode(bytes)
}

/**
 * Turns Base64 text from Firestore back into image bytes.
 *
 * @param text the Base64 text.
 * @return the image bytes, or null if the text is blank or not valid Base64.
 */
fun decodeImageBase64(text: String): ByteArray? {
    if (text.isBlank()) return null
    return try {
        Base64.Default.decode(text)
    } catch (e: IllegalArgumentException) {
        null
    }
}

/**
 * Checks whether a Base64 photo is small enough to save in one Firestore document.
 *
 * @param base64 the photo as Base64 text.
 * @return true if it is at most IMAGE_MAX_BASE64_CHARS long.
 */
fun fitsInImageDoc(base64: String): Boolean {
    return base64.length <= IMAGE_MAX_BASE64_CHARS
}

/** What saving the campsite form should do with the campsite's photo. */
enum class ImageAction {
    /** Leave the photo as it is. */
    KEEP,
    /** Save the newly picked photo (and delete the old one, if there was one). */
    REPLACE,
    /** Delete the old photo, leaving the campsite without one. */
    REMOVE
}

/**
 * Decides what saving the campsite form should do with the campsite's photo.
 *
 * @param old_image_id the campsite's current image document ID ("" if it has no photo).
 * @param values the checked form values.
 * @return REPLACE if a new photo was picked, REMOVE if the existing photo was removed, otherwise KEEP.
 */
fun imageActionFor(old_image_id: String, values: CampsiteFormValues): ImageAction {
    return when {
        values.new_image_base64 != null -> ImageAction.REPLACE
        values.remove_image && old_image_id.isNotBlank() -> ImageAction.REMOVE
        else -> ImageAction.KEEP
    }
}

// ---------- Android image work (covered by the CampsiteImageFormTest intent tests) ----------

/**
 * Shrinks a bitmap so its longest side is at most max_side, and turns it by the given angle.
 *
 * @param bitmap the bitmap to change.
 * @param max_side the longest side allowed, in pixels.
 * @param rotation_degrees how far to turn the image clockwise (0, 90, 180 or 270).
 * @return the shrunk and turned bitmap (may be the same bitmap if nothing needed to change).
 */
fun scaleAndRotateBitmap(bitmap: Bitmap, max_side: Int = IMAGE_MAX_SIDE, rotation_degrees: Int = 0): Bitmap {
    val (new_width, new_height) = scaledSize(bitmap.width, bitmap.height, max_side)
    val scaled = if (new_width != bitmap.width || new_height != bitmap.height) {
        Bitmap.createScaledBitmap(bitmap, new_width, new_height, true)
    } else {
        bitmap
    }
    if (rotation_degrees % 360 == 0) return scaled
    val matrix = Matrix().apply { postRotate(rotation_degrees.toFloat()) }
    return Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true)
}

/**
 * Saves a bitmap as a JPEG and turns it into Base64 text. Tries lower JPEG qualities until the
 * text fits in a Firestore document.
 *
 * @param bitmap the bitmap to save (should already be shrunk with scaleAndRotateBitmap).
 * @return the JPEG as Base64 text, or null if it could not be made small enough.
 */
fun bitmapToBase64Jpeg(bitmap: Bitmap): String? {
    for (quality in JPEG_QUALITIES) {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        val base64 = encodeImageBase64(stream.toByteArray())
        if (fitsInImageDoc(base64)) return base64
    }
    return null
}

/**
 * Turns Base64 text from Firestore into an image Compose can show.
 *
 * @param base64 the photo as Base64 text.
 * @return the image, or null if the text is not a valid image.
 */
fun base64ToImageBitmap(base64: String): ImageBitmap? {
    val bytes = decodeImageBase64(base64) ?: return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

/**
 * Reads the photo the owner picked, turns it the right way up, shrinks it, and saves it as Base64
 * JPEG text. This does slow work, so call it off the main thread.
 *
 * @param context used to open the photo.
 * @param uri the picked photo.
 * @return the photo as Base64 text, or null if it could not be read or made small enough.
 */
fun compressImageToBase64(context: Context, uri: Uri): String? {
    return try {
        val resolver = context.contentResolver
        // First only read the photo's size, so we know how much to shrink it while reading it.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight)
        }
        val sampled = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return null
        // Phone cameras often save photos sideways and record the turn in EXIF data.
        val rotation = resolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0

        bitmapToBase64Jpeg(scaleAndRotateBitmap(sampled, IMAGE_MAX_SIDE, rotation))
    } catch (e: Exception) {
        // A missing, unreadable or unsupported file just means "could not use this photo".
        null
    }
}

/**
 * Sets up the Android photo picker (no permissions needed) for the campsite form. The returned
 * function opens the picker; once the owner picks a photo it is compressed in the background and
 * on_picked is called with the Base64 text, or with null if the photo could not be used.
 * If the owner closes the picker without choosing, on_picked is not called.
 *
 * @return a function that opens the photo picker and reports the result to its on_picked argument.
 */
@Composable
fun rememberCampsiteImagePicker(): ((on_picked: (String?) -> Unit) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Holds the callback for the picker that is currently open.
    val pending = remember { arrayOfNulls<(String?) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val on_picked = pending[0] ?: return@rememberLauncherForActivityResult
        pending[0] = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val base64 = withContext(Dispatchers.Default) { compressImageToBase64(context, uri) }
            on_picked(base64)
        }
    }
    return remember(launcher) {
        { on_picked ->
            pending[0] = on_picked
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}

/**
 * Shows a campsite photo, cropped to fill the given width and height.
 *
 * @param image the photo.
 * @param description what the photo shows, for screen readers.
 * @param modifier size and test tag for the photo.
 */
@Composable
fun campsitePhoto(image: ImageBitmap, description: String, modifier: Modifier = Modifier) {
    Image(
        bitmap = image,
        contentDescription = description,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(10.dp))
    )
}

/**
 * The photo part of the campsite form: a preview of the chosen photo with buttons to choose,
 * change, or remove it.
 *
 * Test tags: "campsiteImagePreview", "chooseImageButton", "removeImageButton".
 *
 * @param preview the photo to preview, or null if there is none.
 * @param on_choose called when "Choose photo" / "Change photo" is tapped.
 * @param on_remove called when "Remove photo" is tapped.
 */
@Composable
fun campsiteImageSection(preview: ImageBitmap?, on_choose: () -> Unit, on_remove: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Photo (optional):", fontWeight = FontWeight.Bold)
        if (preview != null) {
            campsitePhoto(
                image = preview,
                description = "Campsite photo preview",
                modifier = Modifier.fillMaxWidth().height(200.dp).testTag("campsiteImagePreview")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            standardButton(
                clicked = on_choose,
                test_tag = "chooseImageButton",
                button_text = if (preview == null) "Choose Photo" else "Change Photo"
            )
            if (preview != null) {
                standardButton(
                    clicked = on_remove,
                    test_tag = "removeImageButton",
                    button_text = "Remove photo",
                    button_colour = BUTTON_COLOURS.RED
                )
            }
        }
    }
}

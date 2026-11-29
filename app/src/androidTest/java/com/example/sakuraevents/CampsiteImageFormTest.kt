/**
 * File: CampsiteImageFormTest.kt
 * Purpose: Intent (UI) tests for the optional campsite photo on the campsite form: the preview
 * appears after picking a photo, it can be removed, the picked photo is passed on when saving,
 * an existing photo is shown when editing, and a photo that cannot be used shows an error.
 * Also checks the Android image work (JPEG compression and shrinking) that unit tests cannot run.
 *
 * Target Classes: CampsiteFormScreen.kt (campsiteFormContent), CampsiteImage.kt
 *
 * User Stories Tested:
 * - US 02.01.02: As a campsite owner, I want to provide campsite details including an optional image.
 * - US 02.01.03: As a campsite owner, I want to update details about my campsite.
 *
 * The system photo picker cannot be driven from a test, so these tests give the form a fake
 * picker that returns a small JPEG made on the device.
 *
 * Outstanding Issues:
 * - Picking from the real photo picker and saving to Firestore are checked by hand in the app.
 */
// Name: Arham Ahmed
// Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28

package com.example.sakuraevents

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Intent tests for the photo part of [campsiteFormContent].
 */
@RunWith(AndroidJUnit4::class)
class CampsiteImageFormTest {

    @get:Rule
    val compose_rule = createComposeRule()

    /** The values the form last tried to save, or null if it has not saved. */
    private var saved_values: CampsiteFormValues? = null

    /**
     * Makes a small solid-colour photo and turns it into Base64 JPEG text, the same way a
     * picked photo is.
     *
     * @return the photo as Base64 text.
     */
    private fun makeTestPhotoBase64(): String {
        val bitmap = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GREEN)
        return bitmapToBase64Jpeg(bitmap)!!
    }

    /**
     * Shows the form with a fake photo picker that returns the given result straight away.
     *
     * @param picked what the fake picker returns (Base64 text, or null for "could not use photo").
     * @param campsite the campsite being edited, or null to register a new one.
     * @param existing_photo the campsite's current photo as Base64, or null for none.
     */
    private fun showForm(picked: String?, campsite: Campsite? = null, existing_photo: String? = null) {
        val existing_image = existing_photo?.let { base64ToImageBitmap(it) }
        compose_rule.setContent {
            campsiteFormContent(
                campsite = campsite,
                is_editing = campsite != null,
                on_back = {},
                on_save = { values -> saved_values = values; null },
                existing_image = existing_image,
                pick_image = { on_picked -> on_picked(picked) }
            )
        }
    }

    /** Picking a photo should show its preview, and the button should change to "Change photo". */
    @Test
    fun pickedPhotoShowsPreview() {
        showForm(picked = makeTestPhotoBase64())
        compose_rule.onNodeWithTag("campsiteImagePreview").assertDoesNotExist()

        compose_rule.onNodeWithTag("chooseImageButton").performScrollTo().performClick()

        compose_rule.onNodeWithTag("campsiteImagePreview").performScrollTo().assertIsDisplayed()
        compose_rule.onNodeWithTag("removeImageButton").performScrollTo().assertIsDisplayed()
        compose_rule.onNodeWithTag("chooseImageButton").assertTextEquals("Change photo")
    }

    /** Removing the picked photo should hide the preview and the remove button. */
    @Test
    fun removingPhotoHidesPreview() {
        showForm(picked = makeTestPhotoBase64())
        compose_rule.onNodeWithTag("chooseImageButton").performScrollTo().performClick()

        compose_rule.onNodeWithTag("removeImageButton").performScrollTo().performClick()

        compose_rule.onNodeWithTag("campsiteImagePreview").assertDoesNotExist()
        compose_rule.onNodeWithTag("removeImageButton").assertDoesNotExist()
        compose_rule.onNodeWithTag("chooseImageButton").assertTextEquals("Choose photo")
    }

    /** Saving after picking a photo should pass the picked photo on to be saved. */
    @Test
    fun savedFormCarriesPickedPhoto() {
        val photo = makeTestPhotoBase64()
        showForm(picked = photo)
        compose_rule.onNodeWithTag("campsiteNameInput").performTextInput("Pine Valley")
        compose_rule.onNodeWithTag("campsiteLocationInput").performTextInput("Jasper, AB")
        compose_rule.onNodeWithTag("maxOccupancyInput").performScrollTo().performTextInput("6")
        compose_rule.onNodeWithTag("priceInput").performScrollTo().performTextInput("30")
        compose_rule.onNodeWithTag("chooseImageButton").performScrollTo().performClick()

        compose_rule.onNodeWithTag("saveCampsiteButton").performScrollTo().performClick()

        assertEquals(photo, saved_values?.new_image_base64)
        assertFalse(saved_values!!.remove_image)
    }

    /** When editing, the campsite's current photo should be previewed, and removing it should be saved. */
    @Test
    fun editingShowsExistingPhotoAndCanRemoveIt() {
        val campsite = Campsite(UID = "camp1", name = "Pine Valley", location = "Jasper, AB",
            description = "", max_occupancy = 6, price = 30.0f, image_id = "img1")
        showForm(picked = null, campsite = campsite, existing_photo = makeTestPhotoBase64())
        compose_rule.onNodeWithTag("campsiteImagePreview").performScrollTo().assertIsDisplayed()

        compose_rule.onNodeWithTag("removeImageButton").performScrollTo().performClick()
        compose_rule.onNodeWithTag("saveCampsiteButton").performScrollTo().performClick()

        compose_rule.onNodeWithTag("campsiteImagePreview").assertDoesNotExist()
        assertTrue(saved_values!!.remove_image)
        assertNull(saved_values!!.new_image_base64)
    }

    /** A photo that cannot be used should show an error and no preview. */
    @Test
    fun unusablePhotoShowsError() {
        showForm(picked = null)

        compose_rule.onNodeWithTag("chooseImageButton").performScrollTo().performClick()

        compose_rule.onNodeWithTag("formErrorText").performScrollTo().assertIsDisplayed()
            .assertTextEquals("That photo could not be used. Please try another one.")
        compose_rule.onNodeWithTag("campsiteImagePreview").assertDoesNotExist()
    }

    /** A large photo should be shrunk so its longest side is IMAGE_MAX_SIDE, keeping its shape. */
    @Test
    fun largeBitmapIsShrunk() {
        val bitmap = Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888)
        val shrunk = scaleAndRotateBitmap(bitmap, IMAGE_MAX_SIDE)
        assertEquals(800, shrunk.width)
        assertEquals(400, shrunk.height)
    }

    /** A sideways photo should be turned the right way up (width and height swap). */
    @Test
    fun rotatedBitmapSwapsSides() {
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        val turned = scaleAndRotateBitmap(bitmap, IMAGE_MAX_SIDE, rotation_degrees = 90)
        assertEquals(300, turned.width)
        assertEquals(400, turned.height)
    }

    /** A full-size 800 px photo should fit in a Firestore document and decode back to the same size. */
    @Test
    fun compressedPhotoFitsAndDecodes() {
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        // Fill with noise, which compresses badly, to check the worst case.
        val random = java.util.Random(1)
        val pixels = IntArray(800 * 600) { random.nextInt() or 0xFF000000.toInt() }
        bitmap.setPixels(pixels, 0, 800, 0, 0, 800, 600)

        val base64 = bitmapToBase64Jpeg(bitmap)

        assertNotNull(base64)
        assertTrue(fitsInImageDoc(base64!!))
        val decoded = base64ToImageBitmap(base64)
        assertEquals(800, decoded?.width)
        assertEquals(600, decoded?.height)
    }

    /** Text that is not a photo should not turn into an image. */
    @Test
    fun invalidBase64IsNotAnImage() {
        assertNull(base64ToImageBitmap("bm90IGFuIGltYWdl")) // "not an image"
        // Make sure a real photo does decode, so the check above means something.
        assertNotNull(base64ToImageBitmap(makeTestPhotoBase64()))
    }
}

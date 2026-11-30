/**
 * File: CampsiteImageTest.kt
 * Purpose: Unit tests for the optional campsite photo: working out the shrunk size, the read-time
 * sample size, Base64 encoding and decoding, the Firestore size limit, what saving the form should
 * do with the photo, and the campsite's image ID.
 *
 * Target Classes: CampsiteImage.kt (scaledSize, sampleSizeFor, encodeImageBase64, decodeImageBase64,
 * fitsInImageDoc, imageActionFor), Campsite.kt (getImageId, setImageId)
 *
 * User Stories Tested:
 * - US 02.01.02: As a campsite owner, I want to provide campsite details including an optional image.
 * - US 02.01.03: As a campsite owner, I want to update details about my campsite.
 *
 * Outstanding Issues:
 * - The Android image work (JPEG compression, Bitmap scaling and rotation) needs a device, so it is
 *   covered by the intent tests in CampsiteImageFormTest instead.
 */
// Name: Arham Ahmed
// Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28

package com.example.sakuraevents

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for campsite photos. These run on the computer (no emulator needed).
 */
class CampsiteImageTest {

    /**
     * Makes checked form values, optionally with photo changes.
     *
     * @param new_image_base64 a newly picked photo, or null.
     * @param remove_image true if the existing photo was removed.
     * @return the form values.
     */
    private fun makeValues(new_image_base64: String? = null, remove_image: Boolean = false): CampsiteFormValues {
        return CampsiteFormValues(name = "Pine Valley", location = "Jasper, AB", description = "",
            max_occupancy = 6, price = 30.0f, tags = emptyList(),
            new_image_base64 = new_image_base64, remove_image = remove_image)
    }

    /** A wide photo should be shrunk so its width is the max side, keeping its shape. */
    @Test
    fun landscapeIsScaledToMaxWidth() {
        assertEquals(800 to 600, scaledSize(4000, 3000, 800))
    }

    /** A tall photo should be shrunk so its height is the max side, keeping its shape. */
    @Test
    fun portraitIsScaledToMaxHeight() {
        assertEquals(450 to 800, scaledSize(1080, 1920, 800))
    }

    /** A square photo should become max side by max side. */
    @Test
    fun squareIsScaledToMaxSide() {
        assertEquals(800 to 800, scaledSize(3000, 3000, 800))
    }

    /** A photo that is already small enough should keep its size, not be enlarged. */
    @Test
    fun smallImageIsNotEnlarged() {
        assertEquals(640 to 480, scaledSize(640, 480, 800))
        assertEquals(800 to 200, scaledSize(800, 200, 800))
    }

    /** A very thin photo should never shrink to 0 pixels on its short side. */
    @Test
    fun thinImageKeepsAtLeastOnePixel() {
        assertEquals(800 to 1, scaledSize(10_000, 2, 800))
    }

    /** Sizes of 0 or less are not valid images. */
    @Test(expected = IllegalArgumentException::class)
    fun zeroSizeIsRejected() {
        scaledSize(0, 100, 800)
    }

    /** A 12 MP photo should be read at a quarter size, still leaving at least 800 px to shrink from. */
    @Test
    fun largePhotoGetsSampled() {
        // 4000 / 4 = 1000 (still >= 800), 4000 / 8 = 500 (too small), so 4 is the right sample size.
        assertEquals(4, sampleSizeFor(4000, 3000, 800))
    }

    /** A photo that is not at least twice the max side should be read at full size. */
    @Test
    fun smallPhotoIsNotSampled() {
        assertEquals(1, sampleSizeFor(1500, 1000, 800))
        assertEquals(1, sampleSizeFor(300, 200, 800))
    }

    /** A photo exactly twice the max side can be read at half size and still be big enough. */
    @Test
    fun sampleSizeBoundary() {
        assertEquals(2, sampleSizeFor(1600, 1200, 800))
    }

    /** Encoding bytes and decoding the text should give back exactly the same bytes. */
    @Test
    fun base64RoundTrip() {
        // The first bytes of a JPEG file, plus every possible byte value.
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(256) { it.toByte() }
        val encoded = encodeImageBase64(bytes)
        assertArrayEquals(bytes, decodeImageBase64(encoded))
    }

    /** Base64 text should only use characters that are safe to store in a Firestore string. */
    @Test
    fun base64UsesOnlyBase64Characters() {
        val encoded = encodeImageBase64(ByteArray(300) { (it * 7).toByte() })
        assertTrue(encoded.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' })
    }

    /** Text that is not Base64 should give null instead of crashing. */
    @Test
    fun invalidBase64GivesNull() {
        assertNull(decodeImageBase64("this is not base64!"))
    }

    /** Blank text means there is no photo. */
    @Test
    fun blankBase64GivesNull() {
        assertNull(decodeImageBase64(""))
        assertNull(decodeImageBase64("   "))
    }

    /** A photo right at the size limit fits; one character more does not. */
    @Test
    fun sizeLimitBoundary() {
        assertTrue(fitsInImageDoc("A".repeat(IMAGE_MAX_BASE64_CHARS)))
        assertFalse(fitsInImageDoc("A".repeat(IMAGE_MAX_BASE64_CHARS + 1)))
    }

    /** The size limit should leave room under Firestore's 1 MB document limit. */
    @Test
    fun sizeLimitIsUnderFirestoreLimit() {
        assertTrue(IMAGE_MAX_BASE64_CHARS < 1_000_000)
    }

    /** Picking a new photo should replace the old one, whether or not there was one. */
    @Test
    fun newPhotoReplaces() {
        assertEquals(ImageAction.REPLACE, imageActionFor("img1", makeValues(new_image_base64 = "abcd")))
        assertEquals(ImageAction.REPLACE, imageActionFor("", makeValues(new_image_base64 = "abcd")))
    }

    /** Removing the existing photo should remove it. */
    @Test
    fun removingPhotoRemoves() {
        assertEquals(ImageAction.REMOVE, imageActionFor("img1", makeValues(remove_image = true)))
    }

    /** Removing when there was no saved photo (e.g. picked then removed while registering) changes nothing. */
    @Test
    fun removingWithNoSavedPhotoKeeps() {
        assertEquals(ImageAction.KEEP, imageActionFor("", makeValues(remove_image = true)))
    }

    /** Saving without touching the photo should keep it. */
    @Test
    fun untouchedPhotoIsKept() {
        assertEquals(ImageAction.KEEP, imageActionFor("img1", makeValues()))
    }

    /** A new campsite has no photo, and its image ID can be set and cleared. */
    @Test
    fun campsiteImageIdCanBeSetAndCleared() {
        val campsite = Campsite(UID = "camp1", name = "Pine Valley", location = "Jasper, AB",
            description = "", max_occupancy = 6, price = 30.0f)
        assertEquals("", campsite.getImageId())
        campsite.setImageId("img1")
        assertEquals("img1", campsite.getImageId())
        campsite.setImageId("")
        assertEquals("", campsite.getImageId())
    }

    /** Building a campsite from the form should not give it a photo; the screen sets that after saving it. */
    @Test
    fun buildCampsiteFromFormHasNoImageId() {
        val campsite = buildCampsiteFromForm("camp1", makeValues(new_image_base64 = "abcd"))
        assertEquals("", campsite.getImageId())
    }
}

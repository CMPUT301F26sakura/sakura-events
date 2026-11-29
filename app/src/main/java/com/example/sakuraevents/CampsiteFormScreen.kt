/**
 * File: CampsiteFormScreen.kt
 * Purpose: Provides the Jetpack Compose form for registering a new campsite or editing an
 * existing campsite, including per-field error highlighting, optional campsite photo upload
 * (CampsiteImage.kt), map geolocation setup, tags, booking period selection, optional waitlist
 * capacity, and navigation to lottery assignment.
 *
 * Design Pattern: Uses unidirectional data flow and stateless UI separation
 * (`campsiteFormScreen` connects to [FirestoreDriver], while `campsiteFormContent` renders
 * pure UI state so tests can run without Firebase).
 *
 * User Stories Addressed:
 * - US 02.01.01: As a campsite owner, I want to register my campsite with the app.
 * - US 02.01.02: As a campsite owner, I want to provide campsite details including name,
 *   location, description (amenities), maximum occupancy, map location, optional image, and tags.
 * - US 02.01.03: As a campsite owner, I want to update details about my campsite.
 * - US 02.04.04: As a campsite owner, I want to set a booking period.
 * - US 02.04.07: As a campsite owner, I want to optionally set a capacity for my lottery waitlist.
 *
 * Outstanding Issues:
 * - None.
 */
// Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Build owner campsite screens for US 02.01.01-02.01.04 and US 02.03.01", 2026-11-05

package com.example.sakuraevents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Holds the validated values entered into the campsite registration/edit form.
 *
 * @property name Display name of the campsite.
 * @property location Text location or park name.
 * @property description Description and amenities text.
 * @property max_occupancy Maximum allowed guests.
 * @property price Nightly rate.
 * @property tags Descriptive tags for filtering.
 * @property booking_period_dates Selected booking dates ("yyyy-MM-dd").
 * @property waitlist_capacity Optional lottery waitlist cap (0 = unlimited).
 * @property latitude Map latitude coordinate.
 * @property longitude Map longitude coordinate.
 * @property new_image_base64 Newly picked photo as Base64 JPEG text, or null if unchanged.
 * @property remove_image True if the owner removed the campsite's existing photo.
 */
data class CampsiteFormValues(
    val name: String,
    val location: String,
    val description: String,
    val max_occupancy: Int,
    val price: Float,
    val tags: List<String>,
    val booking_period_dates: List<String> = emptyList(),
    val waitlist_capacity: Int = 0,
    val latitude: Double? = null,
    val longitude: Double? = null,
    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
    val new_image_base64: String? = null,
    val remove_image: Boolean = false
)

/**
 * Holds validation error messages for each field in the campsite form.
 * A null value means that field is valid.
 *
 * @property name Error message for the campsite name field, or null.
 * @property location Error message for the location field, or null.
 * @property max_occupancy Error message for max occupancy, or null.
 * @property price Error message for price per night, or null.
 * @property description Error message for description and amenities, or null.
 * @property map_location Error message for map coordinates, or null.
 * @property tags Error message for tags, or null.
 * @property booking_period Error message for booking period, or null.
 * @property waitlist_capacity Error message for optional waitlist capacity (only if invalid), or null.
 */
data class CampsiteFormErrors(
    val name: String? = null,
    val location: String? = null,
    val max_occupancy: String? = null,
    val price: String? = null,
    val description: String? = null,
    val map_location: String? = null,
    val tags: String? = null,
    val booking_period: String? = null,
    val waitlist_capacity: String? = null
) {
    /** True if at least one field has a validation error. */
    val has_errors: Boolean
        get() = name != null ||
                location != null ||
                max_occupancy != null ||
                price != null ||
                description != null ||
                map_location != null ||
                tags != null ||
                booking_period != null ||
                waitlist_capacity != null
}

/**
 * Checks the basic campsite fields and returns the first error message found, or null if valid.
 * Kept for backwards compatibility with existing unit tests.
 *
 * @param name Campsite name text.
 * @param location Campsite location text.
 * @param max_occupancy_text Max occupancy as typed text.
 * @param price_text Price per night as typed text.
 * @return A message describing the first problem found, or null if valid.
 */
fun validateCampsiteForm(
    name: String,
    location: String,
    max_occupancy_text: String,
    price_text: String
): String? {
    if (name.isBlank()) return "Please enter a name."
    if (location.isBlank()) return "Please enter a location."
    val max_occupancy = max_occupancy_text.trim().toIntOrNull()
    if (max_occupancy == null || max_occupancy <= 0) return "Max occupancy must be a whole number above 0."
    val price = price_text.trim().toFloatOrNull()
    if (price == null || price < 0.0f) return "Price must be a number that is 0 or more."
    return null
}

/**
 * Validates every field in the campsite form at once so each invalid or missing required
 * field can be highlighted individually.
 *
 * Required fields follow US 02.01.02 and US 02.04.04 (name, location, max occupancy, price,
 * description, map location, tags, and booking period). Waitlist capacity is optional per
 * US 02.04.07, so blank or "0" is accepted and only invalid values produce an error.
 *
 * @param name Campsite name text.
 * @param location Campsite location text.
 * @param max_occupancy_text Max occupancy as typed text.
 * @param price_text Price per night as typed text.
 * @param description Description and amenities text.
 * @param latitude_text Latitude coordinate text.
 * @param longitude_text Longitude coordinate text.
 * @param tags List of added tags.
 * @param booking_period_dates List of selected booking dates.
 * @param waitlist_capacity_text Optional waitlist capacity text.
 * @return A [CampsiteFormErrors] object containing per-field messages.
 */
// Name: Devesh Darji
// The following function / lines of code were generated / modified by Google Gemini Neon Model.
// Prompt: "How do I check all required campsite form fields and show red errors only on missing or wrong ones?" 2026-11-28
// Checks every required field at once and keeps waitlist capacity optional.
fun validateCampsiteFormFields(
    name: String,
    location: String,
    max_occupancy_text: String,
    price_text: String,
    description: String,
    latitude_text: String,
    longitude_text: String,
    tags: List<String>,
    booking_period_dates: List<String>,
    waitlist_capacity_text: String
): CampsiteFormErrors {
    val max_occupancy = max_occupancy_text.trim().toIntOrNull()
    val price = price_text.trim().toFloatOrNull()

    // Check required map coordinates.
    val lat_trim = latitude_text.trim()
    val lng_trim = longitude_text.trim()
    val lat = lat_trim.toDoubleOrNull()
    val lng = lng_trim.toDoubleOrNull()
    val map_error = when {
        lat_trim.isBlank() && lng_trim.isBlank() -> "Map location is required."
        lat_trim.isBlank() || lng_trim.isBlank() -> "Enter both latitude and longitude."
        lat == null || lat !in -90.0..90.0 -> "Latitude must be between -90 and 90."
        lng == null || lng !in -180.0..180.0 -> "Longitude must be between -180 and 180."
        else -> null
    }

    // Waitlist capacity is optional; only flag it if the user typed an invalid value.
    val cap_trim = waitlist_capacity_text.trim()
    val cap = cap_trim.toIntOrNull()
    val cap_error = if (cap_trim.isNotEmpty() && (cap == null || cap < 0)) {
        "Enter 0 or a positive whole number."
    } else {
        null
    }

    return CampsiteFormErrors(
        name = if (name.isBlank()) "Name is required." else null,
        location = if (location.isBlank()) "Location is required." else null,
        max_occupancy = if (max_occupancy == null || max_occupancy <= 0) "Must be a whole number above 0." else null,
        price = if (price == null || price < 0.0f) "Must be 0 or higher." else null,
        description = if (description.isBlank()) "Description is required." else null,
        map_location = map_error,
        tags = if (tags.isEmpty()) "Add at least one tag." else null,
        booking_period = if (booking_period_dates.isEmpty()) "Select a booking period." else null,
        waitlist_capacity = cap_error
    )
}

/**
 * Builds a new [Campsite] model from validated form values.
 * @param uid The Firestore document UID assigned to the campsite.
 * @param values The validated [CampsiteFormValues].
 * @return A new [Campsite] populated with tags, booking dates, capacity, and map location.
 */
fun buildCampsiteFromForm(uid: String, values: CampsiteFormValues): Campsite {
    val campsite = Campsite(
        UID = uid,
        name = values.name,
        location = values.location,
        description = values.description,
        max_occupancy = values.max_occupancy,
        price = values.price,
        waitlist_capacity = values.waitlist_capacity,
        latitude = values.latitude,
        longitude = values.longitude
    )
    values.tags.forEach { campsite.addTag(it) }
    values.booking_period_dates.forEach { campsite.addBookingPeriod(it) }
    return campsite
}

/**
 * Updates an existing [Campsite] in place with values from the form.
 * @param campsite The existing [Campsite] being edited.
 * @param values The validated [CampsiteFormValues] to copy into the campsite.
 */
fun applyFormToCampsite(campsite: Campsite, values: CampsiteFormValues) {
    campsite.setName(values.name)
    campsite.setLocation(values.location)
    campsite.setDescription(values.description)
    campsite.setMaxOccupancy(values.max_occupancy)
    campsite.setPrice(values.price)
    campsite.setWaitlistCapacity(values.waitlist_capacity)
    campsite.setLatitude(values.latitude)
    campsite.setLongitude(values.longitude)

    // Sync removed and added tags.
    campsite.tags.filter { it !in values.tags }.forEach { campsite.removeTag(it) }
    values.tags.forEach { campsite.addTag(it) }

    // Sync removed and added booking dates.
    campsite.booking_period_dates.filter { it !in values.booking_period_dates }
        .forEach { campsite.removeBookingPeriodDate(it) }
    values.booking_period_dates.forEach { campsite.addBookingPeriod(it) }
}

/**
 * App-connected campsite registration and edit screen backed by [FirestoreDriver].
 * @param nav_controller The app's [NavController] for returning or opening lottery setup.
 * @param firestore_driver The [FirestoreDriver] used to read and persist campsite data.
 * @param campsite_uid UID of the campsite to edit, or null when registering a new campsite.
 */
@Composable
fun campsiteFormScreen(nav_controller: NavController, firestore_driver: FirestoreDriver, campsite_uid: String?) {
    val campsite = campsite_uid?.let { firestore_driver.campsites[it] }

    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Show Signing in until anonymous sign-in finishes on owner screens", 2026-11-26
    // Wait for anonymous sign-in before registering a new campsite.
    if (campsite_uid == null && firestore_driver.current_user_uid == null) {
        signingInContent("Register Campsite") { nav_controller.popBackStack() }
        return
    }

    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
    // When editing, fetch the campsite's current photo so the form can preview it (US 02.01.02).
    val existing_image_id = campsite?.getImageId() ?: ""
    LaunchedEffect(existing_image_id) { firestore_driver.loadImage(existing_image_id) }
    val pick_image = rememberCampsiteImagePicker()

    campsiteFormContent(
        campsite = campsite,
        is_editing = campsite_uid != null,
        on_back = { nav_controller.popBackStack() },
        on_assign_lottery = { nav_controller.navigate("OwnerLotteries") },
        existing_image = firestore_driver.images[existing_image_id],
        pick_image = pick_image,
        on_save = save@{ values ->
            if (campsite_uid != null) {
                if (campsite == null) return@save "Campsite not found."
                applyFormToCampsite(campsite, values)
                // Photo (US 02.01.02): save new photo first, then delete replaced photo after updating campsite.
                val old_image_id = campsite.getImageId()
                when (imageActionFor(old_image_id, values)) {
                    ImageAction.REPLACE -> {
                        val new_image_id = firestore_driver.newImageId()
                        firestore_driver.saveImage(new_image_id, values.new_image_base64!!, campsite.UID)
                        campsite.setImageId(new_image_id)
                    }
                    ImageAction.REMOVE -> campsite.setImageId("")
                    ImageAction.KEEP -> {}
                }
                firestore_driver.updateCampsite(campsite)
                if (old_image_id.isNotBlank() && old_image_id != campsite.getImageId()) {
                    firestore_driver.deleteImage(old_image_id)
                }
            } else {
                val owner_uid = firestore_driver.current_user_uid
                    ?: return@save "Still signing in. Please try again."
                val owner = firestore_driver.owners[owner_uid]
                    ?: return@save "Owner \"$owner_uid\" was not found."
                val new_campsite = buildCampsiteFromForm(
                    firestore_driver.generateNextUid(firestore_driver.campsites.keys),
                    values
                )
                // Photo (US 02.01.02): save it first so the new campsite never points to a missing photo.
                if (values.new_image_base64 != null) {
                    val new_image_id = firestore_driver.newImageId()
                    firestore_driver.saveImage(new_image_id, values.new_image_base64, new_campsite.UID)
                    new_campsite.setImageId(new_image_id)
                }
                owner.addCampsite(new_campsite)
                firestore_driver.addCampsite(new_campsite)
                firestore_driver.updateOwner(owner)
            }
            nav_controller.popBackStack()
            null
        }
    )
}

/**
 * Stateless UI for the campsite form styled with green pill fields and per-field red error
 * highlighting. Separated from [FirestoreDriver] so UI tests can run with fake data.
 *
 * @param campsite Existing campsite to pre-fill when editing, or null for a blank form.
 * @param is_editing True when editing an existing campsite, false when registering a new one.
 * @param on_back Called when Cancel or Back is tapped.
 * @param on_save Called with validated [CampsiteFormValues]; returns an error string or null on success.
 * @param existing_image The campsite's current photo when editing, or null if none.
 * @param pick_image Opens a photo picker and passes the Base64 JPEG string (or null if invalid).
 * @param on_assign_lottery Optional callback for the "Assign Lottery" button.
 */
// Name: Devesh Darji
// The following function / lines of code were generated / modified by Google Gemini Neon Model.
// Prompt: "How do I style the campsite form with green boxes and add map location, booking period, and red error highlights?" 2026-11-28
// Styled the form to match the mockup, added map lookup and preview, and added red borders for errors.
@Composable
fun campsiteFormContent(
    campsite: Campsite?,
    is_editing: Boolean,
    on_back: () -> Unit,
    on_save: (CampsiteFormValues) -> String?,
    existing_image: ImageBitmap? = null,
    pick_image: ((String?) -> Unit) -> Unit = {},
    on_assign_lottery: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val error_color = MaterialTheme.colorScheme.error

    // Remember form inputs and refill them once the campsite finishes loading.
    var name by remember(campsite?.UID) { mutableStateOf(campsite?.getName() ?: "") }
    var location by remember(campsite?.UID) { mutableStateOf(campsite?.getLocation() ?: "") }
    var description by remember(campsite?.UID) { mutableStateOf(campsite?.getDescription() ?: "") }
    var max_occupancy_text by remember(campsite?.UID) { mutableStateOf(campsite?.getMaxOccupancy()?.toString() ?: "") }
    var price_text by remember(campsite?.UID) { mutableStateOf(campsite?.getPrice()?.toString() ?: "") }
    var waitlist_capacity_text by remember(campsite?.UID) {
        mutableStateOf(campsite?.getWaitlistCapacity()?.toString() ?: "0")
    }
    var latitude_text by remember(campsite?.UID) { mutableStateOf(campsite?.getLatitude()?.toString() ?: "") }
    var longitude_text by remember(campsite?.UID) { mutableStateOf(campsite?.getLongitude()?.toString() ?: "") }
    var map_status by remember { mutableStateOf<String?>(null) }

    val tags = remember(campsite?.UID) {
        mutableStateListOf<String>().apply { addAll(campsite?.tags ?: emptyList()) }
    }
    val booking_period_dates = remember(campsite?.UID) {
        mutableStateListOf<String>().apply { addAll(campsite?.booking_period_dates ?: emptyList()) }
    }
    // Scratch campsite passed to CampsiteBookingPeriodField so dates only save on Confirm.
    val booking_period_holder = remember(campsite?.UID) {
        Campsite(
            UID = campsite?.UID ?: "",
            name = "",
            location = "",
            description = "",
            max_occupancy = 1,
            price = 0f,
            _booking_period_dates = booking_period_dates.toMutableList()
        )
    }

    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
    // Photo (US 02.01.02): a newly picked photo, and whether the existing photo was removed.
    var new_image_base64 by remember(campsite?.UID) { mutableStateOf<String?>(null) }
    var remove_image by remember(campsite?.UID) { mutableStateOf(false) }
    val new_image_preview = remember(new_image_base64) { new_image_base64?.let { base64ToImageBitmap(it) } }
    val image_preview = new_image_preview ?: if (remove_image) null else existing_image

    var new_tag by remember { mutableStateOf("") }
    var save_attempted by remember { mutableStateOf(false) }
    var save_error by remember { mutableStateOf<String?>(null) }

    // Re-check all fields live once the user has tried to submit.
    val errors = if (save_attempted) {
        validateCampsiteFormFields(
            name = name,
            location = location,
            max_occupancy_text = max_occupancy_text,
            price_text = price_text,
            description = description,
            latitude_text = latitude_text,
            longitude_text = longitude_text,
            tags = tags,
            booking_period_dates = booking_period_dates,
            waitlist_capacity_text = waitlist_capacity_text
        )
    } else {
        CampsiteFormErrors()
    }

    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (is_editing && campsite == null) {
            Text("Campsite not found. It may still be loading.")
            return@Column
        }

        // Basic required campsite details.
        // Name: Devesh Darji
        // The following function / lines of code were generated / modified by Google Gemini Neon Model.
        // Prompt: "How do I make a rounded green text box that turns red when there is an error?" 2026-11-28
        // Reusable green text box with a red border and short error text below it.
        formFieldLabel("Campsite Name (*):")
        greenFormTextField(
            value = name,
            on_value_change = { name = it },
            placeholder = "e.g., Pine Ridge",
            field_tag = "campsiteNameInput",
            error = errors.name,
            modifier = Modifier.fillMaxWidth()
        )

        formFieldLabel("Location (*):")
        greenFormTextField(
            value = location,
            on_value_change = { location = it },
            placeholder = "e.g., Jasper National Park, AB",
            field_tag = "campsiteLocationInput",
            error = errors.location,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                formFieldLabel("Max Occupancy (*):")
                greenFormTextField(
                    value = max_occupancy_text,
                    on_value_change = { max_occupancy_text = it },
                    placeholder = "25",
                    keyboard_type = KeyboardType.Number,
                    field_tag = "maxOccupancyInput",
                    error = errors.max_occupancy,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                formFieldLabel("Price / Night (*):")
                greenFormTextField(
                    value = price_text,
                    on_value_change = { price_text = it },
                    placeholder = "40.00",
                    keyboard_type = KeyboardType.Decimal,
                    field_tag = "priceInput",
                    error = errors.price,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        formFieldLabel("Description and Amenities (${description.length}/500) (*):")
        greenFormTextField(
            value = description,
            on_value_change = { if (it.length <= 500) description = it },
            placeholder = "Describe the campsite and its amenities...",
            single_line = false,
            min_lines = 4,
            field_tag = "campsiteDescriptionInput",
            error = errors.description,
            modifier = Modifier.fillMaxWidth()
        )

        // Optional photo (US 02.01.02), drawn by CampsiteImage.kt.
        campsiteImageSection(
            preview = image_preview,
            on_choose = {
                pick_image { picked ->
                    if (picked == null) {
                        save_error = "That photo could not be used. Please try another one."
                    } else {
                        new_image_base64 = picked
                        remove_image = false
                        save_error = null
                    }
                }
            },
            on_remove = {
                new_image_base64 = null
                remove_image = true
            }
        )

        // Required map location section with red border when missing or invalid.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (errors.map_location != null) {
                        Modifier
                            .border(2.dp, error_color, RoundedCornerShape(14.dp))
                            .padding(8.dp)
                    } else {
                        Modifier
                    }
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            formFieldLabel("Map Location (*):")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (location.isBlank()) {
                            map_status = "Enter a Location above first."
                            return@Button
                        }
                        map_status = "Looking up location..."
                        scope.launch {
                            val coords = withContext(Dispatchers.IO) {
                                lookupMapLocation(context, location)
                            }
                            if (coords != null) {
                                latitude_text = "%.5f".format(coords.first)
                                longitude_text = "%.5f".format(coords.second)
                                map_status = "Map pin set for ${location.trim()}."
                            } else {
                                map_status = "Could not find location. Enter coordinates below."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = COLOURS.DARKGREEN.colour,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("findMapLocationButton")
                ) {
                    Text("Find on Map")
                }

                if (latitude_text.isNotBlank() || longitude_text.isNotBlank()) {
                    Button(
                        onClick = {
                            latitude_text = ""
                            longitude_text = ""
                            map_status = "Map location cleared."
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = COLOURS.DARKYELLOW.colour,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Clear")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                greenFormTextField(
                    value = latitude_text,
                    on_value_change = { latitude_text = it; map_status = null },
                    placeholder = "Latitude (e.g. 52.8734)",
                    keyboard_type = KeyboardType.Decimal,
                    field_tag = "campsiteLatitudeInput",
                    show_error_border = errors.map_location != null,
                    modifier = Modifier.weight(1f)
                )
                greenFormTextField(
                    value = longitude_text,
                    on_value_change = { longitude_text = it; map_status = null },
                    placeholder = "Longitude (e.g. -118.0814)",
                    keyboard_type = KeyboardType.Decimal,
                    field_tag = "campsiteLongitudeInput",
                    show_error_border = errors.map_location != null,
                    modifier = Modifier.weight(1f)
                )
            }

            map_status?.let {
                Text(text = it, color = COLOURS.DARKGREEN.colour, fontSize = 13.sp)
            }

            errors.map_location?.let {
                Text(text = it, color = error_color, fontSize = 12.sp, modifier = Modifier.testTag("mapLocationError"))
            }

            // Show a live mini-map preview whenever valid coordinates are entered.
            val preview_lat = latitude_text.trim().toDoubleOrNull()
            val preview_lng = longitude_text.trim().toDoubleOrNull()
            if (preview_lat != null && preview_lng != null && preview_lat in -90.0..90.0 && preview_lng in -180.0..180.0) {
                CampsiteMapView(
                    latitude = preview_lat,
                    longitude = preview_lng,
                    label = name.ifBlank { location }
                )
            }
        }

        // Required tags section with green removable chips.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (errors.tags != null) {
                        Modifier
                            .border(2.dp, error_color, RoundedCornerShape(14.dp))
                            .padding(8.dp)
                    } else {
                        Modifier
                    }
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            formFieldLabel("Tags (*):")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                greenFormTextField(
                    value = new_tag,
                    on_value_change = { new_tag = it },
                    placeholder = "Add a tag (e.g., Stargazing)",
                    field_tag = "tagInput",
                    show_error_border = errors.tags != null,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val tag = new_tag.trim().removePrefix("#")
                        if (tag.isNotEmpty() && !tags.contains(tag)) tags.add(tag)
                        new_tag = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = COLOURS.DARKGREEN.colour,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("addTagButton")
                ) {
                    Text("Add")
                }
            }
            if (tags.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tags.forEach { tag ->
                        AssistChip(
                            onClick = { tags.remove(tag) },
                            label = { Text("#$tag", color = Color.White) },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove $tag",
                                    tint = Color.White
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = COLOURS.GREEN.colour
                            ),
                            border = null,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.testTag("tagChip_$tag")
                        )
                    }
                }
            }
            errors.tags?.let {
                Text(text = it, color = error_color, fontSize = 12.sp, modifier = Modifier.testTag("tagsError"))
            }
        }

        // Quick link to manage or assign lotteries.
        if (on_assign_lottery != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                formFieldLabel("Lottery:")
                Button(
                    onClick = on_assign_lottery,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = COLOURS.DARKGREEN.colour,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("assignLotteryButton")
                ) {
                    Text("Assign Lottery")
                }
            }
        }

        // Required booking period section with red border when missing.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (errors.booking_period != null) {
                        Modifier
                            .border(2.dp, error_color, RoundedCornerShape(14.dp))
                            .padding(8.dp)
                    } else {
                        Modifier
                    }
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CampsiteBookingPeriodField(
                campsite = booking_period_holder,
                onCampsiteChanged = { updated ->
                    booking_period_dates.clear()
                    booking_period_dates.addAll(updated.booking_period_dates)
                }
            )
            if (booking_period_dates.isNotEmpty()) {
                val sorted = booking_period_dates.sorted()
                Text(
                    text = "\uD83D\uDCC6 ${sorted.first()} to ${sorted.last()}",
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(COLOURS.GREEN.colour)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
            errors.booking_period?.let {
                Text(text = it, color = error_color, fontSize = 12.sp, modifier = Modifier.testTag("bookingPeriodError"))
            }
        }

        // Optional waitlist capacity (US 02.04.07 — no required asterisk).
        formFieldLabel("Waitlist Capacity (optional, 0 = no limit):")
        greenFormTextField(
            value = waitlist_capacity_text,
            on_value_change = { waitlist_capacity_text = it },
            placeholder = "0",
            keyboard_type = KeyboardType.Number,
            field_tag = "formWaitlistCapacityInput",
            error = errors.waitlist_capacity,
            modifier = Modifier.fillMaxWidth()
        )

        // Show summary message if photo selection, validation, or saving failed.
        val banner_error = save_error ?: if (save_attempted && errors.has_errors) {
            "Please fix the highlighted fields."
        } else {
            null
        }
        banner_error?.let {
            Text(
                text = it,
                color = error_color,
                modifier = Modifier.testTag("formErrorText")
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Confirm (Register / Save changes) and Cancel buttons.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    save_attempted = true
                    save_error = null
                    val check = validateCampsiteFormFields(
                        name = name,
                        location = location,
                        max_occupancy_text = max_occupancy_text,
                        price_text = price_text,
                        description = description,
                        latitude_text = latitude_text,
                        longitude_text = longitude_text,
                        tags = tags,
                        booking_period_dates = booking_period_dates,
                        waitlist_capacity_text = waitlist_capacity_text
                    )
                    if (check.has_errors) return@Button

                    save_error = on_save(
                        CampsiteFormValues(
                            name = name.trim(),
                            location = location.trim(),
                            description = description.trim(),
                            max_occupancy = max_occupancy_text.trim().toInt(),
                            price = price_text.trim().toFloat(),
                            tags = tags.toList(),
                            booking_period_dates = booking_period_dates.toList(),
                            waitlist_capacity = waitlist_capacity_text.trim().toIntOrNull() ?: 0,
                            latitude = latitude_text.trim().toDoubleOrNull(),
                            longitude = longitude_text.trim().toDoubleOrNull(),
                            new_image_base64 = new_image_base64,
                            remove_image = remove_image
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = COLOURS.DARKGREEN.colour,
                    contentColor = Color.White
                ),
                modifier = Modifier.weight(1f).testTag("saveCampsiteButton")
            ) {
                Text(if (is_editing) "Save changes" else "Register")
            }

            Button(
                onClick = on_back,
                colors = ButtonDefaults.buttonColors(
                    containerColor = COLOURS.DARKGREEN.colour,
                    contentColor = Color.White
                ),
                modifier = Modifier.weight(1f).testTag("cancelCampsiteButton")
            ) {
                Text("Cancel")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/**
 * Bold section label used above fields in the campsite form.
 * @param text Label text to display.
 */
@Composable
private fun formFieldLabel(text: String) {
    Text(
        text = text,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = Color.Black
    )
}

/**
 * Rounded green text field matching the app's campsite form theme, with a red border and
 * brief error text underneath whenever [error] is non-null.
 *
 * @param value Current text value.
 * @param on_value_change Called when the text changes.
 * @param placeholder Hint text shown when empty.
 * @param field_tag Test tag placed directly on the editable TextField.
 * @param single_line True for single-line pill inputs, false for multiline boxes.
 * @param min_lines Minimum visible lines for multiline inputs.
 * @param keyboard_type Keyboard type for numbers or text.
 * @param error Brief error message to show under the field, or null if valid.
 * @param show_error_border Forces the red border when an outer section shows the message.
 * @param modifier Layout modifier applied to the wrapper column.
 */
@Composable
private fun greenFormTextField(
    value: String,
    on_value_change: (String) -> Unit,
    placeholder: String,
    field_tag: String,
    single_line: Boolean = true,
    min_lines: Int = 1,
    keyboard_type: KeyboardType = KeyboardType.Text,
    error: String? = null,
    show_error_border: Boolean = false,
    modifier: Modifier = Modifier
) {
    val error_color = MaterialTheme.colorScheme.error
    val has_error = error != null || show_error_border

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextField(
            value = value,
            onValueChange = on_value_change,
            placeholder = { Text(placeholder, color = Color.White.copy(alpha = 0.75f)) },
            singleLine = single_line,
            minLines = min_lines,
            isError = has_error,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard_type),
            shape = RoundedCornerShape(20.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = COLOURS.GREEN.colour,
                unfocusedContainerColor = COLOURS.GREEN.colour,
                errorContainerColor = COLOURS.GREEN.colour,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                errorTextColor = Color.White,
                cursorColor = Color.White,
                errorCursorColor = Color.White,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (has_error) {
                        Modifier.border(2.dp, error_color, RoundedCornerShape(20.dp))
                    } else {
                        Modifier
                    }
                )
                .testTag(field_tag)
        )

        if (error != null) {
            Text(
                text = error,
                color = error_color,
                fontSize = 12.sp
            )
        }
    }
}
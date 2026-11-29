/**
 * File: CampsiteDetailsScreen.kt
 * Purpose: Displays full details for a campsite styled to match CampsiteFormScreen,
 * including summary info, optional campsite photo (CampsiteImage.kt), tags, map location
 * preview, active lottery info, waitlist join/leave controls, ratings and reviews (with
 * admin moderation), owner/admin management tools (booked dates, waitlist entrants, booking
 * period, capacity, and waitlist messaging), and the campsite QR code.
 *
 * Design Pattern: Uses unidirectional data flow and stateless UI separation
 * (`campsiteDetailsScreen` connects to [FirestoreDriver], while `campsiteDetailsContent`
 * renders pure UI state so Compose tests can run with fake data).
 *
 * User Stories Addressed:
 * - US 01.01.04, US 01.01.05: View campsite summary and full details.
 * - US 01.01.06, US 01.02.01, US 01.02.02: View active lotteries and join/leave the waiting list.
 * - US 01.13.01, US 01.13.02: View ratings/reviews and navigate to rate a completed stay.
 * - US 02.01.02, US 02.01.03, US 02.01.04: Display optional photo and view/edit campsite details.
 * - US 02.02.01: Display the campsite's generated QR code for its owner.
 * - US 02.04.04, US 02.04.07: Set booking period and optional waitlist capacity.
 * - US 02.06.01: View currently booked dates for the campsite.
 * - US 02.09.01: View the list of entrants on the campsite waiting list.
 * - US 02.10.01: Send notifications to entrants on the waiting list.
 * - US 03.01.01, US 03.09.01, US 03.10.01: Admin deletion of campsites, ratings, and reviews.
 * - Feature 7 (Geolocation Support): View the campsite's location text and map preview.
 *
 * Outstanding Issues:
 * - None.
 */
// Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Build owner campsite screens for US 02.01.01-02.01.04 and US 02.03.01", 2026-11-05

package com.example.sakuraevents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlin.math.roundToInt

/**
 * The campsite details page connected to [FirestoreDriver]. Computes role permissions,
 * loads the campsite photo if present, finds active lotteries and reservations for this
 * campsite, and passes everything to [campsiteDetailsContent].
 *
 * @param nav_controller The app's [NavController] for moving between screens.
 * @param firestore_driver The [FirestoreDriver] holding loaded campsites, lotteries, and reservations.
 * @param campsite_uid The UID of the campsite to display.
 * @param inner_padding Scaffold padding passed from [mainNavigator].
 */
@Composable
fun campsiteDetailsScreen(
    nav_controller: NavController,
    firestore_driver: FirestoreDriver,
    campsite_uid: String,
    inner_padding: PaddingValues
) {
    // Name: Devesh Darji
    // The following function / lines of code were generated / modified by Google Gemini Neon Model.
    // Prompt: "How do I gate Edit, Delete, and Waitlist controls on CampsiteDetailsScreen by user role so owners edit their own sites, admins manage all sites, and entrants join waitlists?" 2026-11-22
    // Computed role-based permissions using has_owner_access, has_admin_access, and has_entrant_access, restricting Delete to admins only.
    val current_user = firestore_driver.current_user
    val is_owner_of_site = current_user?.has_owner_access == true &&
            firestore_driver.getOwnedCampsites(current_user.UID).any { it.UID == campsite_uid }
    val can_manage = is_owner_of_site || current_user?.has_admin_access == true
    val campsite = firestore_driver.campsites[campsite_uid]

    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
    // Fetch the campsite's photo, if it has one (US 02.01.02).
    val image_id = campsite?.getImageId() ?: ""
    LaunchedEffect(image_id) { firestore_driver.loadImage(image_id) }

    // Name: Devesh Darji
    // The following function / lines of code were generated / modified by Google Gemini Neon Model.
    // Prompt: "How do I load active lotteries, booked dates, and rating options on CampsiteDetailsScreen?" 2026-11-28
    // Finds active lotteries, booked reservations, and completed stays so the details screen can show them.
    // Find lotteries that include this campsite (US 01.01.06).
    val active_lotteries = firestore_driver.lotteries.values.filter { lottery ->
        lottery.campsites_list.any { it.UID == campsite_uid }
    }

    // Find active booked reservations for this campsite (US 02.06.01).
    val booked_reservations = firestore_driver.reservations.values.filter { reservation ->
        reservation.getCampsite().UID == campsite_uid && reservation.getState() == "ACTIVE"
    }

    // Check if the signed-in entrant can rate this campsite from a completed stay (US 01.13.01).
    val already_rated = current_user != null &&
            campsite?.ratings?.any { it.first.UID == current_user.UID } == true
    val completed_reservation_uid = if (current_user?.has_entrant_access == true && !already_rated) {
        firestore_driver.reservations.values.firstOrNull { reservation ->
            reservation.getCampsite().UID == campsite_uid &&
                    reservation.getEntrant().UID == current_user.UID &&
                    reservation.getState() == "COMPLETE"
        }?.UID
    } else {
        null
    }
    // Check if the signed-in entrant has a pending win for this campsite.
    val has_pending_win = current_user != null && firestore_driver.lotteryOffers.values.any { offer ->
        offer["entrant"] == current_user.UID &&
                offer["status"] == "PENDING" &&
                (offer["campsites"] as? List<*>)?.any { it.toString() == campsite_uid } == true
    }

    // Name: Devesh Darji
    // The following function / lines of code were generated / modified by Google Gemini Neon Model.
    // Prompt: "How do I add role-gated Edit, Delete, and Waitlist parameters to campsiteDetailsContent without breaking existing tests?" 2026-11-22
    // Added optional show_edit, show_delete, on_delete, entrant, and on_waitlist_changed parameters with default values.
    campsiteDetailsContent(
        campsite = campsite,
        on_back = { nav_controller.popBackStack() },
        on_edit = { nav_controller.navigate("CampsiteForm?uid=$campsite_uid") },
        on_campsite_changed = { updated -> firestore_driver.updateCampsite(updated) },
        show_edit = can_manage,
        show_delete = current_user?.has_admin_access == true,
        on_delete = { site ->
            firestore_driver.deleteCampsite(site)
            nav_controller.popBackStack()
        },
        entrant = if (current_user?.has_entrant_access == true) current_user else null,
        on_waitlist_changed = { firestore_driver.updateCampsite(it) },
        // Written with help from Anthropic, Claude, "Owner waitlist messages and capacity on campsite details", 2026-11-25
        // Owners/admins managing this campsite can set the waitlist capacity and message the waitlist.
        sender = if (can_manage) current_user else null,
        on_send_notification = { firestore_driver.addNotification(it) },
        // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Show campsite QR code image with zxing for US 02.02.01", 2026-11-26
        // Only the owner of this campsite sees its QR code (US 02.02.01).
        show_qr_code = is_owner_of_site,
        image = firestore_driver.images[image_id],
        inner_padding = inner_padding,
        active_lotteries = active_lotteries,
        booked_reservations = booked_reservations,
        completed_reservation_uid = completed_reservation_uid,
        on_rate_campsite = { res_uid -> nav_controller.navigate("Rating/$res_uid") },
        on_remove_rating = { entrant_uid ->
            if (campsite != null) {
                campsite.removeRating(entrant_uid)
                firestore_driver.updateCampsite(campsite)
            }
        },
        on_remove_review = { entrant_uid ->
            if (campsite != null) {
                campsite.removeReview(entrant_uid)
                firestore_driver.updateCampsite(campsite)
            }
        },
        has_pending_win = has_pending_win,
        on_open_lotteries_won = { nav_controller.navigate("LotteriesWon") }
    )
}

/**
 * Stateless campsite details UI styled to match CampsiteFormScreen. Separated from
 * [FirestoreDriver] so UI tests can run with fake data.
 *
 * @param campsite The [Campsite] to display, or null if still loading.
 * @param on_back Callback for navigating back.
 * @param on_edit Callback for opening the campsite edit form.
 * @param on_campsite_changed Callback invoked when booking period, capacity, or waitlist changes.
 * @param show_edit True when the user can edit this campsite (owner or admin).
 * @param show_delete True when the user has admin deletion/moderation privileges.
 * @param on_delete Callback invoked when an admin deletes this campsite.
 * @param entrant Signed-in entrant (or admin) allowed to join the lottery, or null.
 * @param on_waitlist_changed Legacy callback kept for backwards compatibility with tests.
 * @param sender Campsite owner or admin allowed to message the waitlist, or null.
 * @param on_send_notification Callback invoked when sending a waitlist notification.
 * @param show_qr_code True to show the campsite's QR code image (US 02.02.01).
 * @param image The campsite's photo (US 02.01.02), or null if none or not loaded yet.
 * @param inner_padding Scaffold padding from the parent layout.
 * @param active_lotteries Lotteries that include this campsite (US 01.01.06).
 * @param booked_reservations Active reservations showing booked dates (US 02.06.01).
 * @param completed_reservation_uid Completed reservation UID if the entrant can rate this stay.
 * @param on_rate_campsite Callback to open the RatingScreen for a completed reservation.
 * @param on_remove_rating Admin callback to remove an entrant's rating (US 03.09.01).
 * @param on_remove_review Admin callback to remove an entrant's written review (US 03.10.01).
 */
@Composable
fun campsiteDetailsContent(
    campsite: Campsite?,
    on_back: () -> Unit,
    on_edit: () -> Unit,
    on_campsite_changed: (Campsite) -> Unit = {},
    show_edit: Boolean = true,
    show_delete: Boolean = false,
    on_delete: (Campsite) -> Unit = {},
    entrant: Entrant? = null,
    on_waitlist_changed: (Campsite) -> Unit = {},
    sender: CampsiteOwner? = null,
    on_send_notification: (Notification) -> Unit = {},
    show_qr_code: Boolean = false,
    image: ImageBitmap? = null,
    inner_padding: PaddingValues,
    active_lotteries: List<Lottery> = emptyList(),
    booked_reservations: List<Reservation> = emptyList(),
    completed_reservation_uid: String? = null,
    on_rate_campsite: (String) -> Unit = {},
    on_remove_rating: (String) -> Unit = {},
    on_remove_review: (String) -> Unit = {},
    has_pending_win: Boolean = false,
    on_open_lotteries_won: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (campsite == null) {
            Text("Campsite not found. It may still be loading.")
            return@Column
        }

        // Format booking period, average rating, and waitlist status for display.
        val booking_period_text = if (campsite.booking_period_dates.isNotEmpty()) {
            val sorted = campsite.booking_period_dates.sorted()
            if (sorted.first() == sorted.last()) sorted.first() else "${sorted.first()} to ${sorted.last()}"
        } else {
            "No dates set"
        }
        val avg_rating_num = campsite.getAvgRating().toFloatOrNull() ?: 0f
        val rating_count = campsite.ratings.size
        val rating_summary = if (rating_count > 0) {
            "%.1f (%d %s)".format(avg_rating_num, rating_count, if (rating_count == 1) "rating" else "ratings")
        } else {
            "No ratings yet"
        }
        val waitlist_cap = campsite.getWaitlistCapacity()
        val waitlist_summary = if (waitlist_cap == 0) {
            "${campsite.waiting_list.size} on waitlist (no limit)"
        } else {
            "${campsite.waiting_list.size} / $waitlist_cap on waitlist"
        }

        // 1. Main green summary card matching CampsiteFormScreen's rounded green theme.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = COLOURS.GREEN.colour)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = campsite.getName(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                    color = Color.White,
                    modifier = Modifier.testTag("detailsCampsiteName")
                )

                // Campsite photo (or placeholder) on the left, key summary facts on the right.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
                    // Campsite photo (US 02.01.02), drawn by CampsiteImage.kt when present.
                    if (image != null) {
                        campsitePhoto(
                            image = image,
                            description = "Photo of ${campsite.getName()}",
                            modifier = Modifier
                                .size(width = 128.dp, height = 104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("campsiteImage")
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(width = 128.dp, height = 104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(COLOURS.DARKGREEN.colour),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Landscape,
                                contentDescription = "Campsite photo placeholder",
                                tint = Color.White,
                                modifier = Modifier.size(54.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("\uD83C\uDF0E ${campsite.getLocation()}", color = Color.White, fontSize = 15.sp)
                        Text("\uD83D\uDCC6 $booking_period_text", color = Color.White, fontSize = 14.sp)
                        Text("\uD83D\uDC64 ${campsite.getMaxOccupancy()} Max Occupancy", color = Color.White, fontSize = 14.sp)
                        Text("\u2B50 $rating_summary", color = Color.White, fontSize = 14.sp, modifier = Modifier.testTag("detailsRatingSummary"))
                    }
                }

                // Price and waitlist pills.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    detailsPillBadge("Price: $%.2f / night".format(campsite.getPrice()))
                    detailsPillBadge(waitlist_summary)
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.35f))

                // Description and amenities.
                Text(
                    text = "Description & Amenities",
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                    color = Color.White,
                    fontSize = 15.sp
                )
                Text(
                    text = campsite.getDescription().ifBlank { "No description provided." },
                    color = Color.White,
                    fontStyle = FontStyle.Italic,
                    fontSize = 15.sp
                )

                // Hashtag chips matching CampsiteFormScreen.
                Text(
                    text = "Tags",
                    fontWeight = FontWeight.Bold,
                    textDecoration = TextDecoration.Underline,
                    color = Color.White,
                    fontSize = 15.sp
                )
                if (campsite.tags.isEmpty()) {
                    Text("None", color = Color.White, fontSize = 14.sp)
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        campsite.tags.forEach { tag ->
                            val label = if (tag.startsWith("#")) tag else "#$tag"
                            detailsPillBadge(label)
                        }
                    }
                }
            }
        }
        // Name: Devesh Darji
        // The following function / lines of code were generated / modified by Google Gemini Neon Model.
        // Prompt: "How do I make small reusable helpers for labels, pill badges, and star ratings?" 2026-11-28
        // Small UI helpers for section titles, green badges, and five-star rating rows.
        // 2. Map Location section (Feature 7 / US 02.01.02).
        detailsSectionLabel("Map Location:")
        Text(
            text = if (campsite.hasMapLocation()) {
                "\uD83D\uDCCD ${campsite.getLocation()}"
            } else {
                "\uD83D\uDCCD ${campsite.getLocation()} (map pin not set)"
            },
            color = Color.White,
            fontSize = 15.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(COLOURS.GREEN.colour)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
        if (campsite.hasMapLocation()) {
            CampsiteMapView(
                latitude = campsite.getLatitude()!!,
                longitude = campsite.getLongitude()!!,
                label = campsite.getName()
            )
        }

        // 3. Active Lottery & Entrant Waitlist controls (US 01.01.06, US 01.02.01, US 01.02.02).
        if (entrant != null || active_lotteries.isNotEmpty()) {
            detailsSectionLabel("Lottery & Waiting List:")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = COLOURS.DARKYELLOW.colour)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (active_lotteries.isEmpty()) {
                        Text("No active lottery scheduled yet.", fontSize = 14.sp)
                    } else {
                        active_lotteries.forEach { lottery ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(COLOURS.GREEN.colour)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Active Lottery",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Registration: ${lottery.getStartTime()} to ${lottery.getEndTime()}",
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Winners drawn: ${lottery.getCapacity()}",
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    if (entrant != null) {
                        JoinLotterySection(
                            campsite = campsite,
                            entrant = entrant,
                            onCampsiteChanged = on_campsite_changed,
                            active_lotteries = active_lotteries
                        )
                    }

                    if (has_pending_win) {
                        Button(
                            onClick = on_open_lotteries_won,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = COLOURS.DARKGREEN.colour,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("detailsOpenLotteriesWonButton")
                        ) {
                            Text("You Won! Reserve Dates or Decline")
                        }
                    }
                }
            }
        }

        // 4. Ratings & Reviews section (US 01.13.01, US 01.13.02, US 03.09.01, US 03.10.01).
        detailsSectionLabel("Ratings & Reviews:")
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ratingsReviewsSection"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = COLOURS.DARKYELLOW.colour)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Overall star rating bar.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        starRow(score = avg_rating_num)
                        Text(
                            text = if (rating_count > 0) "%.1f / 5.0".format(avg_rating_num) else "0.0 / 5.0",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Text(
                        text = "$rating_count ${if (rating_count == 1) "rating" else "ratings"}",
                        fontSize = 13.sp
                    )
                }

                // Let entrants with a completed reservation jump straight to RatingScreen.
                if (completed_reservation_uid != null) {
                    Button(
                        onClick = { on_rate_campsite(completed_reservation_uid) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = COLOURS.DARKGREEN.colour,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("detailsRateCampsiteButton")
                    ) {
                        Text("Rate & Review Campsite")
                    }
                }

                if (campsite.ratings.isEmpty() && campsite.reviews.isEmpty()) {
                    Text("No ratings or reviews yet.", fontSize = 14.sp)
                } else {
                    campsite.ratings.forEach { (reviewer, score) ->
                        val review_text = campsite.reviews[reviewer.UID].orEmpty()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(COLOURS.GREEN.colour)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = reviewer.getName().ifBlank { "Entrant" },
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 15.sp
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    starRow(score = score, star_size = 16)
                                    Text(
                                        text = "%.1f".format(score),
                                        color = Color.White,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            if (review_text.isNotBlank()) {
                                Text(
                                    text = review_text,
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                            }

                            // Admin controls to remove policy-violating ratings or reviews.
                            if (show_delete) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Button(
                                        onClick = { on_remove_rating(reviewer.UID) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.Red,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.testTag("removeRatingButton_${reviewer.UID}")
                                    ) {
                                        Text("Remove Rating", fontSize = 12.sp)
                                    }
                                    if (review_text.isNotBlank()) {
                                        Button(
                                            onClick = { on_remove_review(reviewer.UID) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.Red,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier.testTag("removeReviewButton_${reviewer.UID}")
                                        ) {
                                            Text("Remove Review", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Owner & Admin Management section (US 02.01.03, 02.04.04, 02.04.07, 02.06.01, 02.09.01, 02.10.01, 03.01.01).
        if (show_edit || show_delete || sender != null) {
            detailsSectionLabel("Overview:")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = COLOURS.DARKYELLOW.colour)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Name: Devesh Darji
                    // The following function / lines of code were generated / modified by Google Gemini Neon Model.
                    // Prompt: "How do I display Edit/Delete buttons and the entrant WaitlistButton together when a user has multiple roles?" 2026-11-22
                    // Conditionally rendered the Edit and Delete buttons in a Row based on role permissions.
                    if (show_edit || show_delete) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (show_edit) {
                                Button(
                                    onClick = on_edit,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = COLOURS.DARKGREEN.colour,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("editCampsiteButton")
                                ) {
                                    Text("Edit Campsite")
                                }
                            }
                            if (show_delete) {
                                standardButton(
                                    clicked = { on_delete(campsite) },
                                    test_tag = "deleteCampsiteButton",
                                    button_text = "Delete",
                                    button_colour = BUTTON_COLOURS.RED
                                )
                            }
                        }
                    }

                    // Currently booked dates from active reservations (US 02.06.01).
                    if (show_edit) {
                        HorizontalDivider()
                        Text("Currently Booked Dates", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (booked_reservations.isEmpty()) {
                            Text("No dates booked yet.", fontSize = 14.sp)
                        } else {
                            booked_reservations.forEach { res ->
                                Text(
                                    text = "\uD83D\uDCC6 ${res.getBeginningDate()} to ${res.getEndDate()} (${res.getGuestCount()} guests — ${res.getEntrant().getName().ifBlank { "Entrant" }})",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(COLOURS.GREEN.colour)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Waitlist entrants list (US 02.09.01).
                        HorizontalDivider()
                        Text(
                            text = "Waitlist Entrants (${campsite.waiting_list.size})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            modifier = Modifier.testTag("waitlistEntrantsHeader")
                        )
                        if (campsite.waiting_list.isEmpty()) {
                            Text("No entrants on the waitlist yet.", fontSize = 14.sp)
                        } else {
                            campsite.waiting_list.forEach { waiting_entrant ->
                                val display_name = waiting_entrant.getName().ifBlank { "Unnamed Entrant" }
                                val display_email = waiting_entrant.getEmail().ifBlank { "No email" }
                                Text(
                                    text = "\uD83D\uDC64 $display_name ($display_email)",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(COLOURS.GREEN.colour)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // Booking period (US 02.04.04) and waitlist capacity (US 02.04.07).
                        HorizontalDivider()
                        CampsiteBookingPeriodField(
                            campsite = campsite,
                            onCampsiteChanged = on_campsite_changed
                        )
                        WaitlistCapacityField(
                            campsite = campsite,
                            onCapacityChanged = on_campsite_changed
                        )
                    }

                    // Message the waitlist (US 02.10.01).
                    if (sender != null) {
                        HorizontalDivider()
                        SendWaitlistNotificationSection(
                            campsite = campsite,
                            sender = sender,
                            on_send = on_send_notification
                        )
                    }
                }
            }
        }

        // 6. Campsite QR code (US 02.02.01), shown to the campsite's owner.
        // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Show campsite QR code image with zxing for US 02.02.01", 2026-11-26
        if (show_qr_code) {
            CampsiteQrCodeSection(campsite = campsite)
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

/**
 * Bold section label matching the label style in CampsiteFormScreen.
 *
 * @param text The section heading to show.
 */
@Composable
private fun detailsSectionLabel(text: String) {
    Text(
        text = text,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = Color.Black
    )
}

/**
 * Small rounded dark-green pill badge used for price, waitlist count, and hashtag tags.
 *
 * @param text The badge text to display.
 */
@Composable
private fun detailsPillBadge(text: String) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(COLOURS.DARKGREEN.colour)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

/**
 * Draws five filled or empty star characters for a numeric score between 0 and 5.
 *
 * @param score Rating score out of 5.
 * @param star_size Font size of each star in sp.
 */
@Composable
private fun starRow(score: Float, star_size: Int = 20) {
    val filled = score.roundToInt().coerceIn(0, 5)
    Row {
        for (i in 1..5) {
            Text(
                text = if (i <= filled) "★" else "☆",
                color = if (i <= filled) Color(0xFFFF8C00) else Color.DarkGray,
                fontSize = star_size.sp
            )
        }
    }
}

/**
 * Shows a bold label with its value underneath, kept for backwards compatibility with tests.
 *
 * @param label The name of the detail, e.g. "Location".
 * @param value The detail's value.
 */
@Composable
fun detailRow(label: String, value: String) {
    Column {
        Text(text = label, fontWeight = FontWeight.Bold)
        Text(text = value)
    }
}
/**
 * Purpose: Displays an entrant's Active and Past reservations in two tabs, allowing
 * cancellation of active bookings and rating of completed stays.
 *
 * User Stories Addressed:
 * - US 01.06.01: View a list of active reservations.
 * - US 01.06.02: View a list of past reservations.
 * - US 01.07.01: Cancel an active campsite reservation.
 * - US 01.13.01: Navigate to rate a completed campsite stay.
 */
// Name: Devesh Darji
// The following file / lines of code were generated / modified by Google Gemini Neon Model.
// Prompt: "How do I build ReservationsScreen with Active and Past tabs so entrants can view, cancel, and rate their campsite reservations?" 2026-11-29
// Displays an entrant's active and past reservations in two tabs with cancel and rate buttons.
package com.example.sakuraevents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

/**
 * Shows the signed-in entrant's Active and Past reservations (US 01.06.01, US 01.06.02).
 *
 * @param nav_controller Used to open campsite details or the rating screen.
 * @param firestore_driver Supplies loaded reservations and handles cancellations.
 * @param inner_padding Scaffold padding from [mainNavigator].
 */
@Composable
fun reservationsScreen(
    nav_controller: NavController,
    firestore_driver: FirestoreDriver,
    inner_padding: PaddingValues
) {
    val user = firestore_driver.current_user
    if (user == null || !user.has_entrant_access) {
        Text("Entrant access required", modifier = Modifier.padding(inner_padding).padding(16.dp))
        return
    }

    reservationsContent(
        nav_controller = nav_controller,
        user = user,
        reservations = firestore_driver.reservations.values.toList(),
        on_cancel = { res, on_done ->
            firestore_driver.cancelReservation(res)
                .addOnSuccessListener { on_done(true) }
                .addOnFailureListener { on_done(false) }
        },
        inner_padding = inner_padding
    )
}

// Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Add tests for screens with no tests", 2026-11-30
// Split out of reservationsScreen so tests can pass in fake reservations instead of Firestore.
/**
 * The Active/Past tabs and reservation cards.
 *
 * @param user The signed-in entrant.
 * @param reservations All loaded reservations; only the user's are shown.
 * @param on_cancel Cancels a reservation, then calls on_done with true if it worked.
 */
@Composable
fun reservationsContent(
    nav_controller: NavController,
    user: Admin,
    reservations: List<Reservation>,
    on_cancel: (Reservation, (Boolean) -> Unit) -> Unit,
    inner_padding: PaddingValues
) {
    var selected_tab by remember { mutableIntStateOf(0) }
    var reservation_to_cancel by remember { mutableStateOf<Reservation?>(null) }
    var status_message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val today = todayIsoDate()
    val my_reservations = reservations
        .filter { it.getEntrant().UID == user.UID }
        .sortedByDescending { it.getBeginningDate() }

    // Active: confirmed upcoming/current stays. Past: completed, cancelled, or ended stays.
    val active_list = my_reservations.filter {
        (it.getState() == "ACTIVE" || it.getState() == "NEW") && it.getEndDate() >= today
    }
    val past_list = my_reservations.filter { it !in active_list }
    val shown_list = if (selected_tab == 0) active_list else past_list

    Column(modifier = Modifier.padding(inner_padding).fillMaxSize()) {
        TabRow(selectedTabIndex = selected_tab, containerColor = COLOURS.DARKYELLOW.colour) {
            Tab(
                selected = selected_tab == 0,
                onClick = { selected_tab = 0 },
                text = { Text("Active (${active_list.size})") },
                modifier = Modifier.testTag("active_reservations_tab")
            )
            Tab(
                selected = selected_tab == 1,
                onClick = { selected_tab = 1 },
                text = { Text("Past (${past_list.size})") },
                modifier = Modifier.testTag("past_reservations_tab")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (status_message.isNotEmpty()) {
                item { Text(status_message, color = COLOURS.DARKGREEN.colour, fontWeight = FontWeight.Bold) }
            }
            if (shown_list.isEmpty()) {
                item {
                    Text(if (selected_tab == 0) "No active reservations." else "No past reservations.")
                }
            }

            items(shown_list, key = { it.UID }) { reservation ->
                val campsite = reservation.getCampsite()
                val already_rated = campsite.ratings.any { it.first.UID == user.UID }

                Card(
                    modifier = Modifier.fillMaxWidth().testTag("reservationCard_${reservation.UID}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = COLOURS.GREEN.colour)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = campsite.getName(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textDecoration = TextDecoration.Underline,
                            color = Color.White,
                            modifier = Modifier.clickable {
                                nav_controller.navigate("CampsiteDetailScreen/${campsite.UID}")
                            }
                        )
                        Text("Location: ${campsite.getLocation()}", color = Color.White)
                        Text("Dates: ${reservation.getBeginningDate()} to ${reservation.getEndDate()}", color = Color.White)
                        Text("Guests: ${reservation.getGuestCount()}", color = Color.White)
                        Text("Status: ${reservation.getState()}", color = Color.White, fontWeight = FontWeight.SemiBold)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Active stays can be cancelled (US 01.07.01).
                            if (selected_tab == 0) {
                                Button(
                                    onClick = { reservation_to_cancel = reservation },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.Red,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("cancelReservationButton_${reservation.UID}")
                                ) {
                                    Text("Cancel Reservation")
                                }
                            }
                            // Completed past stays can be rated once (US 01.13.01).
                            if (reservation.getState() == "COMPLETE" && !already_rated) {
                                Button(
                                    onClick = { nav_controller.navigate("Rating/${reservation.UID}") },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = COLOURS.DARKGREEN.colour,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("ratePastReservationButton_${reservation.UID}")
                                ) {
                                    Text("Rate Campsite")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirm before cancelling an active reservation.
    reservation_to_cancel?.let { res ->
        AlertDialog(
            onDismissRequest = { if (!busy) reservation_to_cancel = null },
            title = { Text("Cancel Reservation?") },
            text = { Text("Cancel your stay at ${res.getCampsite().getName()} (${res.getBeginningDate()} to ${res.getEndDate()})?") },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        on_cancel(res) { worked ->
                            status_message = if (worked) "Reservation cancelled." else "Could not cancel reservation."
                            reservation_to_cancel = null
                            busy = false
                        }
                    }
                ) { Text("Cancel Booking", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { reservation_to_cancel = null }) { Text("Keep") }
            }
        )
    }
}
/**
 * File: LotteriesWonScreen.kt
 * Purpose: Shows pending won lottery offers for the signed-in entrant. Winners can choose
 * a campsite (for multi-campsite lotteries), reserve available dates strictly inside the
 * owner's booking period, or decline the offer.
 *
 * User Stories Addressed:
 * - US 01.04.01: See available dates to reserve after winning a lottery.
 * - US 01.04.02: Choose a campsite and dates when winning a multi-campsite lottery.
 * - US 01.04.03: Decline a won lottery offer.
 * - US 01.05.01: Confirm a campsite reservation.
 */
// Name: Devesh Darji
// The following file / lines of code were generated / modified by Google Gemini Neon Model.
// Prompt: "How do I let lottery winners pick a campsite and reserve only available dates inside the owner's booking period or decline the offer in LotteriesWonScreen?" 2026-11-29
// Lets winning entrants pick a campsite, select unbooked dates strictly within the owner's booking period, confirm a reservation, or decline the offer.
package com.example.sakuraevents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.TimeZone

/**
 * Expands an inclusive "yyyy-MM-dd" date range into a list of individual date strings.
 *
 * @param start_date Start date in "yyyy-MM-dd" format.
 * @param end_date End date in "yyyy-MM-dd" format.
 * @return Every date from [start_date] to [end_date] inclusive, or empty if invalid.
 */
fun expandIsoDateRange(start_date: String, end_date: String): List<String> {
    val start = parseLotteryDate(start_date) ?: return emptyList()
    val end = parseLotteryDate(end_date) ?: return emptyList()
    if (end.before(start)) return emptyList()

    val result = mutableListOf<String>()
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = start }
    while (!cal.time.after(end)) {
        result.add(formatLotteryDate(cal.timeInMillis))
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return result
}

/**
 * Returns the sorted owner-set booking period dates for [campsite] that are not already
 * taken by an ACTIVE reservation (US 01.04.01).
 *
 * @param campsite The campsite to check availability for.
 * @param reservations All loaded reservations.
 * @return Available date strings ("yyyy-MM-dd") in ascending order.
 */
fun getAvailableBookingDates(
    campsite: Campsite,
    reservations: Collection<Reservation>
): List<String> {
    val booked = mutableSetOf<String>()
    reservations
        .filter { it.getCampsite().UID == campsite.UID && it.getState() == "ACTIVE" }
        .forEach { res ->
            booked.addAll(expandIsoDateRange(res.getBeginningDate(), res.getEndDate()))
        }
    return campsite.booking_period_dates.filter { it !in booked }.sorted()
}

/**
 * Displays pending won lottery offers for the signed-in entrant so they can reserve
 * available dates within the owner's booking period or decline the offer.
 *
 * @param firestoreDriver Loads and updates lottery offers and reservations in Firestore.
 * @param innerPadding Scaffold padding for top and bottom bars.
 */
@Composable
fun lotteriesWonScreen(
    firestoreDriver: FirestoreDriver,
    innerPadding: PaddingValues
) {
    val user = firestoreDriver.current_user
    var offer_to_decline by remember { mutableStateOf<String?>(null) }
    var booking_target by remember { mutableStateOf<Pair<String, Campsite>?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    if (user == null || !user.has_entrant_access) {
        Text("Entrant access required", modifier = Modifier.padding(innerPadding).padding(16.dp))
        return
    }

    // Only show PENDING offers that belong to this signed-in winner.
    val offers = firestoreDriver.lotteryOffers.filter {
        it.value["entrant"] == user.UID && it.value["status"] == "PENDING"
    }

    LazyColumn(
        modifier = Modifier
            .padding(innerPadding)
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (message.isNotEmpty()) {
            item {
                Text(
                    text = message,
                    color = COLOURS.DARKGREEN.colour,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("lotteriesWonMessage")
                )
            }
        }

        if (offers.isEmpty()) {
            item { Text("No pending lottery offers.") }
        }

        items(offers.entries.toList(), key = { it.key }) { offer ->
            val campsite_ids = (offer.value["campsites"] as? List<*>)?.map { it.toString() } ?: emptyList()
            val offer_campsites = campsite_ids.mapNotNull { firestoreDriver.campsites[it] }
            var chosen_site_uid by remember(offer.key, offer_campsites.size) {
                mutableStateOf(offer_campsites.firstOrNull()?.UID ?: "")
            }
            val selected_site = offer_campsites.firstOrNull { it.UID == chosen_site_uid } ?: offer_campsites.firstOrNull()
            val available_dates = selected_site?.let {
                getAvailableBookingDates(it, firestoreDriver.reservations.values)
            } ?: emptyList()

            Card(
                modifier = Modifier.fillMaxWidth().testTag("wonOfferCard_${offer.key}"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = COLOURS.GREEN.colour)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Lottery Won!",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = COLOURS.LIGHTYELLOW.colour
                    )

                    // For multi-campsite lotteries, let the winner choose which campsite to book (US 01.04.02).
                    if (offer_campsites.size > 1) {
                        Text("Choose a campsite to reserve:", color = Color.White, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            offer_campsites.forEach { site ->
                                FilterChip(
                                    selected = site.UID == selected_site?.UID,
                                    onClick = { chosen_site_uid = site.UID },
                                    label = { Text(site.getName()) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = COLOURS.DARKGREEN.colour,
                                        selectedLabelColor = Color.White,
                                        containerColor = COLOURS.LIGHTYELLOW.colour,
                                        labelColor = Color.Black
                                    )
                                )
                            }
                        }
                    } else if (selected_site != null) {
                        Text(
                            text = selected_site.getName(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    if (selected_site != null) {
                        Text("Location: ${selected_site.getLocation()}", color = Color.White)
                        val period = selected_site.booking_period_dates.sorted()
                        val period_text = if (period.isNotEmpty()) "${period.first()} to ${period.last()}" else "None set"
                        Text("Booking Period: $period_text", color = Color.White)
                        Text(
                            text = if (available_dates.isNotEmpty()) {
                                "${available_dates.size} date(s) available to reserve"
                            } else {
                                "No dates left in this booking period"
                            },
                            color = Color.White
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (selected_site != null) {
                                    booking_target = Pair(offer.key, selected_site)
                                }
                            },
                            enabled = !busy && selected_site != null && available_dates.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = COLOURS.DARKGREEN.colour,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("reserveDatesButton_${offer.key}")
                        ) {
                            Text("Reserve Dates")
                        }

                        Button(
                            onClick = { offer_to_decline = offer.key },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Red,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("declineOfferButton_${offer.key}")
                        ) {
                            Text("Decline")
                        }
                    }
                }
            }
        }
    }

    // Dialog to pick dates strictly inside the campsite's available booking period.
    booking_target?.let { (offer_uid, campsite) ->
        val available_set = getAvailableBookingDates(campsite, firestoreDriver.reservations.values).toSet()
        ReserveBookingDatesDialog(
            campsite = campsite,
            available_dates = available_set,
            busy = busy,
            on_dismiss = { if (!busy) booking_target = null },
            on_confirm = { start_date, end_date, guests ->
                busy = true
                firestoreDriver.acceptLotteryOfferAndReserve(
                    offerUID = offer_uid,
                    campsite = campsite,
                    beginning_date = start_date,
                    end_date = end_date,
                    guest_count = guests
                ).addOnSuccessListener {
                    message = "Reserved ${campsite.getName()} ($start_date to $end_date)!"
                    booking_target = null
                    busy = false
                }.addOnFailureListener {
                    message = "Could not complete reservation. Please try again."
                    booking_target = null
                    busy = false
                }
            }
        )
    }

    // Confirmation dialog before declining an offer (US 01.04.03).
    offer_to_decline?.let { offer_uid ->
        AlertDialog(
            onDismissRequest = { if (!busy) offer_to_decline = null },
            title = { Text("Decline Lottery Offer?") },
            text = { Text("Are you sure you want to decline this reservation offer?") },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        firestoreDriver.declineLotteryOffer(offer_uid)
                            .addOnSuccessListener {
                                message = "Lottery offer declined."
                                offer_to_decline = null
                                busy = false
                            }
                            .addOnFailureListener {
                                message = "Unable to decline offer."
                                offer_to_decline = null
                                busy = false
                            }
                    }
                ) { Text("Decline", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { offer_to_decline = null }) { Text("Keep Offer") }
            }
        )
    }
}

/**
 * Date range and guest count picker dialog that restricts selectable dates strictly to
 * [available_dates] within the owner's booking period (US 01.04.01).
 *
 * @param campsite The campsite being reserved.
 * @param available_dates Set of unbooked "yyyy-MM-dd" dates within the owner's booking period.
 * @param busy True while saving to Firestore.
 * @param on_dismiss Called when cancelled.
 * @param on_confirm Called with (start_date, end_date, guest_count) when confirmed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReserveBookingDatesDialog(
    campsite: Campsite,
    available_dates: Set<String>,
    busy: Boolean,
    on_dismiss: () -> Unit,
    on_confirm: (String, String, Int) -> Unit
) {
    // Only allow picking dates inside the owner's available booking period.
    val picker_state = rememberDateRangePickerState(
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                return formatLotteryDate(utcTimeMillis) in available_dates
            }
        }
    )
    var guest_count by remember { mutableIntStateOf(1) }
    var date_error by remember { mutableStateOf("") }

    DatePickerDialog(
        onDismissRequest = on_dismiss,
        confirmButton = {
            TextButton(
                enabled = !busy && picker_state.selectedStartDateMillis != null,
                onClick = {
                    val start_ms = picker_state.selectedStartDateMillis ?: return@TextButton
                    val end_ms = picker_state.selectedEndDateMillis ?: start_ms
                    val start_str = formatLotteryDate(start_ms)
                    val end_str = formatLotteryDate(end_ms)
                    val requested_days = expandIsoDateRange(start_str, end_str)

                    // Make sure every day in the chosen range is available (no booked gaps).
                    if (requested_days.isEmpty() || requested_days.any { it !in available_dates }) {
                        date_error = "Every date in your range must be available."
                    } else {
                        date_error = ""
                        on_confirm(start_str, end_str, guest_count)
                    }
                }
            ) { Text(if (busy) "Saving..." else "Confirm") }
        },
        dismissButton = {
            TextButton(onClick = on_dismiss) { Text("Cancel") }
        }
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // Simple guest count stepper up to campsite max occupancy.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Guests (max ${campsite.getMaxOccupancy()}):", fontWeight = FontWeight.Bold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = { if (guest_count > 1) guest_count-- }) { Text("-") }
                    Text("$guest_count", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { if (guest_count < campsite.getMaxOccupancy()) guest_count++ }) { Text("+") }
                }
            }
            if (date_error.isNotEmpty()) {
                Text(
                    text = date_error,
                    color = Color.Red,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            DateRangePicker(state = picker_state, modifier = Modifier.weight(1f))
        }
    }
}
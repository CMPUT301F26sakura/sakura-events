/**
 * Purpose:
 * Contains reusable UI components for the Lottery management system. This file currently
 * houses the UI for setting the number of lottery winners.
 *
 * User Stories Addressed:
 * - US 02.04.05: As a campsite owner, I want to set the number of lottery winners.
 *
 * Outstanding Issues:
 * - None.
 */

package com.example.sakuraevents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Campsite's owner can set the winner count for the lottery
 *
 * @param lottery the lottery will be setted with a new winner count if it is a valid input and confirmatiom
 * @param onLotteryChanged called to update the firestore after valid input and confirmation
 */

@Composable
fun LotteryCapacityField(
    lottery: Lottery,
    onLotteryChanged: (Lottery) -> Unit,
    modifier: Modifier = Modifier
) {
    var capacity by remember { mutableStateOf(lottery.getCapacity().toString()) }
    var error_message by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = capacity,
                onValueChange = { capacity = it },
                label = { Text("Winner Count:") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("winner_count_input")
            )

            Button(
                onClick = {
                    val new_capacity = capacity.trim().toIntOrNull()
                    if ((new_capacity != null) && (new_capacity >= 0)) {
                        lottery.receiveCapacity(new_capacity)
                        error_message = ""
                        onLotteryChanged(lottery)
                    } else {
                        error_message = "Enter an integer(greater than zero)"
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = COLOURS.DARKGREEN.colour,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("lottery_winner_count_saved")
            ) {
                Text("Comfirm")
            }
        }
        if(error_message.isNotEmpty()){
            Text(text = error_message, modifier = Modifier.testTag("setting_winner_count_error") )
        }
    }
}
/**
 * Checks whether an entrant is allowed to join or leave a campsite's lottery waitlist today.
 * Joining/leaving is allowed only during an active lottery's registration period and never
 * during the campsite's booking period (US 01.02.01, US 01.02.02).
 *
 * @param campsite The campsite to check.
 * @param lotteries Lotteries attached to this campsite.
 * @param today Current date in "yyyy-MM-dd" format.
 * @return true if the waitlist is open today.
 */
fun canJoinOrLeaveLottery(
    campsite: Campsite,
    lotteries: List<Lottery>,
    today: String = todayIsoDate()
): Boolean {
    // Never allow joining during the owner's booking period.
    if (today in campsite.booking_period_dates) return false
    return lotteries.any { it.isRegistrationOpen(today) }
}
/**
 * Displays the waitlist status and Join/Leave buttons for a campsite lottery.
 *
 * @param campsite The campsite whose waiting list is displayed.
 * @param entrant The signed-in entrant, or null.
 * @param onCampsiteChanged Called to save waitlist updates to Firestore.
 * @param active_lotteries Lotteries linked to this campsite; pass null only in legacy tests.
 * @param modifier Optional Compose modifier.
 */
@Composable
fun JoinLotterySection(
    campsite: Campsite,
    entrant: Entrant?,
    onCampsiteChanged: (Campsite) -> Unit,
    active_lotteries: List<Lottery>? = null,
    modifier: Modifier = Modifier
) {
    val today = todayIsoDate()
    val current_count = campsite.waiting_list.size
    val waitlist_cap = campsite.getWaitlistCapacity()

    val joined_entrant = entrant?.let { e ->
        campsite.waiting_list.firstOrNull { it.UID == e.UID }
    }
    val is_already_joined = joined_entrant != null
    // 0 means unlimited capacity (US 02.04.07).
    val reached_waitlist_cap = waitlist_cap > 0 && current_count >= waitlist_cap
    val registration_open = active_lotteries == null || canJoinOrLeaveLottery(campsite, active_lotteries, today)

    val can_join = entrant != null && registration_open && !is_already_joined && !reached_waitlist_cap
    val can_leave = is_already_joined && registration_open

    val status_message = when {
        active_lotteries == null -> null
        today in campsite.booking_period_dates -> "Booking period is active. Waitlist is closed."
        active_lotteries.isEmpty() -> "No active lottery scheduled for this campsite."
        registration_open -> "Registration is open! You can join or leave the waitlist."
        active_lotteries.any { it.isDrawn() || it.hasRegistrationEnded(today) } ->
            "Registration has ended. Winners have been drawn."
        else -> "Registration has not started yet."
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.testTag("lottery_waiting_list_info")) {
            Text(text = "Lottery Waiting List", fontWeight = FontWeight.Bold)
            Text(
                text = if (waitlist_cap == 0) {
                    "$current_count entrants (no limit)"
                } else {
                    "$current_count / $waitlist_cap entrants"
                }
            )
            if (status_message != null) {
                Text(text = status_message)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (entrant != null && campsite.addToWaitingList(entrant)) {
                        onCampsiteChanged(campsite)
                    }
                },
                enabled = can_join,
                colors = ButtonDefaults.buttonColors(
                    containerColor = COLOURS.DARKGREEN.colour,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("join_lottery_button")
            ) {
                Text(
                    when {
                        is_already_joined -> "Joined Lottery"
                        !registration_open -> "Registration Closed"
                        reached_waitlist_cap -> "Lottery Full"
                        entrant == null -> "No Entrant Signed In"
                        else -> "Join Lottery"
                    }
                )
            }

            Button(
                onClick = {
                    if (joined_entrant != null) {
                        campsite.removeFromWaitingList(joined_entrant)
                        onCampsiteChanged(campsite)
                    }
                },
                enabled = can_leave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Red,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("leave_lottery_button")
            ) {
                Text("Leave Lottery")
            }
        }
    }
}
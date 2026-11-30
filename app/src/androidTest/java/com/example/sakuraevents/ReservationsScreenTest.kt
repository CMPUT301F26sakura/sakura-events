package com.example.sakuraevents

// ReservationsScreenTest.kt: UI tests for the active reservations list (US 01.06.01).
// Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Add tests for screens with no tests", 2026-11-30

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReservationsScreenTest {

    @get:Rule
    val compose_rule = createComposeRule()

    private val aisha = Admin("entrant_001", Role.ENTRANT, "Aisha Khan", "aisha@example.com", "780-555-0101")
    private val ben = Admin("entrant_002", Role.ENTRANT, "Ben Carter", "ben@example.com", "780-555-0102")

    private fun mockCampsite(name: String): Campsite {
        return Campsite(name = name, location = "Banff, AB", description = "Mountain views.", max_occupancy = 4, price = 41.5f)
    }

    private fun showReservations(reservations: List<Reservation>) {
        compose_rule.setContent {
            reservationsContent(rememberNavController(), aisha, reservations, { _, _ -> }, PaddingValues())
        }
    }

    @Test
    fun testShowsActiveReservation() {
        val upcoming = Reservation("r1", mockCampsite("Tunnel Mountain Village"), aisha, 2, "2099-07-01", "2099-07-03", ReservationState.ACTIVE)
        showReservations(listOf(upcoming))

        compose_rule.onNodeWithText("Active (1)").assertExists()
        compose_rule.onNodeWithText("Tunnel Mountain Village").assertExists()
        compose_rule.onNodeWithText("Dates: 2099-07-01 to 2099-07-03").assertExists()
    }

    @Test
    fun testPastNotInActive() {
        val upcoming = Reservation("r1", mockCampsite("Tunnel Mountain Village"), aisha, 2, "2099-07-01", "2099-07-03", ReservationState.ACTIVE)
        val past = Reservation("r2", mockCampsite("Whistlers Campground"), aisha, 2, "2020-07-01", "2020-07-03", ReservationState.COMPLETE)
        showReservations(listOf(upcoming, past))

        // Only the upcoming stay is on the Active tab.
        compose_rule.onNodeWithText("Tunnel Mountain Village").assertExists()
        compose_rule.onNodeWithText("Whistlers Campground").assertDoesNotExist()
        compose_rule.onNodeWithText("Past (1)").assertExists()
    }

    @Test
    fun testOtherUsersHidden() {
        val bens = Reservation("r3", mockCampsite("Whistlers Campground"), ben, 2, "2099-07-01", "2099-07-03", ReservationState.ACTIVE)
        showReservations(listOf(bens))

        compose_rule.onNodeWithText("No active reservations.").assertExists()
        compose_rule.onNodeWithText("Whistlers Campground").assertDoesNotExist()
    }
}

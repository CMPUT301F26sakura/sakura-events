package com.example.sakuraevents

// CampsiteBookingPeriodTest.kt: UI tests for the booking period field (US 02.04.04).
// Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Add tests for screens with no tests", 2026-11-30

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CampsiteBookingPeriodTest {

    @get:Rule
    val compose_rule = createComposeRule()

    private fun mockCampsite(): Campsite {
        return Campsite(UID = "1", name = "Tunnel Mountain Village", location = "Banff, AB", description = "Mountain views.", max_occupancy = 4, price = 41.5f)
    }

    @Test
    fun testNoPeriod() {
        compose_rule.setContent { CampsiteBookingPeriodField(campsite = mockCampsite(), onCampsiteChanged = {}) }

        compose_rule.onNodeWithText("None").assertExists()
    }

    @Test
    fun testShowsPeriod() {
        val campsite = mockCampsite()
        campsite.addBookingPeriod("2026-12-03")
        campsite.addBookingPeriod("2026-12-01")
        compose_rule.setContent { CampsiteBookingPeriodField(campsite = campsite, onCampsiteChanged = {}) }

        // Shows the first and last date, in order.
        compose_rule.onNodeWithText("2026-12-01 to 2026-12-03").assertExists()
    }

    @Test
    fun testOpenAndCancelCalendar() {
        compose_rule.setContent { CampsiteBookingPeriodField(campsite = mockCampsite(), onCampsiteChanged = {}) }

        compose_rule.onNodeWithTag("select_period_button").performClick()
        // Can't confirm until dates are picked.
        compose_rule.onNodeWithText("Confirm").assertIsNotEnabled()

        compose_rule.onNodeWithText("Cancel").performClick()
        compose_rule.onNodeWithText("Confirm").assertDoesNotExist()
    }
}

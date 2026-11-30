package com.example.sakuraevents

// SearchScreenTest.kt: UI tests for searching and filtering campsites (US 01.01.01 - 01.01.03).
// Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Add tests for screens with no tests", 2026-11-30

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchScreenTest {

    @get:Rule
    val compose_rule = createComposeRule()

    private fun mockCampsites(): List<Campsite> {
        return listOf(
            Campsite(UID = "1", name = "Tunnel Mountain Village", location = "Banff, AB", description = "Mountain views.", max_occupancy = 4, price = 41.5f),
            Campsite(UID = "2", name = "Whistlers Campground", location = "Jasper, AB", description = "Near the river.", max_occupancy = 6, price = 32.0f)
        )
    }

    private fun showSearch() {
        compose_rule.setContent {
            searchScreen(rememberNavController(), CampsitesList(mockCampsites()))
        }
    }

    @Test
    fun testSearchByName() {
        showSearch()

        compose_rule.onNodeWithTag("searchBarInput").performTextInput("whistlers")

        compose_rule.onNodeWithText("Whistlers Campground").assertExists()
        compose_rule.onNodeWithText("Tunnel Mountain Village").assertDoesNotExist()
    }

    @Test
    fun testFilterByLocation() {
        showSearch()

        // Tick Banff in the filter drawer and apply it.
        compose_rule.onNodeWithTag("FilterButton").performClick()
        compose_rule.onNodeWithText("Banff, AB").performClick()
        compose_rule.onNodeWithTag("ApplyFilterButton").performClick()

        compose_rule.onNodeWithText("Tunnel Mountain Village").assertExists()
        compose_rule.onNodeWithText("Whistlers Campground").assertDoesNotExist()
    }

    @Test
    fun testClearFilters() {
        showSearch()
        compose_rule.onNodeWithTag("searchBarInput").performTextInput("whistlers")

        compose_rule.onNodeWithTag("ClearFilters").performClick()

        // Both campsites show again.
        compose_rule.onNodeWithText("Tunnel Mountain Village").assertExists()
        compose_rule.onNodeWithText("Whistlers Campground").assertExists()
    }
}

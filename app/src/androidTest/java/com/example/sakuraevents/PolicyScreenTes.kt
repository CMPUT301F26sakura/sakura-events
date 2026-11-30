package com.example.sakuraevents

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test


/**
 * US 01..11.01 App Policy
 * Responsibility: Tests the policy screen and its guidelines.
 *
 */
class PolicyScreenTest {


    // Set up Compose UI testing.
    @get:Rule
    val composeRule = createComposeRule()


    /**
     * Check that the policy title is visible.
     */

    @Test
    fun testPolicyTitle() {
        // Open the policy screen.
        composeRule.setContent {
            PolicyScreen()
        }
        // Check the title.
        composeRule
            .onNodeWithText("App Policy and Guidelines")
            .assertIsDisplayed()
    }
        /**
         * Check that the user can scroll to the last guideline.
         */
        @Test
        fun testPolicyGuidelines() {
            //Open the policy screen.
            composeRule.setContent {
                PolicyScreen()
            }
            // Find the last guideline and scroll to it.
            composeRule
                .onNodeWithText(
                    " Leave an honest rating after your stay.",
                    substring = true
                )
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

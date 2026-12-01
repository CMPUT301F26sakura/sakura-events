// Purpose: Shows the current campsite owner's list of campsites (US 02.03.01) and lets them
// start registering a new one. Also holds the shared top bar used by the owner campsite screens.
// Written with help from Anthropic, Claude (Claude Code), "Build owner campsite screens for US 02.01.01-02.01.04 and US 02.03.01", 2026-11-05

package com.example.sakuraevents

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ButtonDefaults

// Name: Arham Ahmed
// Written with help from Anthropic, Claude (Claude Code), "Show Signing in until anonymous sign-in finishes on owner screens", 2026-11-26
/**
 * The page owner screens show until anonymous sign-in has set FirestoreDriver.current_user_uid,
 * so nothing is loaded or saved under the wrong owner in the meantime.
 *
 * @param title the text shown in the middle of the top bar.
 */
@Composable
fun signingInContent(title: String) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxSize()
    ) {
        Text("Signing in…", modifier = Modifier.testTag("signingInText"))
    }
}

/**
 * The "My Campsites" page used by the app. Looks up the current owner and their campsites in
 * FirestoreDriver. If the test owner does not exist yet, debug builds show a button that creates it.
 *
 * @param nav_controller the app's NavController, used to move between pages.
 * @param firestore_driver the app's FirestoreDriver, which holds the loaded owners and campsites.
 */
@Composable
fun ownerCampsiteListScreen(nav_controller: NavController, firestore_driver: FirestoreDriver) {
    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Show Signing in until anonymous sign-in finishes on owner screens", 2026-11-26
    // Wait for sign-in instead of showing a placeholder owner's campsites.
    val owner_uid = firestore_driver.current_user_uid
    if (owner_uid == null) {
        signingInContent("My Campsites")
        return
    }
    //val owner = firestore_driver.owners[owner_uid]
    // True for builds run from Android Studio, false for release builds.
    //val is_debug_build = (LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    // Look each campsite up by UID so the list always shows the latest loaded values.
    val owned_campsites = firestore_driver.getOwnedCampsites(owner_uid)
    // Show the owner's campsite list.
    ownerCampsiteListContent(nav_controller, owned_campsites)
}

/**
 * Displays the campsite list without needing Firestore.
 */
@Composable
fun ownerCampsiteListContent(
    nav_controller: NavController,
    owned_campsites: List<Campsite>
) {


    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Name: Arham Ahmed
        // Written with help from Anthropic, Claude (Claude Code), "Build owner lottery listing screen for US 02.04.01-02.04.03 and US 02.04.06", 2026-11-26
        // "My Lotteries" sits next to "Register campsite" so owners can list their campsites in a lottery.
        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
            standardButton(
                clicked = { nav_controller.navigate("CampsiteForm") },
                test_tag = "registerCampsiteButton",
                button_text = "Register campsite")
            standardButton(
                clicked = { nav_controller.navigate("OwnerLotteries") },
                test_tag = "myLotteriesButton",
                button_text = "My Lotteries")
        }
        if (owned_campsites.isEmpty()) {
            Text("You have no campsites yet.")
        } else {
            searchScreen(
                nav_controller = nav_controller,
                search_list = CampsitesList(owned_campsites))
        }
    }
}
package com.example.sakuraevents

import android.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

@Composable
fun ProfileFormScreen(
    nav_controller: NavController,
    firestore_driver: FirestoreDriver,
    innerPadding: PaddingValues,
    UID: String
) {
    val user = firestore_driver.all_users[UID]
    var name_input by remember { mutableStateOf(user!!.getName()) }
    var email_input by remember { mutableStateOf(user!!.getEmail()) }
    var phone_input by remember { mutableStateOf(user!!.getPhoneNumber()) }
    var selected_role by remember { mutableStateOf(user!!.getRole()) }
    var name_error by remember { mutableStateOf(false) }
    val roles = Role.entries.map { it.toString() }
    var show_dropdown by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(COLOURS.LIGHTYELLOW.colour)
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(COLOURS.GREEN.colour)
                .padding(20.dp),
        ) {
            Column(
                modifier = Modifier
                .fillMaxSize()
                .weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val text_field_colours = OutlinedTextFieldDefaults.colors(
                    unfocusedTextColor = Color.White,
                    unfocusedLabelColor = Color.White,
                    focusedTextColor = Color.White,
                    unfocusedBorderColor = Color.LightGray,
                    focusedBorderColor = Color.LightGray)
                OutlinedTextField(
                    value = name_input,
                    onValueChange = {
                        name_input = it
                        name_error = false
                    },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = name_error,
                    supportingText = { if (name_error) Text("Name is required") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_name_input"),
                    colors = text_field_colours
                )
                OutlinedTextField(
                    value = email_input,
                    onValueChange = { email_input = it },
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_email_input"),
                    colors = text_field_colours
                )
                OutlinedTextField(
                    value = phone_input,
                    onValueChange = { phone_input = it },
                    label = { Text("Phone Number") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_phone_input"),
                    colors = text_field_colours
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "Current Role", color = Color.White)
                    /**
                     * I, David Schumacher (1870158), sourced the following ExposedDropdownMenuBox from the following:
                     * https://composables.com/jetpack-compose/androidx.compose.material3/material3/components/ExposedDropdownMenuBox/examples
                     * https://kotlinlang.org/api/compose-multiplatform/material3/androidx.compose.material3/-exposed-dropdown-menu-box.html
                     */
                    ExposedDropdownMenuBox(expanded = show_dropdown, onExpandedChange = { show_dropdown = it }) {
                        standardButton(
                            clicked = {},
                            test_tag = "DropdownRoleSelect",
                            button_text = selected_role,
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth())
                        ExposedDropdownMenu(expanded = show_dropdown, onDismissRequest = { show_dropdown = false }) {
                            roles.forEach { role ->
                                DropdownMenuItem(text = { Text(text = role) }, onClick = {
                                    selected_role = role
                                    show_dropdown = false
                                })
                            }
                        }
                    }
                }
            }
            Row(modifier = Modifier
                .fillMaxWidth()
                .weight(0.1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom) {
                standardButton(clicked = {
                    if (name_input.isBlank()) {
                        name_error = true
                    }
                    else if (user is Entrant) {
                        user.setName(name_input.trim())
                        user.setEmail(email_input.trim())
                        user.setPhoneNumber(phone_input.trim())
                        if (selected_role != "") {
                            firestore_driver.updateUserRole(user, Role.valueOf(selected_role))
                        }
                        firestore_driver.addEntrant(user)
                        nav_controller.popBackStack()
                    }
                },
                    "SaveButton",
                    "Save")
                standardButton(clicked = { nav_controller.popBackStack() },
                    "CancelButton",
                    "Cancel")
                standardButton(clicked = {
                    firestore_driver.deleteEntrant(user as Admin)
                    nav_controller.popBackStack()
                },
                    "DeleteButton",
                    "Delete",
                    button_colour = BUTTON_COLOURS.RED)
            }
        }
    }
}
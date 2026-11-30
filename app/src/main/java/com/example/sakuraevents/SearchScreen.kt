package com.example.sakuraevents

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * I, David Schumacher (1870158), queried duck.ai the following to figure out how to provide a strict set of types to a kotlin function.
 * given that kotlin is a strictly typed language, is it possible to create a parameter for a function or class that will take multiple but restricted types? Like, "myParam: type1 XOR type2 XOR type3" etc...?
 * Duck.ai said
 *
 * Kotlin doesn’t have **union types** like `Type1 | Type2 | Type3` in a parameter declaration. The usual way to restrict a value to a set of alternatives is a **sealed hierarchy**:
 *
 * ```kotlin
 * sealed interface MyParam
 *
 * data class Type1(val value: String) : MyParam
 * data class Type2(val value: Int) : MyParam
 * data object Type3 : MyParam
 *
 * fun doSomething(param: MyParam) {
 *     when (param) {
 *         is Type1 -> println(param.value)
 *         is Type2 -> println(param.value)
 *         Type3 -> println("Type 3")
 *     }
 * }
 * ```
 *
 * Because the hierarchy is sealed, Kotlin can check that the `when` handles every permitted case.
 *
 * That’s closer to “one of these alternatives” than literal XOR: each argument is one object of a permitted subtype. If you mean *exactly one non-null value among separate parameters*, Kotlin doesn’t enforce that directly; you’d typically wrap the alternatives in a sealed type like this, or validate the condition yourself.
 *
 * https://kotlinlang.org/docs/sealed-classes.html
 */
sealed interface SearchList
data class CampsitesList(val campsites: List<Campsite>): SearchList
data class ProfilesList(val profiles: List<Entrant>): SearchList


/**
 * US01.01.01
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun searchScreen(
    nav_controller: NavController,
    search_list: SearchList,
    modifier: Modifier = Modifier,
    innerPadding: PaddingValues = PaddingValues(0.dp),
    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
    // Campsite photos (US 02.01.02): loaded photos by image ID, and a way to start loading one.
    images: Map<String, ImageBitmap> = emptyMap(),
    on_load_image: (String) -> Unit = {})
{

    //Keep track of role filters for profile searches.
    val role_filters = remember { mutableStateListOf<String>() }
    val selected_roles = remember { mutableStateListOf<String>() }

    //Location filtering variables.
    val possible_locations = if (search_list is CampsitesList) (search_list.campsites.map { it.getLocation() }).toSet().sorted() else emptyList()
    //.toSet() removes duplicates, .sorted() returns a sorted list.
    val location_filters = remember { mutableStateListOf<String>() }
    val selected_locations = remember { mutableStateListOf<String>() }
    // Occupancy filtering variables.
    // when campsites is the empty list, set the occupancy to 0
    val highest_occupancy: Int = if (search_list is CampsitesList) search_list.campsites.maxOfOrNull { it.getMaxOccupancy() } ?: 0 else 0
    var occupancy_filter by remember { mutableIntStateOf(0) }
    var selected_occupancy by remember { mutableFloatStateOf(0.0f) }
    // Tag filtering variables.
    val possible_tags = if (search_list is CampsitesList) (search_list.campsites.map { it.tags }).flatten().toSet().sorted() else emptyList()
    val tag_filters = remember { mutableStateListOf<String>() }
    val selected_tags = remember { mutableStateListOf<String>() }
    // Date filtering variables
    // Name: Yangshun Li
    // The following and later related function / lines of code were generated / modified by Google Gemini.
    // Prompt: "How to add date filtering function" 2026-11-26
    var date_filter_start by remember { mutableStateOf<String?>(null) }
    var date_filter_end by remember { mutableStateOf<String?>(null) }
    var selected_start_date by remember { mutableStateOf<String?>(null) }
    var selected_end_date by remember { mutableStateOf<String?>(null) }
    var show_date_picker by remember { mutableStateOf(false) }
    val date_range_picker_state = rememberDateRangePickerState()
    val date_format = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    // Misc variables.
    var search_bar by remember { mutableStateOf("") }
    val showFilterScreen = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()


    /**
     *
     */
    ModalNavigationDrawer(
        drawerState = showFilterScreen,
        drawerContent = {
            ModalDrawerSheet(
                modifier
                    .padding(innerPadding)
                    .width(300.dp),
                drawerContainerColor = COLOURS.LIGHTYELLOW.colour
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .weight(1f)
                    ) {
                        when (search_list) {
                            is CampsitesList -> {
                                selectableItems("Locations", possible_locations, selected_locations)

                                item { Text("Minimum Occupancy:", Modifier.padding(top = 16.dp)) }
                                item {
                                    HorizontalDivider(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 6.dp), thickness = 2.dp
                                    )
                                }
                                item {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Slider(
                                            value = selected_occupancy,
                                            onValueChange = { selected_occupancy = it },
                                            // Name: Devesh Darji
                                            // The following function / lines of code were generated / modified by Google Gemini Neon Model.
                                            // Prompt: "How do I prevent SearchScreen from crashing when campsites are empty or still loading?" 2026-11-22
                                            // Replaced sortedDescending()[0] with maxOfOrNull { it.getMaxOccupancy() } ?: 1 to prevent IndexOutOfBoundsException.
                                            valueRange = 0f..highest_occupancy.toFloat(),
                                            steps = (highest_occupancy - 1).coerceAtLeast(0),
                                            // Opening search while campsites are still loaading won't crash with IndexOutOfBoundsException
                                            modifier = Modifier.weight(0.9f)
                                        )
                                        Text(
                                            text = selected_occupancy.roundToInt().toString(),
                                            Modifier.weight(0.1f)
                                        )
                                    }
                                }

                                item { Spacer(Modifier.padding(top = 16.dp)) }
                                selectableItems("Tags", possible_tags, selected_tags)


                                item { Text("Booking Date:", Modifier.padding(top = 16.dp)) }
                                item {
                                    HorizontalDivider(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 6.dp),
                                        thickness = 2.dp
                                    )
                                }
                                item {
                                    val date_label = when {
                                        selected_start_date == null -> "Any date"
                                        selected_start_date == selected_end_date -> selected_start_date!!
                                        else -> "$selected_start_date to $selected_end_date"
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(text = date_label)
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            standardButton(
                                                { show_date_picker = true },
                                                "DateFilterButton",
                                                "Select Date"
                                            )
                                            if (selected_start_date != null) {
                                                TextButton(onClick = {
                                                    selected_start_date = null
                                                    selected_end_date = null
                                                }) {
                                                    Text("Clear")
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            is ProfilesList -> {
                                selectableItems(
                                    "Roles",
                                    listOf(Role.ENTRANT.name, Role.OWNER.name, Role.ADMIN.name),
                                    selected_roles
                                )
                            }
                        }
                    }
                    standardButton(
                        {
                            when (search_list) {
                                is CampsitesList -> {
                                    location_filters.clear()
                                    location_filters.addAll(selected_locations)
                                    occupancy_filter = selected_occupancy.toInt()
                                    tag_filters.clear()
                                    tag_filters.addAll(selected_tags)
                                    date_filter_start = selected_start_date
                                    date_filter_end = selected_end_date
                                }
                                is ProfilesList -> {
                                    role_filters.clear()
                                    role_filters.addAll(selected_roles)
                                }
                            }
                            scope.launch { showFilterScreen.close() }
                        },
                        "ApplyFilterButton",
                        "Apply"
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                TextField(
                    value = search_bar,
                    onValueChange = {
                        search_bar = it
                    },
                    label = {
                        Text("Search")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .testTag("searchBarInput")
                        .clip(RoundedCornerShape(10.dp))
                )
            }
            FlowRow(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                standardButton(
                    {
                        when (search_list) {
                            is CampsitesList -> {
                                selected_locations.clear()
                                selected_locations.addAll(location_filters)
                                selected_occupancy = occupancy_filter.toFloat()
                                selected_tags.clear()
                                selected_tags.addAll(tag_filters)
                                selected_start_date = date_filter_start
                                selected_end_date = date_filter_end
                            }
                            is ProfilesList -> {
                                selected_roles.clear()
                                selected_roles.addAll(role_filters)
                            }
                        }

                        scope.launch { showFilterScreen.open() }
                    },
                    "FilterButton",
                    "Filters",
                    icon = Icons.Default.FilterList
                )
                standardButton(
                    {
                        search_bar = ""
                        when (search_list) {
                            is CampsitesList -> {
                                location_filters.clear()
                                occupancy_filter = 0
                                tag_filters.clear()
                                date_filter_start = null
                                date_filter_end = null
                            }
                            is ProfilesList -> {
                                role_filters.clear()
                            }
                        }
                    },
                    "ClearFilters",
                    "Clear Filters"
                )
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(
                    when (search_list) {
                        is CampsitesList -> search_list.campsites
                        is ProfilesList -> search_list.profiles
                    }
                ) { item ->
                    Spacer(modifier = Modifier.height(12.dp))
                    when (item) {
                        is Campsite -> {
                            // Fetch this card's photo, if it has one (US 02.01.02).
                            LaunchedEffect(item.getImageId()) { on_load_image(item.getImageId()) }
                            displayCampsites (
                                nav_controller,
                                item,
                                location_filters,
                                occupancy_filter,
                                search_bar,
                                date_filter_start,
                                date_filter_end,
                                tag_filters,
                                image = images[item.getImageId()]
                            )
                        }
                        is Entrant -> {
                            displayProfiles(
                                nav_controller,
                                item,
                                role_filters,
                                search_bar)
                        }
                    }
                }
            }
        }
    }
    if (show_date_picker && search_list is CampsitesList) {
        DatePickerDialog(
            onDismissRequest = { show_date_picker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start_ms = date_range_picker_state.selectedStartDateMillis
                        val end_ms = date_range_picker_state.selectedEndDateMillis ?: start_ms
                        if (start_ms != null && end_ms != null) {
                            selected_start_date = date_format.format(Date(start_ms))
                            selected_end_date = date_format.format(Date(end_ms))
                        }
                        show_date_picker = false
                    },
                    enabled = date_range_picker_state.selectedStartDateMillis != null
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { show_date_picker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DateRangePicker(
                state = date_range_picker_state,
                modifier = Modifier.weight(1f)
            )
        }
    }

}



@Composable
private fun displayCampsites(
    nav_controller: NavController,
    campsite: Campsite,
    location_filters: List<String>,
    occupancy_filter: Int,
    search_bar: String,
    date_filter_start: String?,
    date_filter_end: String?,
    tag_filters: List<String>,
    modifier: Modifier = Modifier,
    image: ImageBitmap? = null) {
    val matches_date = date_filter_start == null || date_filter_end == null ||
            campsite.booking_period_dates.any { it in date_filter_start..date_filter_end }
    if ((search_bar == "" || (search_bar.lowercase() in campsite.getName().lowercase())) &&
        (location_filters.isEmpty() || campsite.getLocation() in location_filters) &&
        (campsite.getMaxOccupancy() >= occupancy_filter) &&
        matches_date &&
        (tag_filters.isEmpty() || campsite.tags.any { it in tag_filters })) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 0.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(COLOURS.GREEN.colour)
                .clickable(onClick = { nav_controller.navigate("CampsiteDetailScreen/${campsite.UID}") }),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = modifier
                    .weight(0.5f)
                    .padding(start = 10.dp)
            ) {
                Text(
                    text = campsite.getName(),
                    fontSize = 24.sp,
                    color = Color.White,
                    textDecoration = TextDecoration.Underline
                )
                if (campsite.booking_period_dates.isNotEmpty()) {
                    Text(
                        text = "\uD83D\uDCC6 ${campsite.booking_period_dates[0]}",
                        fontSize = 20.sp,
                        color = Color.White
                    )
                }
                Text(
                    text = "\uD83C\uDF0E ${campsite.getLocation()}",
                    fontSize = 20.sp,
                    color = Color.White
                )
                Text(
                    text = "\uD83D\uDC64 ${campsite.getMaxOccupancy()} Occupancy",
                    fontSize = 20.sp,
                    color = Color.White
                )
                Text(
                    text = "⭐ ${campsite.getAvgRating()}",
                    fontSize = 20.sp,
                    color = Color.White
                )
            }
            // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
            // Show the campsite's photo when it has one (US 02.01.02); otherwise keep the placeholder icon.
            if (image != null) {
                campsitePhoto(
                    image = image,
                    description = "Photo of ${campsite.getName()}",
                    modifier = Modifier
                        .size(200.dp)
                        .padding(8.dp)
                        .testTag("searchCampsiteImage_${campsite.UID}")
                )
            } else {
                Icon(
                    imageVector = Icons.Default.BrokenImage,
                    contentDescription = "TempImage",
                    modifier = Modifier.size(200.dp),
                    tint = Color.Black
                )
            }

        }
    }
}

@Composable
private fun displayProfiles(
    nav_controller: NavController,
    profile: Entrant,
    role_filters: List<String>,
    search_bar: String,
    modifier: Modifier = Modifier) {
    if ((search_bar == "" || (search_bar.lowercase() in profile.getName().lowercase())) &&
        (role_filters.isEmpty() || profile.getRole() in role_filters)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 0.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(COLOURS.GREEN.colour)
                .clickable(onClick = { nav_controller.navigate("ProfileFormScreen/${profile.UID}") }),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = modifier
                    .weight(0.5f)
                    .padding(start = 10.dp)
            ) {
                Text(
                    text = profile.getName(),
                    fontSize = 24.sp,
                    color = Color.White,
                    textDecoration = TextDecoration.Underline
                )
                Text(
                    text = profile.getRole(),
                    fontSize = 20.sp,
                    color = Color.White,
                )
                Text(
                    text = profile.getEmail(),
                    fontSize = 20.sp,
                    color = Color.White,
                )
                Text(
                    text = profile.getPhoneNumber(),
                    fontSize = 20.sp,
                    color = Color.White,
                )
                Text(
                    text = "Notifications Enabled: ${profile.getNotificationsEnabled().toString()}",
                    fontSize = 16.sp,
                    color = Color.White,
                )
            }
        }
    }

}
private fun LazyListScope.selectableItems(title: String, possibles: List<String>, selecteds: MutableList<String>) {
    item { Text("$title:") }
    item { HorizontalDivider(Modifier
        .fillMaxWidth()
        .padding(bottom = 6.dp), thickness = 2.dp) }
    items(items = possibles) { location ->
        Row(Modifier
            .padding(start = 8.dp, bottom = 2.dp)
            .clickable(onClick = {
                if (location in selecteds) {
                    selecteds.remove(location)
                } else {
                    selecteds.add(location)
                }
            })) {
            Icon(
                imageVector = if (location in selecteds) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                contentDescription = "Back"
            )
            Text(location)
        }
    }
}
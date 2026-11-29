/**
 * Purpose: Provides map location helpers for campsites, including geocoding a location
 * string into coordinates and displaying a small interactive OpenStreetMap preview.
 *
 * User Stories Addressed:
 * - US 02.01.02: As a campsite owner, I want to provide a map location for my campsite.
 * - Feature 7 (Geolocation Support): Entrants can view the campsite location on a map.
 *
 * Outstanding Issues:
 * - Geocoding and map tiles require an active internet connection on the device/emulator.
 */

package com.example.sakuraevents

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight

/**
 * Looks up latitude and longitude for a place name using Android's built-in [Geocoder].
 * Call this on a background thread (such as Dispatchers.IO).
 *
 * @param context Android context used to create the Geocoder.
 * @param location_query Place name or address typed by the campsite owner.
 * @return A [Pair] of (latitude, longitude), or null if no match was found.
 */
// Name: Devesh Darji
// The following function lookupMapLocation / lines of code were generated / modified by Google Gemini Neon Model.
// Prompt: "How do I turn a place name into map coordinates without a Google Maps API key?" 2026-11-28
// Uses Android Geocoder to get latitude and longitude from the location text.
@Suppress("DEPRECATION")
fun lookupMapLocation(context: Context, location_query: String): Pair<Double, Double>? {
    if (location_query.isBlank()) return null
    return try {
        val geocoder = Geocoder(context, Locale.getDefault())
        val results = geocoder.getFromLocationName(location_query.trim(), 1)
        val first = results?.firstOrNull() ?: return null
        Pair(first.latitude, first.longitude)
    } catch (e: Exception) {
        null
    }
}

/**
 * Displays a small embedded map centered on the campsite's coordinates, along with the
 * coordinate text and a button to open the pin in an external maps app.
 *
 * @param latitude Latitude of the campsite (-90.0 to 90.0).
 * @param longitude Longitude of the campsite (-180.0 to 180.0).
 * @param label Campsite name shown on the pin when opened in an external maps app.
 * @param text_color Colour used for the coordinate caption text.
 * @param modifier Optional Compose modifier.
 */
// Name: Devesh Darji
// The following function / lines of code were generated / modified by Google Gemini Neon Model.
// Prompt: "How do I turn a place name into map coordinates without a Google Maps API key?" 2026-11-28
// Uses Android Geocoder to get latitude and longitude from the location text.
@Composable
fun CampsiteMapView(
    latitude: Double,
    longitude: Double,
    label: String,
    text_color: Color = Color.Black,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Wait briefly after typing stops so the map does not reload on every digit.
    var settled_coords by remember { mutableStateOf(Pair(latitude, longitude)) }
    LaunchedEffect(latitude, longitude) {
        delay(400)
        settled_coords = Pair(latitude, longitude)
    }

    val lat = settled_coords.first
    val lng = settled_coords.second
    val delta = 0.02
    val bbox = "${lng - delta},${lat - delta},${lng + delta},${lat + delta}"
    val map_url = "https://www.openstreetmap.org/export/embed.html?bbox=$bbox&layer=mapnik&marker=$lat,$lng"
    val headers = mapOf("Referer" to "https://sakuraevents.app/")

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Name: Devesh Darji
        // The following function / lines of code were generated / modified by Google Gemini Neon Model.
        // Prompt: "How do I hide the bottom text banner on the OpenStreetMap WebView when CSS is blocked?" 2026-11-28
        // Wraps the map WebView in a clipped Box and crops the bottom 60dp to hide the bottom banner.
        // Clip the bottom 60dp so OpenStreetMap's bottom text banner is hidden.
        // Map tiles and map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright), available under the Open Database License (ODbL).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        // OpenStreetMap requires an app-specific User-Agent.
                        settings.userAgentString = "SakuraEventsAndroidApp/1.0 (CMPUT301)"
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        tag = map_url
                        loadUrl(map_url, headers)
                    }
                },
                update = { web_view ->
                    if (web_view.tag != map_url) {
                        web_view.tag = map_url
                        web_view.loadUrl(map_url, headers)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .height(240.dp)
                    .testTag("campsiteMapView")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Coordinates: %.4f, %.4f".format(latitude, longitude),
                color = text_color,
                fontSize = 13.sp,
                modifier = Modifier.testTag("campsiteCoordinatesText")
            )

            Button(
                onClick = {
                    val encoded_label = Uri.encode(label.ifBlank { "Campsite" })
                    val geo_uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encoded_label)")
                    val intent = Intent(Intent.ACTION_VIEW, geo_uri)
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        // Ignore if no maps app is available on the device.
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = COLOURS.DARKGREEN.colour,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("openInMapsButton")
            ) {
                Text("Open Map", fontSize = 13.sp)
            }
        }
    }
}
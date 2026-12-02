package com.example.vetpoint.ui.components

import android.view.MotionEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.example.vetpoint.ui.theme.VetPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

val FreePublicTileSource = XYTileSource(
    "OSM_Mirror",
    0,
    19,
    256,
    ".png",
    arrayOf(
        "https://tile.openstreetmap.de/"
    )
)

private data class PlaceSuggestion(
    val displayName: String,
    val shortTitle: String,
    val lat: Double,
    val lon: Double
)

private suspend fun searchPlacesNominatim(query: String): List<PlaceSuggestion> = withContext(Dispatchers.IO) {
    if (query.trim().length < 3) return@withContext emptyList()
    try {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val urlStr = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&addressdetails=1&limit=5&countrycodes=mx"
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "VetPoint_App_Academic_v1_Android")
            connectTimeout = 5000
            readTimeout = 5000
        }
        val responseText = conn.inputStream.bufferedReader().use { it.readText() }
        val jsonArray = JSONArray(responseText)
        val results = mutableListOf<PlaceSuggestion>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val fullDisplay = obj.optString("display_name", "")
            val lat = obj.optString("lat", "0").toDoubleOrNull() ?: continue
            val lon = obj.optString("lon", "0").toDoubleOrNull() ?: continue
            val shortName = fullDisplay.split(",").take(3).joinToString(", ").trim()
            if (fullDisplay.isNotBlank()) {
                results.add(
                    PlaceSuggestion(
                        displayName = fullDisplay,
                        shortTitle = shortName.ifBlank { fullDisplay },
                        lat = lat,
                        lon = lon
                    )
                )
            }
        }
        results
    } catch (_: Exception) {
        emptyList()
    }
}

@Composable
fun LocationPickerModal(
    initialLat: Double = 19.2838,
    initialLon: Double = -99.6833,
    onLocationConfirmed: (Double, Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedGeoPoint by remember { mutableStateOf(GeoPoint(initialLat, initialLon)) }
    var locationText by remember { mutableStateOf("Lat: %.4f, Lon: %.4f".format(initialLat, initialLon)) }
    var resolvedPlaceLabel by remember { mutableStateOf("") }

    var searchQuery by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var markerRef by remember { mutableStateOf<Marker?>(null) }

    LaunchedEffect(searchQuery) {
        if (searchQuery.trim().length < 3) {
            suggestions = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(450)
        suggestions = searchPlacesNominatim(searchQuery)
        isSearching = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Place, null, tint = VetPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ubicación del Consultorio", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, null)
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar calle, C.P. o lugar (ej. Tecnológico, 52140)...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = VetPrimary) },
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                suggestions = emptyList()
                            }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Limpiar")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (suggestions.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 175.dp)
                            .padding(top = 4.dp)
                    ) {
                        LazyColumn {
                            items(suggestions) { item ->
                                ListItem(
                                    headlineContent = {
                                        Text(
                                            text = item.shortTitle,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    supportingContent = {
                                        Text(
                                            text = item.displayName,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingContent = {
                                        Icon(Icons.Rounded.LocationOn, null, tint = VetPrimary)
                                    },
                                    modifier = Modifier.clickable {
                                        val targetPoint = GeoPoint(item.lat, item.lon)
                                        selectedGeoPoint = targetPoint
                                        resolvedPlaceLabel = item.shortTitle
                                        locationText = item.shortTitle
                                        searchQuery = item.shortTitle
                                        suggestions = emptyList()

                                        markerRef?.position = targetPoint
                                        mapViewRef?.controller?.animateTo(targetPoint)
                                        mapViewRef?.controller?.setZoom(16.5)
                                        mapViewRef?.invalidate()
                                    }
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "O toca directamente en el mapa para ajustar el puntero:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            MapView(ctx).apply {
                                setTileSource(FreePublicTileSource)
                                setMultiTouchControls(true)
                                controller.setZoom(15.0)
                                controller.setCenter(selectedGeoPoint)

                                val marker = Marker(this).apply {
                                    position = selectedGeoPoint
                                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                    title = "Consultorio"
                                }
                                overlays.add(marker)
                                markerRef = marker
                                mapViewRef = this

                                val touchOverlay = object : Overlay() {
                                    override fun onSingleTapConfirmed(e: MotionEvent?, mapView: MapView?): Boolean {
                                        if (e != null && mapView != null) {
                                            val proj = mapView.projection
                                            val p = proj.fromPixels(e.x.toInt(), e.y.toInt()) as GeoPoint
                                            selectedGeoPoint = p
                                            resolvedPlaceLabel = ""
                                            marker.position = p
                                            mapView.invalidate()
                                            locationText = "Coordenadas: %.4f, %.4f".format(p.latitude, p.longitude)
                                            return true
                                        }
                                        return false
                                    }
                                }
                                overlays.add(touchOverlay)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = locationText,
                    style = MaterialTheme.typography.labelSmall,
                    color = VetPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        val finalAddress = resolvedPlaceLabel.ifBlank {
                            "Ubicación en mapa (%.4f, %.4f)".format(
                                selectedGeoPoint.latitude,
                                selectedGeoPoint.longitude
                            )
                        }
                        onLocationConfirmed(selectedGeoPoint.latitude, selectedGeoPoint.longitude, finalAddress)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Check, null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Confirmar Ubicación")
                }
            }
        }
    }
}
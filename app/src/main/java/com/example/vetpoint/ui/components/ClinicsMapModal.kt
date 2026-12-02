package com.example.vetpoint.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.example.vetpoint.domain.model.Clinic
import com.example.vetpoint.ui.theme.VetEmergency
import com.example.vetpoint.ui.theme.VetEmergencyContainer
import com.example.vetpoint.ui.theme.VetPrimary
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@Composable
fun ClinicsMapModal(
    clinics: List<Clinic>,
    onSelectClinicToBook: (Clinic) -> Unit,
    onDismiss: () -> Unit
) {
    var highlightedClinic by remember { mutableStateOf<Clinic?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Cabecera
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocalHospital, null, tint = VetPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mapa de Consultorios (${clinics.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, null)
                    }
                }

                Text(
                    text = "Toca un marcador en el mapa para agendar cita directa",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Mapa interactivo con auto-encuadre de todos los consultorios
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

                                val points = mutableListOf<GeoPoint>()
                                clinics.forEachIndexed { index, clinic ->
                                    // Pequeña separación visual solo si dos clínicas tienen coordenadas idénticas
                                    val sameCoordBefore = clinics.take(index).count {
                                        kotlin.math.abs(it.latitude - clinic.latitude) < 0.0001 &&
                                                kotlin.math.abs(it.longitude - clinic.longitude) < 0.0001
                                    }
                                    val offset = sameCoordBefore * 0.0012
                                    val gp = GeoPoint(clinic.latitude + offset, clinic.longitude + offset)
                                    points.add(gp)

                                    val marker = Marker(this).apply {
                                        position = gp
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                        title = clinic.name
                                        snippet = "${clinic.address}\nHorario: ${clinic.openingTime} - ${clinic.closingTime}"

                                        setOnMarkerClickListener { m, _ ->
                                            highlightedClinic = clinic
                                            m.showInfoWindow()
                                            true
                                        }
                                    }
                                    overlays.add(marker)
                                }

                                if (points.size >= 2) {
                                    post {
                                        val box = BoundingBox.fromGeoPointsSafe(points)
                                        zoomToBoundingBox(box.increaseByScale(1.35f), true)
                                    }
                                } else {
                                    controller.setZoom(14.5)
                                    controller.setCenter(points.firstOrNull() ?: GeoPoint(19.2838, -99.6833))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tarjeta flotante cuando se selecciona un marcador
                AnimatedVisibility(visible = highlightedClinic != null) {
                    highlightedClinic?.let { clinic ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = clinic.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (clinic.isEmergency24h) {
                                        Badge(containerColor = VetEmergencyContainer) {
                                            Text("24H SOS", color = VetEmergency, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(
                                    text = clinic.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onSelectClinicToBook(clinic) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Agendar Cita en esta Clínica", fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                // Botón Cerrar
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cerrar Mapa")
                }
            }
        }
    }
}
package com.example.vetpoint.ui.screens.client

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.vetpoint.PayPalReturnBus
import com.example.vetpoint.core.utils.ImageUtils
import com.example.vetpoint.core.utils.NotificationUtils
import com.example.vetpoint.core.utils.PdfUtils
import com.example.vetpoint.core.utils.QrUtils
import com.example.vetpoint.domain.model.Appointment
import com.example.vetpoint.domain.model.AppointmentStatus
import com.example.vetpoint.domain.model.Clinic
import com.example.vetpoint.domain.model.Pet
import com.example.vetpoint.domain.model.User
import com.example.vetpoint.ui.components.BookingPaymentDialog
import com.example.vetpoint.ui.components.ChatDialog
import com.example.vetpoint.ui.components.ClinicsMapModal
import com.example.vetpoint.ui.theme.*
import com.google.firebase.firestore.FirebaseFirestore
import java.io.ByteArrayOutputStream
import java.util.Locale

private data class VaccineRecord(
    val id: String,
    val title: String,
    val dateApplied: String,
    val nextDose: String,
    val applied: Boolean
)

private fun formatMxn(amount: Double): String =
    "$${String.format(Locale("es", "MX"), "%.2f", amount)} MXN"

private fun bitmapToCompressedBase64(bitmap: Bitmap): String {
    val scaled = Bitmap.createScaledBitmap(bitmap, 480, 480, true)
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

@SuppressLint("MissingPermission")
private fun getCurrentUserLocation(context: Context): Location? {
    val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return null

    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
    return providers.mapNotNull { provider ->
        try {
            lm.getLastKnownLocation(provider)
        } catch (_: Exception) {
            null
        }
    }.minByOrNull { it.accuracy }
}

private fun calculateDistanceKm(userLoc: Location, clinicLat: Double, clinicLon: Double): Float {
    val results = FloatArray(1)
    Location.distanceBetween(userLoc.latitude, userLoc.longitude, clinicLat, clinicLon, results)
    return results[0] / 1000f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientHomeScreen(
    user: User,
    viewModel: ClientViewModel,
    onLogout: () -> Unit
) {
    val context = LocalContext.current

    LaunchedEffect(user.uid) {
        viewModel.loadData(user.uid)
    }

    val pets by viewModel.pets.collectAsState()
    val clinics by viewModel.clinics.collectAsState()
    val myAppointments by viewModel.myAppointments.collectAsState()
    val filterEmergency by viewModel.filterEmergencyOnly.collectAsState()
    val bookedSlots by viewModel.bookedSlots.collectAsState()
    val appointmentError by viewModel.appointmentError.collectAsState()
    val pendingPayPal by viewModel.pendingPayPal.collectAsState()
    val payPalReturnTimestamp by PayPalReturnBus.returnEvent.collectAsState()

    var currentTab by remember { mutableIntStateOf(0) }
    var chatFilterIndex by remember { mutableIntStateOf(0) }
    var showAddPetDialog by remember { mutableStateOf(false) }
    var selectedPetForQr by remember { mutableStateOf<Pet?>(null) }
    var petForVaccines by remember { mutableStateOf<Pet?>(null) }
    var clinicToBook by remember { mutableStateOf<Clinic?>(null) }
    var showClinicsMap by remember { mutableStateOf(false) }
    var activeChatAppt by remember { mutableStateOf<Appointment?>(null) }
    var showSosOptionsDialog by remember { mutableStateOf(false) }
    var userLocation by remember { mutableStateOf<Location?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        userLocation = getCurrentUserLocation(context)
    }

    val displayedClinics = if (filterEmergency) {
        clinics.filter { it.isEmergency24h }
    } else clinics

    fun openPdfFile(file: java.io.File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    LaunchedEffect(payPalReturnTimestamp) {
        if (payPalReturnTimestamp > 0L && pendingPayPal != null) {
            viewModel.confirmPendingPayPalBooking { _, receiptPdf ->
                Toast.makeText(context, "¡Pago con PayPal confirmado y cita agendada!", Toast.LENGTH_LONG).show()
                currentTab = 1
                if (receiptPdf != null) openPdfFile(receiptPdf, "Comprobante de Pago PayPal")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(VetPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Pets, null, tint = VetPrimary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Hola, ${user.fullName.ifBlank { "Tutor" }}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Valle de Toluca",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Rounded.Logout, contentDescription = "Cerrar Sesión")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            TabRow(
                selectedTabIndex = currentTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = VetPrimary
            ) {
                Tab(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    text = { Text("Inicio", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    text = { Text("Mis Citas (${myAppointments.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                    icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    text = { Text("Chats (${myAppointments.size})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) },
                    icon = { Icon(Icons.Rounded.Forum, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            when (currentTab) {
                // ================= PESTAÑA 0: INICIO Y DIRECTORIO =================
                0 -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item { Spacer(modifier = Modifier.height(6.dp)) }

                    // 1. URGENCIAS MÉDICAS 24H
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val loc = getCurrentUserLocation(context)
                                    if (loc != null) {
                                        userLocation = loc
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                    showSosOptionsDialog = true
                                },
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (filterEmergency) VetEmergency else VetEmergencyContainer
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (filterEmergency) 6.dp else 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(if (filterEmergency) Color.White else VetEmergency),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalHospital,
                                        contentDescription = "Urgencias",
                                        tint = if (filterEmergency) VetEmergency else Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (filterEmergency) "MOSTRANDO HOSPITALES 24H" else "URGENCIAS VETERINARIAS 24H",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (filterEmergency) Color.White else VetOnEmergencyContainer,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = "Hospitales 24H cercanos por GPS, llamada directa y rutas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (filterEmergency) Color.White.copy(alpha = 0.9f) else VetOnEmergencyContainer.copy(alpha = 0.8f)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = if (filterEmergency) Color.White else VetEmergency
                                )
                            }
                        }
                    }

                    // 2. MIS MASCOTAS
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Mis Mascotas (${pets.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = VetPrimary
                            )
                            FilledTonalButton(
                                onClick = { showAddPetDialog = true },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Registrar")
                            }
                        }
                    }

                    item {
                        if (pets.isEmpty()) {
                            OutlinedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showAddPetDialog = true },
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Rounded.Pets, null, tint = VetPrimary, modifier = Modifier.size(36.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("Sin mascotas registradas", fontWeight = FontWeight.Bold)
                                    Text("Toca aquí para dar de alta y generar su carnet QR", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(pets) { pet ->
                                    val petBitmap = remember(pet.photoBase64) {
                                        if (pet.photoBase64.isNotBlank()) ImageUtils.base64ToBitmap(pet.photoBase64) else null
                                    }

                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = VetSecondaryContainer.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .width(245.dp)
                                            .clickable { selectedPetForQr = pet }
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                if (petBitmap != null) {
                                                    Image(
                                                        bitmap = petBitmap.asImageBitmap(),
                                                        contentDescription = pet.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(46.dp)
                                                            .clip(CircleShape)
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(46.dp)
                                                            .clip(CircleShape)
                                                            .background(VetPrimary.copy(alpha = 0.15f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Rounded.Pets, null, tint = VetPrimary, modifier = Modifier.size(24.dp))
                                                    }
                                                }

                                                Spacer(modifier = Modifier.width(10.dp))

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = pet.name,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 16.sp,
                                                        color = VetOnSecondaryContainer
                                                    )
                                                    Text(
                                                        text = "${pet.species} · ${pet.breed.ifBlank { "Mixta" }}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }

                                                IconButton(onClick = { selectedPetForQr = pet }) {
                                                    Icon(Icons.Rounded.QrCode2, contentDescription = "Ver Carnet QR", tint = VetPrimary)
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))

                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                AssistChip(onClick = { selectedPetForQr = pet }, label = { Text(pet.formattedAge(), fontSize = 11.sp) })
                                                AssistChip(onClick = { selectedPetForQr = pet }, label = { Text("${pet.weightKg} kg", fontSize = 11.sp) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. DIRECTORIO DE CLÍNICAS
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (filterEmergency) "Hospitales con Guardia 24H" else "Directorio de Consultorios",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (filterEmergency) VetEmergency else VetPrimary
                            )
                            FilledTonalButton(
                                onClick = { showClinicsMap = true },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.Map, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ver en Mapa", fontSize = 12.sp)
                            }
                        }
                    }

                    if (displayedClinics.isEmpty()) {
                        item {
                            Text(
                                text = "No se encontraron clínicas disponibles en este momento.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(displayedClinics) { clinic ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(clinic.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                        if (clinic.isEmergency24h) {
                                            Badge(containerColor = VetEmergencyContainer) {
                                                Text("24H SOS", color = VetEmergency, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.LocationOn, null, tint = VetPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(clinic.address, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Horario: ${clinic.openingTime} - ${clinic.closingTime} · Tel: ${clinic.phone}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (clinic.services.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Servicios desde ${formatMxn(clinic.services.minOf { it.price })}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = VetPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            if (pets.isEmpty()) {
                                                Toast.makeText(context, "Registra al menos una mascota antes de agendar.", Toast.LENGTH_SHORT).show()
                                            } else {
                                                clinicToBook = clinic
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Agendar Cita y Pagar")
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }

                // ================= PESTAÑA 1: MIS CITAS, TICKETS PDF Y REEMBOLSOS =================
                1 -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Historial de Citas, Comprobantes y Reembolsos",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = VetPrimary
                        )
                    }

                    if (myAppointments.isEmpty()) {
                        item {
                            OutlinedCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Rounded.EventBusy, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(40.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Aún no tienes citas agendadas", fontWeight = FontWeight.SemiBold)
                                    Text("Tus reservaciones y tickets PDF aparecerán aquí.", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    } else {
                        items(myAppointments) { appt ->
                            val petName = pets.find { it.id == appt.petId }?.name ?: "Mascota"
                            val clinicName = clinics.find { it.id == appt.clinicId }?.name ?: "Clínica Veterinaria"

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${appt.date} · ${appt.timeSlot} hrs",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = VetPrimary
                                        )
                                        Text(
                                            text = appt.status.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = when (appt.status) {
                                                AppointmentStatus.CONFIRMADA -> Color(0xFF00796B)
                                                AppointmentStatus.COMPLETADA -> Color(0xFF1E88E5)
                                                AppointmentStatus.CANCELADA -> Color(0xFFD32F2F)
                                                else -> Color(0xFFE65100)
                                            }
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Paciente: $petName · ${appt.serviceName}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Importe: ${formatMxn(appt.servicePrice)} · ${appt.paymentMethod} (${appt.paymentStatus})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when (appt.paymentStatus) {
                                            "PAGADO" -> Color(0xFF00796B)
                                            "REEMBOLSADO", "CANCELADO" -> Color(0xFFD32F2F)
                                            else -> Color(0xFFE65100)
                                        },
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    if (appt.notes.isNotBlank()) {
                                        Text("Motivo: ${appt.notes}", style = MaterialTheme.typography.bodySmall)
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                val folio = appt.paymentFolio.ifBlank { "VP-${appt.id.take(6).uppercase()}" }
                                                val pdfFile = PdfUtils.generatePaymentReceiptPdf(
                                                    context = context,
                                                    folio = folio,
                                                    clinicName = clinicName,
                                                    clientName = user.fullName,
                                                    petName = petName,
                                                    serviceName = appt.serviceName,
                                                    amount = appt.servicePrice,
                                                    paymentMethod = appt.paymentMethod,
                                                    paymentStatus = appt.paymentStatus,
                                                    appointmentDate = appt.date,
                                                    timeSlot = appt.timeSlot
                                                )
                                                if (pdfFile != null) {
                                                    openPdfFile(pdfFile, "Abrir Ticket de Pago PDF")
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.ReceiptLong, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Ticket PDF", fontSize = 12.sp)
                                        }

                                        Button(
                                            onClick = { activeChatAppt = appt },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Chat, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Chat Clínica", fontSize = 12.sp)
                                        }
                                    }

                                    if (appt.status == AppointmentStatus.COMPLETADA ||
                                        appt.status == AppointmentStatus.PENDIENTE ||
                                        appt.status == AppointmentStatus.CONFIRMADA
                                    ) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (appt.status == AppointmentStatus.COMPLETADA) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val pet = pets.find { it.id == appt.petId }
                                                        val pdfFile = PdfUtils.generatePrescriptionPdf(
                                                            context = context,
                                                            clinicName = clinicName,
                                                            vetName = appt.vetName.ifBlank { "Médico Tratante" },
                                                            license = appt.vetLicense.ifBlank { "Verificada en VetPoint" },
                                                            petName = pet?.name ?: petName,
                                                            species = pet?.species ?: "Canino",
                                                            weightKg = pet?.weightKg ?: 1.0,
                                                            diagnosis = appt.diagnosis.ifBlank { "Consulta Concluida" },
                                                            prescription = appt.prescription.ifBlank { "Tratamiento registrado en el expediente clínico digital." }
                                                        )
                                                        if (pdfFile != null) openPdfFile(pdfFile, "Abrir Receta PDF")
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Receta PDF", fontSize = 12.sp)
                                                }
                                            }

                                            if (appt.status == AppointmentStatus.PENDIENTE || appt.status == AppointmentStatus.CONFIRMADA) {
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.cancelAppointmentWithRefund(appt) { refunded ->
                                                            if (refunded) {
                                                                NotificationUtils.showNotification(
                                                                    context = context,
                                                                    title = "Reembolso Procesado · VetPoint",
                                                                    message = "Se reembolsaron ${formatMxn(appt.servicePrice)} a ${appt.paymentMethod}."
                                                                )
                                                                Toast.makeText(context, "Cita cancelada y reembolso de ${formatMxn(appt.servicePrice)} procesado", Toast.LENGTH_LONG).show()
                                                            } else {
                                                                Toast.makeText(context, "Cita cancelada correctamente", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(
                                                        text = if (appt.paymentStatus == "PAGADO") "Cancelar / Reembolso" else "Cancelar Cita",
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }

                // ================= PESTAÑA 2: BANDEJA DE CHATS POR ESTADO =================
                2 -> {
                    val activeChats = remember(myAppointments) {
                        myAppointments.filter { it.status == AppointmentStatus.PENDIENTE || it.status == AppointmentStatus.CONFIRMADA }
                    }
                    val completedChats = remember(myAppointments) {
                        myAppointments.filter { it.status == AppointmentStatus.COMPLETADA }
                    }
                    val cancelledChats = remember(myAppointments) {
                        myAppointments.filter { it.status == AppointmentStatus.CANCELADA }
                    }

                    val displayedChats = when (chatFilterIndex) {
                        0 -> activeChats
                        1 -> completedChats
                        else -> cancelledChats
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Mis Conversaciones con Veterinarias", fontWeight = FontWeight.Bold, color = VetPrimary, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = chatFilterIndex == 0,
                                    onClick = { chatFilterIndex = 0 },
                                    label = { Text("En curso (${activeChats.size})", fontSize = 12.sp) }
                                )
                                FilterChip(
                                    selected = chatFilterIndex == 1,
                                    onClick = { chatFilterIndex = 1 },
                                    label = { Text("Completados (${completedChats.size})", fontSize = 12.sp) }
                                )
                                FilterChip(
                                    selected = chatFilterIndex == 2,
                                    onClick = { chatFilterIndex = 2 },
                                    label = { Text("Cancelados (${cancelledChats.size})", fontSize = 12.sp) }
                                )
                            }
                        }
                        if (displayedChats.isEmpty()) {
                            item {
                                OutlinedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "No hay conversaciones en este apartado.",
                                        color = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            }
                        } else {
                            items(displayedChats) { appt ->
                                val cName = clinics.find { it.id == appt.clinicId }?.name ?: "Clínica Veterinaria"
                                val pName = pets.find { it.id == appt.petId }?.name ?: "Mascota"
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { activeChatAppt = appt }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(VetPrimary.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Forum, null, tint = VetPrimary)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("$pName · ${appt.serviceName} (${appt.date})", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Rounded.ChevronRight, null, tint = VetPrimary)
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }

    // ================= MODAL PERSISTENTE DE CONFIRMACIÓN DE PAYPAL =================
    if (pendingPayPal != null) {
        val pending = pendingPayPal!!
        Dialog(onDismissRequest = { viewModel.setPendingPayPalBooking(null) }) {
            Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.AccountBalanceWallet, null, tint = Color(0xFF003087), modifier = Modifier.size(42.dp))
                    Text("Pago en PayPal Sandbox", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF003087))
                    Text(
                        text = "Servicio: ${pending.serviceName} para ${pending.petName}\nMonto: ${formatMxn(pending.servicePrice)}\n\nUna vez autorizado en PayPal, pulsa el botón inferior para registrar tu cita y generar tu Ticket PDF.",
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            viewModel.confirmPendingPayPalBooking { _, receiptPdf ->
                                Toast.makeText(context, "¡Cita confirmada con PayPal!", Toast.LENGTH_LONG).show()
                                currentTab = 1
                                if (receiptPdf != null) openPdfFile(receiptPdf, "Comprobante de Pago PayPal")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF006A60)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Confirmar Pago y Generar Ticket", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { viewModel.setPendingPayPalBooking(null) }) {
                        Text("Cancelar operación", color = VetEmergency)
                    }
                }
            }
        }
    }

    // ================= MODAL INTELIGENTE DE URGENCIAS 24H POR CERCANÍA GPS =================
    if (showSosOptionsDialog) {
        val rawEmergencyClinics = clinics.filter { it.isEmergency24h }.ifEmpty { clinics }
        val sortedEmergencyClinics = remember(rawEmergencyClinics, userLocation) {
            val loc = userLocation
            if (loc != null) {
                rawEmergencyClinics
                    .map { c -> c to calculateDistanceKm(loc, c.latitude, c.longitude) }
                    .sortedBy { it.second }
            } else {
                rawEmergencyClinics.map { c -> c to null }
            }
        }

        Dialog(onDismissRequest = { showSosOptionsDialog = false }) {
            Card(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.LocalHospital, null, tint = VetEmergency, modifier = Modifier.size(40.dp))
                    Text("Urgencias Veterinarias 24H", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = VetEmergency)
                    Text(
                        text = if (userLocation != null)
                            "Hospitales de guardia ordenados del más cercano a tu ubicación GPS:"
                        else
                            "Selecciona el hospital de guardia 24H para llamar o trazar ruta GPS:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(sortedEmergencyClinics.indices.toList()) { idx ->
                            val (hosp, distanceKm) = sortedEmergencyClinics[idx]
                            val isNearest = idx == 0 && distanceKm != null

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isNearest) VetEmergencyContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = hosp.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (distanceKm != null) {
                                            Badge(
                                                containerColor = if (isNearest) VetEmergency else VetPrimary
                                            ) {
                                                Text(
                                                    text = if (isNearest) "MÁS CERCANO · %.1f km".format(distanceKm) else "%.1f km".format(distanceKm),
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = hosp.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                showSosOptionsDialog = false
                                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${hosp.phone}"))
                                                context.startActivity(dialIntent)
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = VetEmergency),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Call, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Llamar", fontSize = 12.sp)
                                        }

                                        FilledTonalButton(
                                            onClick = {
                                                showSosOptionsDialog = false
                                                val geoUri = Uri.parse("geo:${hosp.latitude},${hosp.longitude}?q=${hosp.latitude},${hosp.longitude}(${Uri.encode(hosp.name)})")
                                                context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Directions, null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Ruta GPS", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.toggleEmergencyFilter()
                            showSosOptionsDialog = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.FilterAlt, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (filterEmergency) "Mostrar Todas las Clínicas" else "Filtrar Hospitales 24H en Lista")
                    }

                    TextButton(onClick = { showSosOptionsDialog = false }) {
                        Text("Cerrar")
                    }
                }
            }
        }
    }

    // ================= CHAT EN TIEMPO REAL CON LA VETERINARIA =================
    if (activeChatAppt != null) {
        val appt = activeChatAppt!!
        val clinicName = clinics.find { it.id == appt.clinicId }?.name ?: "Clínica Veterinaria"
        ChatDialog(
            chatId = "cita_${appt.id}",
            title = clinicName,
            subtitle = "Consulta: ${appt.serviceName} (${appt.date})",
            currentUserUid = user.uid,
            currentUserName = user.fullName,
            onDismiss = { activeChatAppt = null }
        )
    }

    // ================= AGENDAR CITA + CALENDARIO + PAGO VALIDADO =================
    if (clinicToBook != null) {
        val clinic = clinicToBook!!
        BookingPaymentDialog(
            clinic = clinic,
            user = user,
            pets = pets,
            bookedSlots = bookedSlots,
            appointmentError = appointmentError,
            onDateChanged = { dateKey -> viewModel.loadBookedSlots(clinic.id, dateKey) },
            onConfirmBooking = { pet, srv, dateKey, slot, notes, methodLabel, statusStr, folio ->
                if (methodLabel.startsWith("PayPal") && statusStr == "PENDING_EXTERNAL") {
                    viewModel.setPendingPayPalBooking(
                        PendingPayPalBooking(
                            clinicId = clinic.id,
                            clinicName = clinic.name,
                            clientUid = user.uid,
                            clientName = user.fullName,
                            petId = pet.id,
                            petName = pet.name,
                            serviceName = srv.name,
                            servicePrice = srv.price,
                            dateKey = dateKey,
                            timeSlot = slot,
                            notes = notes
                        )
                    )
                    clinicToBook = null
                } else {
                    viewModel.scheduleAppointmentWithPayment(
                        clinicId = clinic.id,
                        clientUid = user.uid,
                        petId = pet.id,
                        serviceName = srv.name,
                        servicePrice = srv.price,
                        paymentMethod = methodLabel,
                        paymentStatus = statusStr,
                        paymentFolio = folio,
                        date = dateKey,
                        timeSlot = slot,
                        notes = notes,
                        onSuccess = {
                            NotificationUtils.showNotification(
                                context = context,
                                title = "Cita Confirmada · VetPoint",
                                message = "${pet.name} el $dateKey a las $slot hrs en ${clinic.name}."
                            )
                            val receiptPdf = PdfUtils.generatePaymentReceiptPdf(
                                context = context,
                                folio = folio,
                                clinicName = clinic.name,
                                clientName = user.fullName,
                                petName = pet.name,
                                serviceName = srv.name,
                                amount = srv.price,
                                paymentMethod = methodLabel,
                                paymentStatus = statusStr,
                                appointmentDate = dateKey,
                                timeSlot = slot
                            )
                            Toast.makeText(context, "¡Cita reservada! Folio: $folio", Toast.LENGTH_LONG).show()
                            clinicToBook = null
                            if (receiptPdf != null) {
                                openPdfFile(receiptPdf, "Comprobante de Pago VetPoint")
                            }
                        }
                    )
                }
            },
            onDismiss = {
                clinicToBook = null
                viewModel.clearAppointmentError()
            }
        )
    }

    // ================= DIÁLOGO: REGISTRAR MASCOTA (CÁMARA + GALERÍA + AÑOS/MESES) =================
    if (showAddPetDialog) {
        val speciesList = listOf("Perro", "Gato", "Ave", "Conejo", "Exótico")
        var selectedSpecies by remember { mutableStateOf("") }
        var petName by remember { mutableStateOf("") }
        var breed by remember { mutableStateOf("") }
        var yearsText by remember { mutableStateOf("") }
        var monthsText by remember { mutableStateOf("") }
        var weightText by remember { mutableStateOf("") }
        var photoBase64 by remember { mutableStateOf("") }

        val galleryLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) {
                ImageUtils.uriToBase64(context, uri)?.let { photoBase64 = it }
            }
        }

        val cameraLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicturePreview()
        ) { bitmap ->
            if (bitmap != null) {
                photoBase64 = bitmapToCompressedBase64(bitmap)
            }
        }

        val cameraPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) cameraLauncher.launch(null)
            else Toast.makeText(context, "Activa el permiso de cámara para tomar foto", Toast.LENGTH_SHORT).show()
        }

        val previewBitmap = remember(photoBase64) {
            if (photoBase64.isNotBlank()) ImageUtils.base64ToBitmap(photoBase64) else null
        }

        Dialog(onDismissRequest = { showAddPetDialog = false }) {
            Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Nueva Mascota", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewBitmap != null) {
                            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Icon(Icons.Rounded.Pets, null, tint = VetPrimary, modifier = Modifier.size(34.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    cameraLauncher.launch(null)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cámara", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Galería", fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(speciesList) { species ->
                            FilterChip(selected = selectedSpecies == species, onClick = { selectedSpecies = species }, label = { Text(species, fontSize = 12.sp) })
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(value = petName, onValueChange = { petName = it }, label = { Text("Nombre de la mascota") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(value = breed, onValueChange = { breed = it }, label = { Text("Raza") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = yearsText,
                            onValueChange = { yearsText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Años") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = monthsText,
                            onValueChange = { monthsText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Meses") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = { Text("Peso (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            val years = yearsText.toIntOrNull() ?: 0
                            val months = monthsText.toIntOrNull() ?: 0
                            val weight = weightText.toDoubleOrNull() ?: 3.0
                            if (petName.isNotBlank() && selectedSpecies.isNotBlank()) {
                                viewModel.registerPet(user.uid, petName, selectedSpecies, breed, years, months, weight, photoBase64) {
                                    showAddPetDialog = false
                                }
                            } else {
                                Toast.makeText(context, "Elige especie y nombre", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Guardar y Generar QR") }
                }
            }
        }
    }

    // ================= DIÁLOGO: CARNET QR + EDICIÓN COMPLETA Y FOTO + VACUNAS =================
    if (selectedPetForQr != null) {
        val pet = selectedPetForQr!!
        val qrBitmap = remember(pet.qrCodePayload) { QrUtils.generateQrBitmap(pet.qrCodePayload, 600) }
        var editName by remember(pet) { mutableStateOf(pet.name) }
        var editSpecies by remember(pet) { mutableStateOf(pet.species) }
        var editBreed by remember(pet) { mutableStateOf(pet.breed) }
        var editYears by remember(pet) { mutableStateOf(pet.ageYears.toString()) }
        var editMonths by remember(pet) { mutableStateOf(pet.ageMonths.toString()) }
        var editWeight by remember(pet) { mutableStateOf(pet.weightKg.toString()) }
        var editPhotoBase64 by remember(pet) { mutableStateOf(pet.photoBase64) }

        val editGalleryLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) {
                ImageUtils.uriToBase64(context, uri)?.let { editPhotoBase64 = it }
            }
        }

        val editCameraLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicturePreview()
        ) { bitmap ->
            if (bitmap != null) {
                editPhotoBase64 = bitmapToCompressedBase64(bitmap)
            }
        }

        val editCameraPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) editCameraLauncher.launch(null)
            else Toast.makeText(context, "Activa el permiso de cámara para tomar foto", Toast.LENGTH_SHORT).show()
        }

        val currentPhotoBitmap = remember(editPhotoBase64) {
            if (editPhotoBase64.isNotBlank()) ImageUtils.base64ToBitmap(editPhotoBase64) else null
        }

        Dialog(onDismissRequest = { selectedPetForQr = null }) {
            Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("Carnet Digital · ${pet.name}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = VetPrimary)
                        Text("${pet.species} · ${pet.breed.ifBlank { "Raza mixta" }} · ${pet.formattedAge()}", style = MaterialTheme.typography.bodySmall)
                    }

                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (currentPhotoBitmap != null) {
                                Image(
                                    bitmap = currentPhotoBitmap.asImageBitmap(),
                                    contentDescription = "Foto mascota",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(96.dp).clip(RoundedCornerShape(14.dp))
                                )
                            }
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "QR",
                                    modifier = Modifier.size(120.dp).clip(RoundedCornerShape(12.dp))
                                )
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                        editCameraLauncher.launch(null)
                                    } else {
                                        editCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tomar Foto", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { editGalleryLauncher.launch("image/*") },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cambiar Foto", fontSize = 12.sp)
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Nombre") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editSpecies,
                                onValueChange = { editSpecies = it },
                                label = { Text("Especie") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = editBreed,
                                onValueChange = { editBreed = it },
                                label = { Text("Raza") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = editYears,
                                onValueChange = { editYears = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Años") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = editMonths,
                                onValueChange = { editMonths = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Meses") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = editWeight,
                            onValueChange = { editWeight = it },
                            label = { Text("Peso (kg)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val y = editYears.toIntOrNull() ?: pet.ageYears
                                    val m = editMonths.toIntOrNull() ?: pet.ageMonths
                                    val w = editWeight.toDoubleOrNull() ?: pet.weightKg
                                    viewModel.updatePetDetails(
                                        pet = pet,
                                        name = editName,
                                        species = editSpecies,
                                        breed = editBreed,
                                        ageYears = y,
                                        ageMonths = m,
                                        weight = w,
                                        photoBase64 = editPhotoBase64
                                    ) {
                                        Toast.makeText(context, "Datos de ${editName.ifBlank { pet.name }} actualizados", Toast.LENGTH_SHORT).show()
                                        selectedPetForQr = null
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                                modifier = Modifier.weight(1.1f)
                            ) { Text("Guardar", fontSize = 12.sp, maxLines = 1) }

                            FilledTonalButton(
                                onClick = {
                                    selectedPetForQr = null
                                    petForVaccines = pet
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Vaccines, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Vacunas", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = {
                                viewModel.deletePet(pet.id) {
                                    Toast.makeText(context, "Mascota eliminada", Toast.LENGTH_SHORT).show()
                                    selectedPetForQr = null
                                }
                            }) { Text("Eliminar Mascota", color = VetEmergency) }

                            TextButton(onClick = { selectedPetForQr = null }) { Text("Cerrar") }
                        }
                    }
                }
            }
        }
    }

    // ================= DIÁLOGO: CARTILLA DE VACUNACIÓN SINCRONIZADA (SIN COSTOS) =================
    if (petForVaccines != null) {
        val vPet = petForVaccines!!
        var records by remember(vPet.id) { mutableStateOf<List<VaccineRecord>>(emptyList()) }

        LaunchedEffect(vPet.id) {
            FirebaseFirestore.getInstance()
                .collection("mascotas")
                .document(vPet.id)
                .collection("vacunas")
                .addSnapshotListener { snap, _ ->
                    if (snap != null) {
                        records = snap.documents.map { d ->
                            val appliedDate = d.getString("appliedDate") ?: ""
                            val nextDose = d.getString("nextDoseDate") ?: ""
                            val vetLabel = d.getString("vetName")?.takeIf { it.isNotBlank() }?.let { " · Dr(a). $it" } ?: ""
                            VaccineRecord(
                                id = d.id,
                                title = d.getString("vaccineName") ?: "Vacuna",
                                dateApplied = appliedDate.ifBlank { "Pendiente" } + vetLabel,
                                nextDose = nextDose,
                                applied = d.getBoolean("applied") ?: true
                            )
                        }
                    }
                }
        }

        val appliedCount = records.count { it.applied }

        Dialog(onDismissRequest = { petForVaccines = null }) {
            Card(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.78f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cartilla de Vacunación · ${vPet.name}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = VetPrimary)
                            Text("Aplicadas: $appliedCount de ${records.size} registradas", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { petForVaccines = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (records.isEmpty()) {
                            item {
                                OutlinedCard(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "Aún no hay vacunas registradas en la cartilla de ${vPet.name}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            items(records, key = { it.id }) { itemRec ->
                                Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (itemRec.applied) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = if (itemRec.applied) Color(0xFF00796B) else Color(0xFFE65100),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(itemRec.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text("Fecha aplicada: ${itemRec.dateApplied}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            if (itemRec.nextDose.isNotBlank()) {
                                                Text("Próxima dosis: ${itemRec.nextDose}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = VetPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ================= MODAL: MAPA DE CONSULTORIOS =================
    if (showClinicsMap) {
        ClinicsMapModal(
            clinics = displayedClinics,
            onSelectClinicToBook = { clinicSelected ->
                showClinicsMap = false
                if (pets.isEmpty()) {
                    Toast.makeText(context, "Registra al menos una mascota antes de agendar.", Toast.LENGTH_SHORT).show()
                } else {
                    clinicToBook = clinicSelected
                }
            },
            onDismiss = { showClinicsMap = false }
        )
    }
}
package com.example.vetpoint.ui.screens.vet

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.example.vetpoint.core.utils.PdfUtils
import com.example.vetpoint.core.utils.QrUtils
import com.example.vetpoint.domain.model.Appointment
import com.example.vetpoint.domain.model.AppointmentStatus
import com.example.vetpoint.domain.model.ClinicService
import com.example.vetpoint.domain.model.Pet
import com.example.vetpoint.domain.model.User
import com.example.vetpoint.ui.components.ChatDialog
import com.example.vetpoint.ui.theme.VetEmergency
import com.example.vetpoint.ui.theme.VetPrimary
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun formatVetMxn(amount: Double): String =
    "$${String.format(Locale("es", "MX"), "%.2f", amount)} MXN"

private data class VetVaccineItem(
    val id: String = "",
    val vaccineName: String = "",
    val appliedDate: String = "",
    val nextDoseDate: String = "",
    val applied: Boolean = true,
    val vetName: String = "",
    val clinicName: String = ""
)

private fun openDateSelector(
    context: Context,
    initialDate: String,
    onPicked: (String) -> Unit
) {
    val cal = Calendar.getInstance()
    val parts = initialDate.split("-")
    if (parts.size == 3) {
        val y = parts[0].toIntOrNull()
        val m = parts[1].toIntOrNull()
        val d = parts[2].toIntOrNull()
        if (y != null && m != null && d != null) {
            cal.set(y, (m - 1).coerceIn(0, 11), d.coerceIn(1, 28))
        }
    }
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val formatted = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
            onPicked(formatted)
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VetHomeScreen(
    user: User,
    viewModel: VetViewModel,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val firestore = remember { FirebaseFirestore.getInstance() }
    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    LaunchedEffect(user.clinicId, user.uid) {
        if (user.clinicId.isNotBlank()) {
            viewModel.loadClinicData(user.clinicId, user.uid)
        }
    }

    val appointments by viewModel.filteredAppointments.collectAsState()
    val allAppointments by viewModel.allAppointments.collectAsState()
    val timeFilter by viewModel.timeFilter.collectAsState()
    val statusFilter by viewModel.statusFilter.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val clinic by viewModel.clinic.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var chatFilterIndex by remember { mutableIntStateOf(0) }
    var showPdfDialog by remember { mutableStateOf(false) }
    var selectedAppointmentForDetail by remember { mutableStateOf<Appointment?>(null) }
    var scannedPetModal by remember { mutableStateOf<Pet?>(null) }
    var petForVaccination by remember { mutableStateOf<Pet?>(null) }
    var linkedAppointmentForVaccination by remember { mutableStateOf<Appointment?>(null) }
    var prefilledPet by remember { mutableStateOf<Pet?>(null) }
    var targetAppointmentForRecipe by remember { mutableStateOf<Appointment?>(null) }
    var activeChatAppt by remember { mutableStateOf<Appointment?>(null) }

    val scanner = remember { GmsBarcodeScanning.getClient(context) }

    fun launchQrScanner(onResult: (String) -> Unit) {
        scanner.startScan()
            .addOnSuccessListener { barcode ->
                val rawValue = barcode.rawValue ?: ""
                if (rawValue.isNotBlank()) onResult(rawValue)
            }
            .addOnFailureListener {
                Toast.makeText(context, "No se pudo leer el código: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(VetPrimary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.MedicalServices, null, tint = VetPrimary, modifier = Modifier.size(22.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(user.fullName.ifBlank { "Dr. Veterinario" }, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    text = clinic?.name ?: "Cédula: ${user.professionalLicense.ifBlank { "En trámite" }}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onLogout) {
                            Icon(Icons.Rounded.Logout, contentDescription = "Cerrar Sesión")
                        }
                    }
                )
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Agenda (${appointments.size})", fontSize = 12.sp) },
                        icon = { Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Chats (${allAppointments.size})", fontSize = 12.sp) },
                        icon = { Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Clínica y Precios", fontSize = 12.sp) },
                        icon = { Icon(Icons.Rounded.Storefront, null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            // ================= PESTAÑA 0: AGENDA MÉDICA Y OPERACIÓN =================
            0 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(modifier = Modifier.height(4.dp)) }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    launchQrScanner { raw ->
                                        coroutineScope.launch {
                                            val pet = viewModel.fetchPetDetails(raw)
                                            if (pet != null) scannedPetModal = pet
                                            else Toast.makeText(context, "Paciente no encontrado", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Rounded.QrCodeScanner, null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escanear Placa", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    prefilledPet = null
                                    targetAppointmentForRecipe = allAppointments.firstOrNull { it.status == AppointmentStatus.COMPLETADA || it.status == AppointmentStatus.CONFIRMADA }
                                    showPdfDialog = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Emitir Receta", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            label = { Text("Buscar cita por servicio, fecha o notas...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = timeFilter == TimeFilter.TODAS, onClick = { viewModel.setTimeFilter(TimeFilter.TODAS) }, label = { Text("Todas") })
                                FilterChip(selected = timeFilter == TimeFilter.HOY, onClick = { viewModel.setTimeFilter(TimeFilter.HOY) }, label = { Text("Hoy") })
                                FilterChip(selected = timeFilter == TimeFilter.ESTE_MES, onClick = { viewModel.setTimeFilter(TimeFilter.ESTE_MES) }, label = { Text("Este Mes") })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = statusFilter == AppointmentStatus.PENDIENTE, onClick = { viewModel.setStatusFilter(AppointmentStatus.PENDIENTE) }, label = { Text("Pendientes") })
                                FilterChip(selected = statusFilter == AppointmentStatus.CONFIRMADA, onClick = { viewModel.setStatusFilter(AppointmentStatus.CONFIRMADA) }, label = { Text("Confirmadas") })
                                FilterChip(selected = statusFilter == AppointmentStatus.COMPLETADA, onClick = { viewModel.setStatusFilter(AppointmentStatus.COMPLETADA) }, label = { Text("Completadas") })
                            }
                        }
                    }

                    if (appointments.isEmpty()) {
                        item {
                            OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Rounded.EventAvailable, null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(36.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("No hay citas con los filtros seleccionados", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        items(appointments) { appt ->
                            val isCancelled = appt.status == AppointmentStatus.CANCELADA
                            val canCollectCash = !isCancelled && appt.paymentStatus == "PENDIENTE"

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedAppointmentForDetail = appt }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${appt.date} · ${appt.timeSlot} hrs", fontWeight = FontWeight.Bold, fontSize = 14.sp)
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

                                    Text("${appt.serviceName} · ${formatVetMxn(appt.servicePrice)}", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                                        Icon(Icons.Rounded.Payments, null, tint = VetPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Pago: ${appt.paymentMethod} (${appt.paymentStatus})",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when (appt.paymentStatus) {
                                                "PAGADO" -> Color(0xFF00796B)
                                                "REEMBOLSADO", "CANCELADO" -> Color(0xFFD32F2F)
                                                else -> Color(0xFFE65100)
                                            }
                                        )
                                    }

                                    if (appt.notes.isNotBlank()) {
                                        Text("Motivo: ${appt.notes}", style = MaterialTheme.typography.bodySmall)
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (appt.status == AppointmentStatus.PENDIENTE) {
                                            Button(
                                                onClick = { viewModel.updateStatus(appt.id, AppointmentStatus.CONFIRMADA) },
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00796B)),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Confirmar", fontSize = 11.sp) }
                                        }
                                        if (appt.status == AppointmentStatus.CONFIRMADA) {
                                            Button(
                                                onClick = { viewModel.updateStatus(appt.id, AppointmentStatus.COMPLETADA) },
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5)),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Completar", fontSize = 11.sp) }
                                        }
                                        if (canCollectCash) {
                                            FilledTonalButton(
                                                onClick = {
                                                    viewModel.markAppointmentPaid(appt)
                                                    Toast.makeText(context, "Cobro marcado como PAGADO", Toast.LENGTH_SHORT).show()
                                                },
                                                shape = RoundedCornerShape(8.dp)
                                            ) { Text("Cobrar", fontSize = 11.sp) }
                                        }
                                        if (appt.status == AppointmentStatus.PENDIENTE || appt.status == AppointmentStatus.CONFIRMADA) {
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.cancelAppointmentByVet(appt)
                                                    Toast.makeText(context, "Cita cancelada", Toast.LENGTH_SHORT).show()
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = VetEmergency)
                                            ) { Text("Cancelar", fontSize = 11.sp) }
                                        }
                                        IconButton(onClick = { activeChatAppt = appt }) {
                                            Icon(Icons.Rounded.Chat, contentDescription = "Chat con Cliente", tint = VetPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(20.dp)) }
                }
            }

            // ================= PESTAÑA 1: BANDEJA DE CHATS POR ESTADO =================
            1 -> {
                val activeChats = remember(allAppointments) {
                    allAppointments.filter { it.status == AppointmentStatus.PENDIENTE || it.status == AppointmentStatus.CONFIRMADA }
                }
                val completedChats = remember(allAppointments) {
                    allAppointments.filter { it.status == AppointmentStatus.COMPLETADA }
                }
                val cancelledChats = remember(allAppointments) {
                    allAppointments.filter { it.status == AppointmentStatus.CANCELADA }
                }

                val displayedChats = when (chatFilterIndex) {
                    0 -> activeChats
                    1 -> completedChats
                    else -> cancelledChats
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("Bandeja de Chats con Tutores", fontWeight = FontWeight.Bold, color = VetPrimary, fontSize = 16.sp)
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
                                        Text(appt.serviceName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Cita: ${appt.date} · ${appt.timeSlot} hrs", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Rounded.ChevronRight, null, tint = VetPrimary)
                                }
                            }
                        }
                    }
                }
            }

            // ================= PESTAÑA 2: INGRESOS, CONFIGURACIÓN DE CLÍNICA Y SERVICIOS =================
            2 -> {
                val paidAppointments = remember(allAppointments) {
                    allAppointments.filter { it.paymentStatus == "PAGADO" }
                }
                val totalClinicRevenue = paidAppointments.sumOf { it.servicePrice }
                val payPalClinicRevenue = paidAppointments
                    .filter { it.paymentMethod.startsWith("PayPal", ignoreCase = true) }
                    .sumOf { it.servicePrice }
                val cardClinicRevenue = paidAppointments
                    .filter { it.paymentMethod.contains("Tarjeta", ignoreCase = true) }
                    .sumOf { it.servicePrice }
                val cashClinicRevenue = paidAppointments
                    .filter { it.paymentMethod.contains("Efectivo", ignoreCase = true) }
                    .sumOf { it.servicePrice }

                val currentClinic = clinic
                var openTime by remember(currentClinic) { mutableStateOf(currentClinic?.openingTime ?: "08:00") }
                var closeTime by remember(currentClinic) { mutableStateOf(currentClinic?.closingTime ?: "20:00") }
                var phoneText by remember(currentClinic) { mutableStateOf(currentClinic?.phone ?: "7221000000") }
                var emergency24h by remember(currentClinic) { mutableStateOf(currentClinic?.isEmergency24h ?: false) }

                val suggestedDefaults = listOf(
                    ClinicService("Consulta Médica General", 350.0),
                    ClinicService("Vacunación Múltiple", 450.0),
                    ClinicService("Desparasitación Integral", 250.0),
                    ClinicService("Estética y Baño Medicado", 400.0),
                    ClinicService("Urgencia Veterinaria 24H", 650.0)
                )

                var serviceList by remember(currentClinic) {
                    mutableStateOf(
                        if (!currentClinic?.services.isNullOrEmpty()) currentClinic!!.services
                        else suggestedDefaults
                    )
                }

                var customServiceName by remember { mutableStateOf("") }
                var customServicePrice by remember { mutableStateOf("") }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text("Ingresos por Método de Pago", fontWeight = FontWeight.Bold, color = VetPrimary, fontSize = 16.sp)
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = VetPrimary.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Total Cobrado: ${formatVetMxn(totalClinicRevenue)}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = VetPrimary)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("PayPal:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(formatVetMxn(payPalClinicRevenue), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Tarjeta:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(formatVetMxn(cardClinicRevenue), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Efectivo:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(formatVetMxn(cashClinicRevenue), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    item {
                        Text("Horarios y Atención de Urgencias", fontWeight = FontWeight.Bold, color = VetPrimary, fontSize = 16.sp)
                    }

                    item {
                        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = openTime,
                                        onValueChange = { openTime = it },
                                        label = { Text("Apertura (HH:mm)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = closeTime,
                                        onValueChange = { closeTime = it },
                                        label = { Text("Cierre (HH:mm)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = phoneText,
                                    onValueChange = { phoneText = it },
                                    label = { Text("Teléfono de Urgencias / Contacto") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Servicio de Urgencias 24 Horas", fontWeight = FontWeight.SemiBold)
                                    Switch(checked = emergency24h, onCheckedChange = { emergency24h = it })
                                }
                            }
                        }
                    }

                    item {
                        Text("Catálogo de Servicios y Precios (MXN)", fontWeight = FontWeight.Bold, color = VetPrimary, fontSize = 16.sp)
                        Text("Edita los precios sugeridos o agrega servicios personalizados:", style = MaterialTheme.typography.bodySmall)
                    }

                    items(serviceList.indices.toList()) { idx ->
                        val itemService = serviceList[idx]
                        Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(itemService.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = itemService.price.toString(),
                                    onValueChange = { newVal ->
                                        val parsed = newVal.toDoubleOrNull() ?: 0.0
                                        serviceList = serviceList.toMutableList().also {
                                            it[idx] = itemService.copy(price = parsed)
                                        }
                                    },
                                    label = { Text("$ MXN") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.width(105.dp)
                                )
                                IconButton(onClick = {
                                    serviceList = serviceList.toMutableList().also { it.removeAt(idx) }
                                }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = VetEmergency)
                                }
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Agregar Otro Servicio Personalizado", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = customServiceName,
                                        onValueChange = { customServiceName = it },
                                        label = { Text("Nombre del servicio") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    OutlinedTextField(
                                        value = customServicePrice,
                                        onValueChange = { customServicePrice = it },
                                        label = { Text("Precio $") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val p = customServicePrice.toDoubleOrNull()
                                        if (customServiceName.isNotBlank() && p != null && p > 0) {
                                            serviceList = serviceList + ClinicService(customServiceName.trim(), p)
                                            customServiceName = ""
                                            customServicePrice = ""
                                        } else {
                                            Toast.makeText(context, "Ingresa nombre y precio válido", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Add, null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Añadir al Catálogo")
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                if (user.clinicId.isNotBlank()) {
                                    viewModel.updateClinicSettings(
                                        clinicId = user.clinicId,
                                        openingTime = openTime,
                                        closingTime = closeTime,
                                        phone = phoneText,
                                        isEmergency24h = emergency24h,
                                        services = serviceList
                                    ) {
                                        Toast.makeText(context, "Configuración y precios actualizados en vivo", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Save, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Guardar Cambios de Clínica y Precios", fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (activeChatAppt != null) {
        val appt = activeChatAppt!!
        ChatDialog(
            chatId = "cita_${appt.id}",
            title = "Chat · ${appt.serviceName}",
            subtitle = "Cita ${appt.date} (${appt.timeSlot} hrs)",
            currentUserUid = user.uid,
            currentUserName = "Dr(a). ${user.fullName}",
            onDismiss = { activeChatAppt = null }
        )
    }

    if (scannedPetModal != null) {
        val pet = scannedPetModal!!
        Dialog(onDismissRequest = { scannedPetModal = null }) {
            Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Pets, null, tint = VetPrimary, modifier = Modifier.size(42.dp))
                    Text("Expediente de ${pet.name}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("${pet.species} · ${pet.breed}", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AssistChip(onClick = {}, label = { Text("${pet.ageYears} años") })
                        AssistChip(onClick = {}, label = { Text("${pet.weightKg} kg") })
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = {
                            linkedAppointmentForVaccination = allAppointments.firstOrNull {
                                it.petId == pet.id && it.status != AppointmentStatus.CANCELADA
                            }
                            scannedPetModal = null
                            petForVaccination = pet
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Vaccines, null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Esquema de Vacunación")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            prefilledPet = pet
                            targetAppointmentForRecipe = allAppointments.firstOrNull { it.petId == pet.id && it.status != AppointmentStatus.CANCELADA }
                            scannedPetModal = null
                            showPdfDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Emitir Receta a este Paciente") }
                    TextButton(onClick = { scannedPetModal = null }) { Text("Cerrar") }
                }
            }
        }
    }

    if (selectedAppointmentForDetail != null) {
        val appt = selectedAppointmentForDetail!!
        var petData by remember { mutableStateOf<Pet?>(null) }
        LaunchedEffect(appt.petId) { petData = viewModel.fetchPetDetails(appt.petId) }
        val qrBitmap = remember(petData) { petData?.let { QrUtils.generateQrBitmap(it.qrCodePayload, 450) } }

        Dialog(onDismissRequest = { selectedAppointmentForDetail = null }) {
            Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Detalle de Consulta", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = VetPrimary)
                    Text("${appt.date} · ${appt.timeSlot} hrs", style = MaterialTheme.typography.bodySmall)
                    Text("Folio Pago: ${appt.paymentFolio.ifBlank { "N/A" }} (${appt.paymentStatus})", fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    if (petData != null) {
                        Text("Paciente: ${petData!!.name} (${petData!!.species})", fontWeight = FontWeight.SemiBold)
                        if (qrBitmap != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.size(140.dp))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = {
                                val target = petData!!
                                linkedAppointmentForVaccination = appt
                                selectedAppointmentForDetail = null
                                petForVaccination = target
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Vaccines, null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Registrar Vacuna / Próxima Dosis")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            prefilledPet = petData
                            targetAppointmentForRecipe = appt
                            selectedAppointmentForDetail = null
                            showPdfDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Generar Receta PDF") }
                    TextButton(onClick = { selectedAppointmentForDetail = null }) { Text("Cerrar") }
                }
            }
        }
    }

    // ================= DIÁLOGO CLÍNICO: ESQUEMA DE VACUNACIÓN (DOCTOR -> FIRESTORE -> TUTOR) =================
    if (petForVaccination != null) {
        val targetPet = petForVaccination!!
        val activeAppt = linkedAppointmentForVaccination
        val isLinkedPaymentPending = activeAppt != null && activeAppt.paymentStatus != "PAGADO"

        var vacList by remember(targetPet.id) { mutableStateOf<List<VetVaccineItem>>(emptyList()) }
        var vacName by remember { mutableStateOf("") }
        var appliedDate by remember(todayKey) { mutableStateOf(todayKey) }
        var nextDoseDate by remember { mutableStateOf("") }
        var markAppliedNow by remember { mutableStateOf(true) }

        LaunchedEffect(targetPet.id) {
            firestore.collection("mascotas").document(targetPet.id)
                .collection("vacunas")
                .addSnapshotListener { snap, _ ->
                    if (snap != null) {
                        vacList = snap.documents.map { d ->
                            VetVaccineItem(
                                id = d.id,
                                vaccineName = d.getString("vaccineName") ?: "",
                                appliedDate = d.getString("appliedDate") ?: "",
                                nextDoseDate = d.getString("nextDoseDate") ?: "",
                                applied = d.getBoolean("applied") ?: true,
                                vetName = d.getString("vetName") ?: "",
                                clinicName = d.getString("clinicName") ?: ""
                            )
                        }
                    }
                }
        }

        Dialog(onDismissRequest = { petForVaccination = null }) {
            Card(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Esquema de Vacunación · ${targetPet.name}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = VetPrimary)
                                Text(
                                    text = if (activeAppt != null)
                                        "Cita vinculada: ${activeAppt.paymentMethod} (${activeAppt.paymentStatus})"
                                    else
                                        "Registro clínico sincronizado con la cartilla del tutor",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = { petForVaccination = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                            }
                        }
                    }

                    if (isLinkedPaymentPending) {
                        item {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFDAD6)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "El pago de esta cita está en ${activeAppt!!.paymentStatus}. Cobra la cita desde la agenda antes de marcar la vacuna como aplicada.",
                                    color = Color(0xFF410002),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val options = listOf("Quíntuple / Séxtuple", "Rabia", "Desparasitación", "Triple Felina", "Bordetella")
                            items(options) { opt ->
                                SuggestionChip(
                                    onClick = { vacName = opt },
                                    label = { Text(opt, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = vacName,
                            onValueChange = { vacName = it },
                            label = { Text("Vacuna o desparasitación necesaria *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { openDateSelector(context, appliedDate) { appliedDate = it } },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.CalendarToday, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Aplicada: $appliedDate", fontSize = 11.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { openDateSelector(context, nextDoseDate.ifBlank { appliedDate }) { nextDoseDate = it } },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.EventRepeat, null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (nextDoseDate.isBlank()) "Próxima dosis" else "Próx: $nextDoseDate",
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Marcar como aplicada ahora", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Switch(checked = markAppliedNow, onCheckedChange = { markAppliedNow = it })
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                if (vacName.isBlank()) {
                                    Toast.makeText(context, "Indica el nombre de la vacuna o desparasitación", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                if (markAppliedNow && isLinkedPaymentPending) {
                                    Toast.makeText(
                                        context,
                                        "Primero cobra la cita en la agenda para registrar la vacuna como aplicada",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@Button
                                }

                                val vacDocRef = firestore.collection("mascotas")
                                    .document(targetPet.id)
                                    .collection("vacunas")
                                    .document()

                                val payload = hashMapOf(
                                    "id" to vacDocRef.id,
                                    "vaccineName" to vacName.trim(),
                                    "appliedDate" to if (markAppliedNow) appliedDate else "",
                                    "nextDoseDate" to nextDoseDate,
                                    "applied" to markAppliedNow,
                                    "vetName" to user.fullName.ifBlank { "Médico Veterinario" },
                                    "clinicName" to (clinic?.name ?: "Clínica Veterinaria"),
                                    "createdAt" to System.currentTimeMillis()
                                )

                                vacDocRef.set(payload).addOnSuccessListener {
                                    if (activeAppt != null && markAppliedNow) {
                                        val noteAppend = "Vacuna aplicada: ${vacName.trim()} ($appliedDate)"
                                        val updatedNotes = if (activeAppt.notes.isBlank()) noteAppend else "${activeAppt.notes} · $noteAppend"
                                        firestore.collection("citas").document(activeAppt.id)
                                            .update("notes", updatedNotes)
                                    }
                                    vacName = ""
                                    nextDoseDate = ""
                                    Toast.makeText(context, "Adjuntado al carnet de ${targetPet.name}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Adjuntar al Carnet de Vacunación")
                        }
                    }

                    item {
                        Text("Historial Registrado (${vacList.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = VetPrimary)
                    }

                    items(vacList, key = { it.id }) { rec ->
                        Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(rec.vaccineName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = if (rec.applied) "APLICADA" else "PROGRAMADA",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (rec.applied) Color(0xFF00796B) else Color(0xFFE65100)
                                    )
                                }
                                if (rec.appliedDate.isNotBlank()) {
                                    Text("Fecha aplicada: ${rec.appliedDate}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (rec.nextDoseDate.isNotBlank()) {
                                    Text("Próxima dosis: ${rec.nextDoseDate}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = VetPrimary)
                                }
                                Text("Médico: ${rec.vetName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    // ================= DIÁLOGO CLÍNICO: EMITIR RECETA MÉDICA =================
    if (showPdfDialog) {
        var petName by remember { mutableStateOf(prefilledPet?.name ?: "") }
        var species by remember { mutableStateOf(prefilledPet?.species ?: "") }
        var weightText by remember { mutableStateOf(prefilledPet?.weightKg?.toString() ?: "") }
        var diagnosis by remember { mutableStateOf(targetAppointmentForRecipe?.diagnosis ?: "") }
        var drugPresentation by remember { mutableStateOf("") }
        var doseAndRoute by remember { mutableStateOf("") }
        var frequencyAndDuration by remember { mutableStateOf("") }
        var careAndWarnings by remember { mutableStateOf(targetAppointmentForRecipe?.prescription ?: "") }

        val clinicTitle = clinic?.name ?: "Clínica Veterinaria Certificada"
        val vetHeader = "Dr(a). ${user.fullName.ifBlank { "Tratante" }} · Céd. Prof.: ${user.professionalLicense.ifBlank { "Verificada" }}"

        Dialog(onDismissRequest = { showPdfDialog = false }) {
            Card(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = VetPrimary.copy(alpha = 0.09f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("RECETA MÉDICA ELECTRÓNICA", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = VetPrimary)
                                Text(clinicTitle, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(vetHeader, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    item {
                        Text("Ficha del Paciente", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = VetPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = petName,
                                onValueChange = { petName = it },
                                label = { Text("Nombre *") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = species,
                                onValueChange = { species = it },
                                label = { Text("Especie") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = weightText,
                                onValueChange = { weightText = it },
                                label = { Text("Peso kg") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                    }

                    item {
                        Text("Diagnóstico Clínico", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = VetPrimary)
                        OutlinedTextField(
                            value = diagnosis,
                            onValueChange = { diagnosis = it },
                            label = { Text("Impresión diagnóstica *") },
                            placeholder = { Text("Describe signos clínicos y diagnóstico") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Text("Prescripción Médica", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = VetPrimary)
                        OutlinedTextField(
                            value = drugPresentation,
                            onValueChange = { drugPresentation = it },
                            label = { Text("Fármaco y presentación *") },
                            placeholder = { Text("Ej. Carprofeno tabletas 75 mg") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = doseAndRoute,
                                onValueChange = { doseAndRoute = it },
                                label = { Text("Dosis y vía") },
                                placeholder = { Text("Ej. 1 tableta VO") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = frequencyAndDuration,
                                onValueChange = { frequencyAndDuration = it },
                                label = { Text("Frecuencia / Días") },
                                placeholder = { Text("Ej. c/12 h por 5 días") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = careAndWarnings,
                            onValueChange = { careAndWarnings = it },
                            label = { Text("Indicaciones de cuidado y seguimiento") },
                            placeholder = { Text("Dieta, reposo, datos de alarma y cita de control") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        val prescriptionText = listOfNotNull(
                            drugPresentation.trim().takeIf { it.isNotEmpty() }?.let { "Fármaco: $it" },
                            doseAndRoute.trim().takeIf { it.isNotEmpty() }?.let { "Dosis y vía: $it" },
                            frequencyAndDuration.trim().takeIf { it.isNotEmpty() }?.let { "Frecuencia y duración: $it" },
                            careAndWarnings.trim().takeIf { it.isNotEmpty() }?.let { "Cuidados: $it" }
                        ).joinToString("\n")

                        Button(
                            onClick = {
                                val weight = weightText.toDoubleOrNull() ?: 1.0
                                if (petName.isBlank() || diagnosis.isBlank() || prescriptionText.isBlank()) {
                                    Toast.makeText(
                                        context,
                                        "Completa nombre del paciente, diagnóstico y prescripción",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@Button
                                }

                                val linkedAppt = targetAppointmentForRecipe
                                    ?: allAppointments.firstOrNull { it.status != AppointmentStatus.CANCELADA }
                                if (linkedAppt != null) {
                                    FirebaseFirestore.getInstance().collection("citas")
                                        .document(linkedAppt.id)
                                        .update(
                                            mapOf(
                                                "diagnosis" to diagnosis.trim(),
                                                "prescription" to prescriptionText,
                                                "vetName" to user.fullName,
                                                "vetLicense" to user.professionalLicense.ifBlank { "Verificada" },
                                                "status" to AppointmentStatus.COMPLETADA.name
                                            )
                                        )
                                }

                                val pdfFile = PdfUtils.generatePrescriptionPdf(
                                    context = context,
                                    clinicName = clinicTitle,
                                    vetName = user.fullName,
                                    license = user.professionalLicense,
                                    petName = petName.trim(),
                                    species = species.trim(),
                                    weightKg = weight,
                                    diagnosis = diagnosis.trim(),
                                    prescription = prescriptionText
                                )
                                if (pdfFile != null) {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", pdfFile)
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/pdf")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Abrir Receta PDF"))
                                    showPdfDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generar Receta PDF", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
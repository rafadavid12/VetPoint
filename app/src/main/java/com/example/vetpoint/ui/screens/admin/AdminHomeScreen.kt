package com.example.vetpoint.ui.screens.admin

import android.widget.Toast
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vetpoint.domain.model.User
import com.example.vetpoint.domain.model.UserRole
import com.example.vetpoint.ui.theme.VetEmergency
import com.example.vetpoint.ui.theme.VetPrimary
import java.util.Locale

private fun formatAdminMxn(amount: Double): String =
    "$${String.format(Locale("es", "MX"), "%.2f", amount)} MXN"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHomeScreen(
    user: User,
    viewModel: AdminViewModel,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val clinics by viewModel.clinics.collectAsState()
    val users by viewModel.users.collectAsState()
    val appointments by viewModel.allAppointments.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    val paidAppointments = remember(appointments) {
        appointments.filter { it.paymentStatus == "PAGADO" }
    }
    val totalRevenue = paidAppointments.sumOf { it.servicePrice }
    val payPalRevenue = paidAppointments
        .filter { it.paymentMethod.startsWith("PayPal", ignoreCase = true) }
        .sumOf { it.servicePrice }
    val cardRevenue = paidAppointments
        .filter { it.paymentMethod.contains("Tarjeta", ignoreCase = true) }
        .sumOf { it.servicePrice }
    val cashRevenue = paidAppointments
        .filter { it.paymentMethod.contains("Efectivo", ignoreCase = true) }
        .sumOf { it.servicePrice }
    val refundedRevenue = appointments
        .filter { it.paymentStatus == "REEMBOLSADO" }
        .sumOf { it.servicePrice }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = VetPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Superadministrador", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Text("Control Total · Ingresos: ${formatAdminMxn(totalRevenue)}", style = MaterialTheme.typography.bodySmall)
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
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Clínicas (${clinics.size})", fontSize = 12.sp) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Usuarios (${users.size})", fontSize = 12.sp) })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Citas (${appointments.size})", fontSize = 12.sp) })
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            // 0. CLÍNICAS
            0 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(clinics) { clinic ->
                    Card(shape = RoundedCornerShape(16.dp), elevation = CardDefaults.cardElevation(2.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = clinic.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (clinic.isApproved) Color(0xFF00796B).copy(alpha = 0.15f) else Color(0xFFD32F2F).copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = if (clinic.isApproved) "APROBADA" else "PENDIENTE",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        color = if (clinic.isApproved) Color(0xFF00796B) else Color(0xFFD32F2F),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text("Dirección: ${clinic.address}", style = MaterialTheme.typography.bodySmall)
                            Text("Horario: ${clinic.openingTime} - ${clinic.closingTime} · Tel: ${clinic.phone}", style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.toggleApproval(clinic) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (clinic.isApproved) MaterialTheme.colorScheme.error else VetPrimary
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (clinic.isApproved) "Revocar" else "Aprobar", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.deleteClinic(clinic.id)
                                        Toast.makeText(context, "Clínica eliminada", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Eliminar", tint = VetEmergency)
                                }
                            }
                        }
                    }
                }
            }

            // 1. USUARIOS
            1 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(users) { u ->
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.fullName, fontWeight = FontWeight.Bold)
                                    Text(u.email, style = MaterialTheme.typography.bodySmall)
                                }
                                AssistChip(onClick = {}, label = { Text(u.role.name, fontSize = 11.sp, fontWeight = FontWeight.Bold) })
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val nextRole = when (u.role) {
                                            UserRole.CLIENT -> UserRole.VET
                                            UserRole.VET -> UserRole.SUPERADMIN
                                            UserRole.SUPERADMIN -> UserRole.CLIENT
                                        }
                                        viewModel.changeUserRole(u.uid, nextRole)
                                        Toast.makeText(context, "Rol cambiado a ${nextRole.name}", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Rotar Rol", fontSize = 11.sp) }

                                FilledTonalButton(
                                    onClick = { viewModel.toggleUserActive(u.uid, u.isActive) },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (u.isActive) "Suspender" else "Activar", fontSize = 11.sp) }

                                IconButton(onClick = { viewModel.deleteUserRecord(u.uid) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = VetEmergency)
                                }
                            }
                        }
                    }
                }
            }

            // 2. CITAS Y FINANZAS GLOBALES
            2 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = VetPrimary.copy(alpha = 0.08f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Resumen Financiero Global", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = VetPrimary)
                            Text("Total Cobrado: ${formatAdminMxn(totalRevenue)}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("PayPal:", fontSize = 12.sp)
                                Text(formatAdminMxn(payPalRevenue), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Tarjeta:", fontSize = 12.sp)
                                Text(formatAdminMxn(cardRevenue), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Efectivo:", fontSize = 12.sp)
                                Text(formatAdminMxn(cashRevenue), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (refundedRevenue > 0.0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Reembolsado:", fontSize = 12.sp, color = VetEmergency)
                                    Text(formatAdminMxn(refundedRevenue), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = VetEmergency)
                                }
                            }
                        }
                    }
                }

                items(appointments) { appt ->
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${appt.date} · ${appt.timeSlot}", fontWeight = FontWeight.Bold)
                                Text(appt.status.name, fontWeight = FontWeight.Bold, color = VetPrimary, fontSize = 12.sp)
                            }
                            Text("${appt.serviceName} · ${formatAdminMxn(appt.servicePrice)}")
                            Text("Método: ${appt.paymentMethod} (${appt.paymentStatus})", fontSize = 12.sp)
                            if (appt.status.name != "CANCELADA") {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { viewModel.cancelAppointmentAdmin(appt.id) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Cancelar Cita Administrativamente", fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
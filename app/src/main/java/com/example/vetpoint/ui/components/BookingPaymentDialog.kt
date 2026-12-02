package com.example.vetpoint.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vetpoint.domain.model.Clinic
import com.example.vetpoint.domain.model.ClinicService
import com.example.vetpoint.domain.model.Pet
import com.example.vetpoint.domain.model.User
import com.example.vetpoint.ui.theme.VetEmergency
import com.example.vetpoint.ui.theme.VetPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private fun isValidLuhn(cardNumber: String): Boolean {
    val digits = cardNumber.filter { it.isDigit() }
    if (digits.length < 15) return false
    var sum = 0
    var alternate = false
    for (i in digits.length - 1 downTo 0) {
        var n = digits[i].digitToInt()
        if (alternate) {
            n *= 2
            if (n > 9) n = (n % 10) + 1
        }
        sum += n
        alternate = !alternate
    }
    return sum % 10 == 0
}

private fun detectCardBrand(digits: String): String {
    return when {
        digits.startsWith("4") -> "VISA"
        digits.startsWith("5") || digits.startsWith("2") -> "MASTERCARD"
        digits.startsWith("34") || digits.startsWith("37") -> "AMEX"
        else -> "TARJETA"
    }
}

private fun estimateServiceDurationMinutes(serviceName: String): Int {
    val lower = serviceName.lowercase(Locale.ROOT)
    return when {
        lower.contains("cirug") || lower.contains("limpieza") || lower.contains("esteriliz") -> 90
        lower.contains("estética") || lower.contains("estetica") || lower.contains("baño") -> 60
        else -> 30
    }
}

private fun generateAvailableSlotsForDate(
    selectedDateKey: String,
    openingTime: String,
    closingTime: String,
    durationMinutes: Int,
    bookedSlots: List<String>
): List<String> {
    val openParts = openingTime.split(":")
    val closeParts = closingTime.split(":")
    val openHour = openParts.getOrNull(0)?.toIntOrNull() ?: 9
    val openMin = openParts.getOrNull(1)?.toIntOrNull() ?: 0
    val closeHour = closeParts.getOrNull(0)?.toIntOrNull() ?: 19
    val closeMin = closeParts.getOrNull(1)?.toIntOrNull() ?: 0

    val startTotalMins = openHour * 60 + openMin
    val endTotalMins = closeHour * 60 + closeMin

    val sdfKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val nowCal = Calendar.getInstance()
    val todayKey = sdfKey.format(nowCal.time)
    val isToday = selectedDateKey == todayKey
    val currentTotalMins = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE) + 30

    val stepMins = if (durationMinutes >= 60) 60 else 30
    val slots = mutableListOf<String>()
    var cursor = startTotalMins

    while (cursor + durationMinutes <= endTotalMins) {
        if (!isToday || cursor >= currentTotalMins) {
            val h = cursor / 60
            val m = cursor % 60
            val formatted = String.format(Locale.US, "%02d:%02d", h, m)
            if (!bookedSlots.contains(formatted)) {
                slots.add(formatted)
            }
        }
        cursor += stepMins
    }
    return slots
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingPaymentDialog(
    clinic: Clinic,
    user: User,
    pets: List<Pet>,
    bookedSlots: List<String>,
    appointmentError: String?,
    onDateChanged: (String) -> Unit,
    onConfirmBooking: (
        pet: Pet,
        service: ClinicService,
        dateKey: String,
        timeSlot: String,
        notes: String,
        paymentMethodLabel: String,
        paymentStatus: String,
        folio: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val availableServices = remember(clinic) {
        if (clinic.services.isNotEmpty()) clinic.services
        else listOf(
            ClinicService("Consulta Médica General", 350.0),
            ClinicService("Vacunación Múltiple", 450.0),
            ClinicService("Desparasitación Integral", 250.0),
            ClinicService("Estética y Baño Medicado", 400.0),
            ClinicService("Urgencia Veterinaria 24H", 650.0)
        )
    }

    var selectedServiceObj by remember { mutableStateOf(availableServices.first()) }
    val durationMins = remember(selectedServiceObj) { estimateServiceDurationMinutes(selectedServiceObj.name) }

    val initialDateMillis = remember {
        val cal = Calendar.getInstance()
        val closeHour = clinic.closingTime.split(":").getOrNull(0)?.toIntOrNull() ?: 19
        if (cal.get(Calendar.HOUR_OF_DAY) >= closeHour - 1) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        cal.timeInMillis
    }

    var selectedDateMillis by remember { mutableLongStateOf(initialDateMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    val selectedDateKey = remember(selectedDateMillis) {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(selectedDateMillis)
    }

    val selectedDateDisplay = remember(selectedDateMillis) {
        SimpleDateFormat("EEE d MMM yyyy", Locale("es", "MX"))
            .format(selectedDateMillis)
            .replaceFirstChar { it.uppercase() }
    }

    var selectedPet by remember { mutableStateOf(pets.firstOrNull()) }
    var selectedSlot by remember { mutableStateOf("") }
    var reasonText by remember { mutableStateOf("") }

    var paymentMethod by remember { mutableStateOf("PayPal") }

    var cardHolder by remember { mutableStateOf(user.fullName) }
    var cardDigits by remember { mutableStateOf("") }
    var cardExpiryDigits by remember { mutableStateOf("") }
    var cardCvv by remember { mutableStateOf("") }

    LaunchedEffect(selectedDateKey) {
        selectedSlot = ""
        onDateChanged(selectedDateKey)
    }

    val freeSlots = remember(selectedDateKey, clinic, durationMins, bookedSlots) {
        generateAvailableSlotsForDate(
            selectedDateKey = selectedDateKey,
            openingTime = clinic.openingTime,
            closingTime = clinic.closingTime,
            durationMinutes = durationMins,
            bookedSlots = bookedSlots
        )
    }

    val brand = detectCardBrand(cardDigits)
    val requiredCardLen = if (brand == "AMEX") 15 else 16
    val requiredCvvLen = if (brand == "AMEX") 4 else 3
    val isCardNumberValid = cardDigits.length == requiredCardLen && isValidLuhn(cardDigits)

    val isExpiryValid = remember(cardExpiryDigits) {
        if (cardExpiryDigits.length != 4) false
        else {
            val mm = cardExpiryDigits.substring(0, 2).toIntOrNull() ?: 0
            val yy = cardExpiryDigits.substring(2, 4).toIntOrNull() ?: 0
            val now = Calendar.getInstance()
            val curYear = now.get(Calendar.YEAR) % 100
            val curMonth = now.get(Calendar.MONTH) + 1
            mm in 1..12 && (yy > curYear || (yy == curYear && mm >= curMonth))
        }
    }

    val isClinicalCheck = selectedServiceObj.name.lowercase(Locale.ROOT).let {
        it.contains("consulta") || it.contains("urgencia")
    }

    if (showDatePicker) {
        val todayStartUtc = remember {
            val local = Calendar.getInstance()
            val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            utc.clear()
            utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
            utc.timeInMillis
        }

        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayStartUtc
            }
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utcMillis ->
                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
                        val localCal = Calendar.getInstance().apply {
                            set(utcCal.get(Calendar.YEAR), utcCal.get(Calendar.MONTH), utcCal.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
                        }
                        selectedDateMillis = localCal.timeInMillis
                    }
                    showDatePicker = false
                }) { Text("Confirmar Fecha") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Encabezado limpio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reservar Cita Médica", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = VetPrimary)
                    Text("${clinic.name} · Horario ${clinic.openingTime} a ${clinic.closingTime}", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                }
            }

            if (appointmentError != null) {
                Text(appointmentError, color = VetEmergency, style = MaterialTheme.typography.bodySmall)
            }

            // 1. SERVICIO
            Text("1. Servicio (Duración estimada: $durationMins min)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableServices) { srv ->
                    FilterChip(
                        selected = selectedServiceObj.name == srv.name,
                        onClick = {
                            selectedServiceObj = srv
                            selectedSlot = ""
                        },
                        label = { Text("${srv.name} · $${srv.price}", fontSize = 12.sp) }
                    )
                }
            }

            // 2. FECHA
            Text("2. Fecha de atención", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            OutlinedCard(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, VetPrimary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = VetPrimary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = selectedDateDisplay,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    AssistChip(
                        onClick = { showDatePicker = true },
                        label = { Text("Calendario", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    )
                }
            }

            // 3. PACIENTE
            Text("3. Mascota / Paciente", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pets) { pet ->
                    FilterChip(
                        selected = selectedPet?.id == pet.id,
                        onClick = { selectedPet = pet },
                        label = { Text(pet.name, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Pets, null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            // 4. HORARIOS DISPONIBLES
            Text("4. Horarios disponibles", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            if (freeSlots.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Sin horarios disponibles para esta fecha. Selecciona otro día en el calendario.",
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(freeSlots) { slot ->
                        FilterChip(
                            selected = selectedSlot == slot,
                            onClick = { selectedSlot = slot },
                            label = { Text("$slot hrs", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }

            // 5. NOTAS
            val noteLabel = if (isClinicalCheck) "Síntomas o motivo clínico *" else "Indicaciones o alergias (Opcional)"
            val quickTags = if (isClinicalCheck) listOf("Revisión general", "Decaimiento", "Molestia digestiva")
            else listOf("Sin alergias", "Primera vez", "Mascota nerviosa")

            OutlinedTextField(
                value = reasonText,
                onValueChange = { reasonText = it },
                label = { Text(noteLabel, fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickTags) { tag ->
                    AssistChip(onClick = { reasonText = tag }, label = { Text(tag, fontSize = 11.sp) })
                }
            }

            HorizontalDivider()

            // 6. MÉTODO DE PAGO + POLÍTICA DE REEMBOLSO
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("5. Método de Pago", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text("Total: $${selectedServiceObj.price} MXN", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = VetPrimary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("PayPal", "Tarjeta", "Efectivo").forEach { m ->
                    FilterChip(
                        selected = paymentMethod == m,
                        onClick = { paymentMethod = m },
                        label = { Text(m, fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = when (m) {
                                    "PayPal" -> Icons.Rounded.AccountBalanceWallet
                                    "Tarjeta" -> Icons.Rounded.CreditCard
                                    else -> Icons.Rounded.Payments
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            when (paymentMethod) {
                "PayPal" -> {
                    Surface(
                        color = Color(0xFF003087).copy(alpha = 0.08f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("PayPal Checkout Oficial (Sandbox)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF003087))
                            Text(
                                text = "Abriremos la pasarela oficial de PayPal en tu navegador para autorizar $${selectedServiceObj.price} MXN.",
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                "Tarjeta" -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Red: $brand", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VetPrimary)
                                TextButton(
                                    onClick = {
                                        cardDigits = "4532015112830366"
                                        cardExpiryDigits = "1228"
                                        cardCvv = "842"
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Rellenar tarjeta prueba", fontSize = 11.sp)
                                }
                            }

                            OutlinedTextField(
                                value = cardHolder,
                                onValueChange = { cardHolder = it },
                                label = { Text("Nombre del Titular") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = cardDigits,
                                onValueChange = { raw ->
                                    val clean = raw.filter { it.isDigit() }
                                    if (clean.length <= 16) cardDigits = clean
                                },
                                label = { Text("Número de Tarjeta ($requiredCardLen dígitos)") },
                                isError = cardDigits.isNotEmpty() && !isCardNumberValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = if (cardExpiryDigits.length > 2) "${cardExpiryDigits.take(2)}/${cardExpiryDigits.drop(2)}" else cardExpiryDigits,
                                    onValueChange = { raw ->
                                        val clean = raw.filter { it.isDigit() }
                                        if (clean.length <= 4) cardExpiryDigits = clean
                                    },
                                    label = { Text("MM/AA") },
                                    isError = cardExpiryDigits.length == 4 && !isExpiryValid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )

                                OutlinedTextField(
                                    value = cardCvv,
                                    onValueChange = { raw ->
                                        val clean = raw.filter { it.isDigit() }
                                        if (clean.length <= requiredCvvLen) cardCvv = clean
                                    },
                                    label = { Text("CVV ($requiredCvvLen)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                else -> {
                    Surface(
                        color = VetPrimary.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Pagarás $${selectedServiceObj.price} MXN directamente en la recepción de la clínica el día de tu cita.",
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Garantía de Reembolso visible antes de pagar
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VerifiedUser, null, tint = VetPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Garantía VetPoint: Reembolso automático del 100% si cancelas antes de la cita o si la clínica no abre.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = {
                    if (selectedPet == null || selectedSlot.isBlank()) {
                        Toast.makeText(context, "Selecciona paciente y un horario disponible", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (isClinicalCheck && reasonText.isBlank()) {
                        Toast.makeText(context, "Describe brevemente los síntomas o motivo de consulta", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    when (paymentMethod) {
                        "PayPal" -> {
                            val payPalUri = Uri.Builder()
                                .scheme("https")
                                .authority("www.sandbox.paypal.com")
                                .path("/cgi-bin/webscr")
                                .appendQueryParameter("cmd", "_xclick")
                                .appendQueryParameter("business", "sb-mhlrs53986764@business.example.com")
                                .appendQueryParameter("item_name", "${selectedServiceObj.name} - ${clinic.name}")
                                .appendQueryParameter("amount", String.format(Locale.US, "%.2f", selectedServiceObj.price))
                                .appendQueryParameter("currency_code", "MXN")
                                .appendQueryParameter("no_shipping", "1")
                                .appendQueryParameter("return", "vetpoint://paypal-return?status=success")
                                .build()

                            onConfirmBooking(
                                selectedPet!!,
                                selectedServiceObj,
                                selectedDateKey,
                                selectedSlot,
                                reasonText.ifBlank { "Servicio programado (${durationMins} min)" },
                                "PayPal",
                                "PENDING_EXTERNAL",
                                ""
                            )

                            val browserIntent = Intent(Intent.ACTION_VIEW, payPalUri)
                            val chooser = Intent.createChooser(browserIntent, "Abrir pasarela PayPal con:")
                            context.startActivity(chooser)
                        }
                        "Tarjeta" -> {
                            if (cardHolder.isBlank() || !isCardNumberValid || !isExpiryValid || cardCvv.length != requiredCvvLen) {
                                Toast.makeText(context, "Verifica los datos de tu tarjeta antes de continuar", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val folio = "VP-${System.currentTimeMillis().toString().takeLast(6)}"
                            onConfirmBooking(
                                selectedPet!!,
                                selectedServiceObj,
                                selectedDateKey,
                                selectedSlot,
                                reasonText.ifBlank { "Servicio programado (${durationMins} min)" },
                                "$brand •••• ${cardDigits.takeLast(4)}",
                                "PAGADO",
                                folio
                            )
                        }
                        else -> {
                            val folio = "VP-${System.currentTimeMillis().toString().takeLast(6)}"
                            onConfirmBooking(
                                selectedPet!!,
                                selectedServiceObj,
                                selectedDateKey,
                                selectedSlot,
                                reasonText.ifBlank { "Servicio programado (${durationMins} min)" },
                                "Efectivo en Clínica",
                                "PENDIENTE",
                                folio
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (paymentMethod == "PayPal") Color(0xFF003087) else VetPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = when (paymentMethod) {
                        "PayPal" -> "Pagar $${selectedServiceObj.price} MXN con PayPal"
                        "Tarjeta" -> "Pagar $${selectedServiceObj.price} MXN con Tarjeta"
                        else -> "Confirmar Cita ($${selectedServiceObj.price} en Clínica)"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
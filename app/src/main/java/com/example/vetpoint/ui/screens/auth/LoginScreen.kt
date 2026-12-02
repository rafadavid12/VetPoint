package com.example.vetpoint.ui.screens.auth

import android.location.Geocoder
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.vetpoint.domain.model.User
import com.example.vetpoint.ui.components.LocationPickerModal
import com.example.vetpoint.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class CountryPhoneRule(
    val flag: String,
    val name: String,
    val dialCode: String,
    val requiredDigits: Int
)

private val ALL_COUNTRIES = listOf(
    CountryPhoneRule("🇲🇽", "México", "+52", 10),
    CountryPhoneRule("🇺🇸", "Estados Unidos", "+1", 10),
    CountryPhoneRule("🇨🇦", "Canadá", "+1", 10),
    CountryPhoneRule("🇪🇸", "España", "+34", 9),
    CountryPhoneRule("🇦🇷", "Argentina", "+54", 10),
    CountryPhoneRule("🇧🇴", "Bolivia", "+591", 8),
    CountryPhoneRule("🇧🇷", "Brasil", "+55", 11),
    CountryPhoneRule("🇨🇱", "Chile", "+56", 9),
    CountryPhoneRule("🇨🇴", "Colombia", "+57", 10),
    CountryPhoneRule("🇨🇷", "Costa Rica", "+506", 8),
    CountryPhoneRule("🇨🇺", "Cuba", "+53", 8),
    CountryPhoneRule("🇪🇨", "Ecuador", "+593", 9),
    CountryPhoneRule("🇸🇻", "El Salvador", "+503", 8),
    CountryPhoneRule("🇬🇹", "Guatemala", "+502", 8),
    CountryPhoneRule("🇭🇳", "Honduras", "+504", 8),
    CountryPhoneRule("🇳🇮", "Nicaragua", "+505", 8),
    CountryPhoneRule("🇵🇦", "Panamá", "+507", 8),
    CountryPhoneRule("🇵🇾", "Paraguay", "+595", 9),
    CountryPhoneRule("🇵🇪", "Perú", "+51", 9),
    CountryPhoneRule("🇵🇷", "Puerto Rico", "+1", 10),
    CountryPhoneRule("🇩🇴", "República Dominicana", "+1", 10),
    CountryPhoneRule("🇺🇾", "Uruguay", "+598", 8),
    CountryPhoneRule("🇻🇪", "Venezuela", "+58", 10),
    CountryPhoneRule("🇩🇪", "Alemania", "+49", 11),
    CountryPhoneRule("🇦🇺", "Australia", "+61", 9),
    CountryPhoneRule("🇦🇹", "Austria", "+43", 10),
    CountryPhoneRule("🇧🇪", "Bélgica", "+32", 9),
    CountryPhoneRule("🇨🇳", "China", "+86", 11),
    CountryPhoneRule("🇰🇷", "Corea del Sur", "+82", 10),
    CountryPhoneRule("🇩🇰", "Dinamarca", "+45", 8),
    CountryPhoneRule("🇪🇬", "Egipto", "+20", 10),
    CountryPhoneRule("🇦🇪", "Emiratos Árabes Unidos", "+971", 9),
    CountryPhoneRule("🇵🇭", "Filipinas", "+63", 10),
    CountryPhoneRule("🇫🇮", "Finlandia", "+358", 9),
    CountryPhoneRule("🇫🇷", "Francia", "+33", 9),
    CountryPhoneRule("🇬🇷", "Grecia", "+30", 10),
    CountryPhoneRule("🇮🇳", "India", "+91", 10),
    CountryPhoneRule("🇮🇩", "Indonesia", "+62", 10),
    CountryPhoneRule("🇮🇪", "Irlanda", "+353", 9),
    CountryPhoneRule("🇮🇱", "Israel", "+972", 9),
    CountryPhoneRule("🇮🇹", "Italia", "+39", 10),
    CountryPhoneRule("🇯🇵", "Japón", "+81", 10),
    CountryPhoneRule("🇲🇾", "Malasia", "+60", 9),
    CountryPhoneRule("🇳🇴", "Noruega", "+47", 8),
    CountryPhoneRule("🇳🇿", "Nueva Zelanda", "+64", 9),
    CountryPhoneRule("🇳🇱", "Países Bajos", "+31", 9),
    CountryPhoneRule("🇵🇱", "Polonia", "+48", 9),
    CountryPhoneRule("🇵🇹", "Portugal", "+351", 9),
    CountryPhoneRule("🇬🇧", "Reino Unido", "+44", 10),
    CountryPhoneRule("🇷🇺", "Rusia", "+7", 10),
    CountryPhoneRule("🇸🇬", "Singapur", "+65", 8),
    CountryPhoneRule("🇿🇦", "Sudáfrica", "+27", 9),
    CountryPhoneRule("🇸🇪", "Suecia", "+46", 9),
    CountryPhoneRule("🇨🇭", "Suiza", "+41", 9),
    CountryPhoneRule("🇹🇭", "Tailandia", "+66", 9),
    CountryPhoneRule("🇹🇷", "Turquía", "+90", 10),
    CountryPhoneRule("🇺🇦", "Ucrania", "+380", 9)
)

@Composable
fun LoginScreen(
    viewModel: AuthViewModel,
    onAuthSuccess: (User) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    var clinicLat by remember { mutableStateOf(19.2838) }
    var clinicLon by remember { mutableStateOf(-99.6833) }
    var hasSelectedMapLocation by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }
    var showRoleGuideDialog by remember { mutableStateOf(false) }

    var isLoginTab by remember { mutableStateOf(true) }
    var isVetRegistration by remember { mutableStateOf(false) }

    // Campos comunes
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    // Campos de Registro
    var fullName by remember { mutableStateOf("") }
    var selectedCountry by remember { mutableStateOf(ALL_COUNTRIES.first()) }
    var showCountryPickerDialog by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }

    // Campos Veterinario
    var license by remember { mutableStateOf("") }
    var clinicName by remember { mutableStateOf("") }
    var clinicAddress by remember { mutableStateOf("") }
    var isEmergency24h by remember { mutableStateOf(false) }

    LaunchedEffect(uiState) {
        when (uiState) {
            is AuthUiState.Success -> {
                onAuthSuccess((uiState as AuthUiState.Success).user)
            }
            is AuthUiState.Error -> {
                Toast.makeText(context, (uiState as AuthUiState.Error).message, Toast.LENGTH_LONG).show()
            }
            else -> {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        VetPrimary.copy(alpha = 0.12f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Logotipo y Marca
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(VetPrimary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pets,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "VetPoint",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = VetPrimary,
                letterSpacing = 1.sp
            )
            Text(
                text = "Atención y Gestión Veterinaria Integral",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(onClick = { showRoleGuideDialog = true }) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = VetPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Explorar funciones por rol", color = VetPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Selector de Pestañas
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    Button(
                        onClick = { isLoginTab = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLoginTab) VetPrimary else Color.Transparent,
                            contentColor = if (isLoginTab) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        elevation = if (isLoginTab) ButtonDefaults.buttonElevation(defaultElevation = 2.dp) else null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Iniciar Sesión", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { isLoginTab = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!isLoginTab) VetPrimary else Color.Transparent,
                            contentColor = if (!isLoginTab) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        elevation = if (!isLoginTab) ButtonDefaults.buttonElevation(defaultElevation = 2.dp) else null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Registrarse", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Tarjeta de Formulario
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {

                    if (!isLoginTab) {
                        Text(
                            text = "Tipo de Cuenta:",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = VetPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = !isVetRegistration,
                                onClick = { isVetRegistration = false },
                                label = { Text("Dueño Mascota") },
                                leadingIcon = { Icon(Icons.Rounded.Person, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = isVetRegistration,
                                onClick = { isVetRegistration = true },
                                label = { Text("Médico / Clínica") },
                                leadingIcon = { Icon(Icons.Rounded.MedicalServices, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // NOMBRE (Solo letras, acentos y espacios; bloquea números y símbolos)
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { input ->
                                fullName = input.filter { it.isLetter() || it.isWhitespace() }
                            },
                            label = { Text("Nombre y Apellido") },
                            leadingIcon = { Icon(Icons.Rounded.Badge, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // BUSCADOR INTERNACIONAL DE PAÍS / LADA + TELÉFONO
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showCountryPickerDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 15.dp)
                            ) {
                                Text("${selectedCountry.flag} ${selectedCountry.dialCode}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Buscar país")
                            }

                            OutlinedTextField(
                                value = phone,
                                onValueChange = { raw ->
                                    val digitsOnly = raw.filter { it.isDigit() }
                                    if (digitsOnly.length <= selectedCountry.requiredDigits) {
                                        phone = digitsOnly
                                    }
                                },
                                label = { Text("Teléfono (${selectedCountry.requiredDigits} díg.)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (isVetRegistration) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = license,
                                onValueChange = { raw ->
                                    val digitsOnly = raw.filter { it.isDigit() }
                                    if (digitsOnly.length <= 8) license = digitsOnly
                                },
                                label = { Text("Cédula Profesional (7 u 8 dígitos)") },
                                leadingIcon = { Icon(Icons.Rounded.VerifiedUser, null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = clinicName,
                                onValueChange = { clinicName = it },
                                label = { Text("Nombre del Consultorio / Clínica") },
                                leadingIcon = { Icon(Icons.Rounded.LocalHospital, null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = clinicAddress,
                                onValueChange = { },
                                readOnly = true,
                                label = { Text("Ubicación en el Mapa") },
                                placeholder = { Text("Toca el botón inferior para fijar pin") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Place,
                                        null,
                                        tint = if (hasSelectedMapLocation) VetPrimary else MaterialTheme.colorScheme.outline
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showMapPicker = true }
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Button(
                                onClick = { showMapPicker = true },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (hasSelectedMapLocation) Color(0xFF00796B) else VetPrimary.copy(alpha = 0.85f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.PinDrop, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (hasSelectedMapLocation) "Ubicación Confirmada en Mapa (Cambiar)" else "Seleccionar Ubicación en Mapa *",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = isEmergency24h,
                                    onCheckedChange = { isEmergency24h = it }
                                )
                                Text("Servicio de Urgencias 24 Horas", fontSize = 13.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Correo y Contraseña
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Correo Electrónico") },
                        leadingIcon = { Icon(Icons.Rounded.Email, null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isLoginTab) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    viewModel.sendPasswordReset(email) { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            ) {
                                Text(
                                    text = "¿Olvidaste tu contraseña?",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VetPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            if (isLoginTab) {
                                viewModel.login(email, password)
                            } else {
                                val fullPhoneWithCode = "${selectedCountry.dialCode}$phone"
                                if (isVetRegistration) {
                                    if (!hasSelectedMapLocation || clinicAddress.isBlank()) {
                                        Toast.makeText(context, "Selecciona la ubicación exacta de la clínica en el mapa.", Toast.LENGTH_LONG).show()
                                        return@Button
                                    }
                                    viewModel.registerVet(
                                        name = fullName,
                                        phone = fullPhoneWithCode,
                                        expectedDigits = selectedCountry.requiredDigits,
                                        rawLocalDigits = phone,
                                        email = email,
                                        pass = password,
                                        license = license,
                                        clinicName = clinicName,
                                        clinicAddress = clinicAddress,
                                        isEmergency24h = isEmergency24h,
                                        latitude = clinicLat,
                                        longitude = clinicLon
                                    )
                                } else {
                                    viewModel.registerClient(
                                        name = fullName,
                                        phone = fullPhoneWithCode,
                                        expectedDigits = selectedCountry.requiredDigits,
                                        rawLocalDigits = phone,
                                        email = email,
                                        pass = password
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        enabled = uiState !is AuthUiState.Loading
                    ) {
                        if (uiState is AuthUiState.Loading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Text(
                                text = if (isLoginTab) "Entrar a VetPoint" else "Crear Cuenta",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        // Vista previa rápida por rol antes de entrar
        if (showRoleGuideDialog) {
            Dialog(onDismissRequest = { showRoleGuideDialog = false }) {
                Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Cómo funciona VetPoint por rol", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = VetPrimary)
                        Text(
                            text = "• Tutor / Cliente: Registra mascotas con edad en años y meses, foto y carnet QR; consulta urgencias 24H por cercanía GPS; agenda citas con PayPal, tarjeta o efectivo y descarga tickets y recetas en PDF.",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "• Médico / Clínica: Gestiona agenda, confirma o completa citas, cobra en efectivo, escanea placas QR, emite recetas médicas en PDF, chatea con tutores y configura servicios y precios.",
                            fontSize = 13.sp
                        )
                        Text(
                            text = "• Superadministrador: Aprueba o revoca consultorios, administra usuarios y roles, y supervisa ingresos globales desglosados por método de pago.",
                            fontSize = 13.sp
                        )
                        Button(
                            onClick = { showRoleGuideDialog = false },
                            colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Entendido")
                        }
                    }
                }
            }
        }

        // Modal Buscador de País / Lada Internacional
        if (showCountryPickerDialog) {
            var countrySearch by remember { mutableStateOf("") }
            val filteredCountries = remember(countrySearch) {
                val q = countrySearch.trim().lowercase(Locale.ROOT)
                if (q.isBlank()) ALL_COUNTRIES
                else ALL_COUNTRIES.filter {
                    it.name.lowercase(Locale.ROOT).contains(q) || it.dialCode.contains(q)
                }
            }

            Dialog(onDismissRequest = { showCountryPickerDialog = false }) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.75f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Selecciona País / Lada", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = VetPrimary)
                            IconButton(onClick = { showCountryPickerDialog = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                            }
                        }

                        OutlinedTextField(
                            value = countrySearch,
                            onValueChange = { countrySearch = it },
                            label = { Text("Buscar país o lada (ej. México, +52, Brasil)...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyColumn(modifier = Modifier.weight(1f)) {
                            items(filteredCountries) { country ->
                                ListItem(
                                    headlineContent = { Text("${country.flag} ${country.name}", fontWeight = FontWeight.SemiBold) },
                                    supportingContent = { Text("Lada ${country.dialCode} · ${country.requiredDigits} dígitos") },
                                    modifier = Modifier.clickable {
                                        selectedCountry = country
                                        if (phone.length > country.requiredDigits) {
                                            phone = phone.take(country.requiredDigits)
                                        }
                                        showCountryPickerDialog = false
                                    }
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }

        // Modal interactivo de OpenStreetMap con Geocodificación Inversa Real
        if (showMapPicker) {
            LocationPickerModal(
                initialLat = clinicLat,
                initialLon = clinicLon,
                onLocationConfirmed = { lat, lon, autoAddress ->
                    clinicLat = lat
                    clinicLon = lon
                    hasSelectedMapLocation = true
                    showMapPicker = false

                    scope.launch {
                        val resolvedAddress = withContext(Dispatchers.IO) {
                            try {
                                @Suppress("DEPRECATION")
                                val addresses = Geocoder(context, Locale("es", "MX")).getFromLocation(lat, lon, 1)
                                val addr = addresses?.firstOrNull()
                                if (addr != null) {
                                    val street = addr.thoroughfare ?: ""
                                    val number = addr.subThoroughfare ?: ""
                                    val colony = addr.subLocality ?: ""
                                    val city = addr.locality ?: addr.subAdminArea ?: ""
                                    listOf(
                                        "$street $number".trim(),
                                        colony,
                                        city
                                    ).filter { it.isNotBlank() }.joinToString(", ")
                                } else ""
                            } catch (_: Exception) {
                                ""
                            }
                        }
                        clinicAddress = if (resolvedAddress.isNotBlank()) {
                            resolvedAddress
                        } else {
                            autoAddress
                        }
                    }
                },
                onDismiss = { showMapPicker = false }
            )
        }
    }
}
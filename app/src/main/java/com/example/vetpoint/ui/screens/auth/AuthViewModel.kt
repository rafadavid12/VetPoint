package com.example.vetpoint.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vetpoint.data.remote.AuthService
import com.example.vetpoint.domain.model.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed class AuthUiState {
    object Idle : AuthUiState()
    object Loading : AuthUiState()
    data class Success(val user: User) : AuthUiState()
    data class Error(val message: String) : AuthUiState()
}

class AuthViewModel(
    private val authService: AuthService = AuthService()
) : ViewModel() {

    private val firestore = FirebaseFirestore.getInstance()

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun login(email: String, pass: String) {
        if (email.isBlank() || pass.isBlank()) {
            _uiState.value = AuthUiState.Error("Por favor completa todos los campos de acceso.")
            return
        }
        _uiState.value = AuthUiState.Loading
        viewModelScope.launch {
            try {
                val result = authService.login(email.trim(), pass)
                result.fold(
                    onSuccess = { user -> _uiState.value = AuthUiState.Success(user) },
                    onFailure = { err -> _uiState.value = AuthUiState.Error(err.localizedMessage ?: "Error de credenciales") }
                )
            } catch (e: Exception) {
                _uiState.value = AuthUiState.Error(e.localizedMessage ?: "Error al iniciar sesión")
            }
        }
    }

    private suspend fun validateAndCheckDuplicates(
        name: String,
        fullPhoneWithCode: String,
        expectedDigits: Int,
        rawLocalDigits: String,
        email: String,
        pass: String
    ): String? {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanDigits = rawLocalDigits.filter { it.isDigit() }

        if (cleanName.length < 3 || cleanName.any { it.isDigit() }) {
            return "Ingresa un nombre válido (solo letras, sin números)."
        }
        if (cleanDigits.length != expectedDigits) {
            return "El teléfono debe tener exactamente $expectedDigits dígitos para el país seleccionado."
        }
        if (cleanDigits.toSet().size == 1) {
            return "Ingresa un número de teléfono real."
        }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return "Ingresa un correo electrónico válido."
        }
        if (pass.length < 6) {
            return "La contraseña debe tener al menos 6 caracteres."
        }

        return try {
            val emailSnap = firestore.collection("usuarios")
                .whereEqualTo("email", cleanEmail)
                .get()
                .await()
            if (!emailSnap.isEmpty) {
                return "El correo electrónico ya está registrado en VetPoint."
            }

            val phoneSnap = firestore.collection("usuarios")
                .whereEqualTo("phone", fullPhoneWithCode)
                .get()
                .await()
            if (!phoneSnap.isEmpty) {
                return "Este número de teléfono ya está asociado a otra cuenta."
            }

            val legacyPhoneSnap = firestore.collection("usuarios")
                .whereEqualTo("phone", cleanDigits)
                .get()
                .await()
            if (!legacyPhoneSnap.isEmpty) {
                return "Este número de teléfono ya está registrado."
            }

            null
        } catch (_: Exception) {
            null
        }
    }

    fun registerClient(
        name: String,
        phone: String,
        expectedDigits: Int,
        rawLocalDigits: String,
        email: String,
        pass: String
    ) {
        _uiState.value = AuthUiState.Loading
        viewModelScope.launch {
            try {
                val error = validateAndCheckDuplicates(name, phone, expectedDigits, rawLocalDigits, email, pass)
                if (error != null) {
                    _uiState.value = AuthUiState.Error(error)
                    return@launch
                }

                val result = authService.registerClient(
                    name.trim(),
                    phone.trim(),
                    email.trim().lowercase(),
                    pass
                )
                result.fold(
                    onSuccess = { user -> _uiState.value = AuthUiState.Success(user) },
                    onFailure = { err -> _uiState.value = AuthUiState.Error(err.localizedMessage ?: "Fallo al registrar usuario") }
                )
            } catch (e: Exception) {
                _uiState.value = AuthUiState.Error(e.localizedMessage ?: "Fallo al registrar usuario")
            }
        }
    }

    fun registerVet(
        name: String,
        phone: String,
        expectedDigits: Int,
        rawLocalDigits: String,
        email: String,
        pass: String,
        license: String,
        clinicName: String,
        clinicAddress: String,
        isEmergency24h: Boolean,
        latitude: Double = 19.2838,
        longitude: Double = -99.6833
    ) {
        val cleanLicense = license.filter { it.isDigit() }
        if (cleanLicense.length !in 7..8) {
            _uiState.value = AuthUiState.Error("La cédula profesional debe tener 7 u 8 dígitos numéricos.")
            return
        }
        if (clinicName.trim().length < 3) {
            _uiState.value = AuthUiState.Error("Ingresa el nombre del consultorio o clínica.")
            return
        }
        if (clinicAddress.isBlank()) {
            _uiState.value = AuthUiState.Error("Selecciona la ubicación de la clínica en el mapa.")
            return
        }

        _uiState.value = AuthUiState.Loading
        viewModelScope.launch {
            try {
                val error = validateAndCheckDuplicates(name, phone, expectedDigits, rawLocalDigits, email, pass)
                if (error != null) {
                    _uiState.value = AuthUiState.Error(error)
                    return@launch
                }

                val result = authService.registerVet(
                    name.trim(),
                    phone.trim(),
                    email.trim().lowercase(),
                    pass,
                    cleanLicense,
                    clinicName.trim(),
                    clinicAddress.trim(),
                    isEmergency24h,
                    latitude,
                    longitude
                )
                result.fold(
                    onSuccess = { user -> _uiState.value = AuthUiState.Success(user) },
                    onFailure = { err -> _uiState.value = AuthUiState.Error(err.localizedMessage ?: "Fallo al registrar médico") }
                )
            } catch (e: Exception) {
                _uiState.value = AuthUiState.Error(e.localizedMessage ?: "Fallo al registrar médico")
            }
        }
    }

    fun resetState() {
        _uiState.value = AuthUiState.Idle
    }

    fun logout() {
        try {
            authService.logout()
        } catch (_: Exception) {
        }
        _uiState.value = AuthUiState.Idle
    }

    fun sendPasswordReset(email: String, onResult: (String) -> Unit) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            onResult("Escribe un correo electrónico válido arriba para verificar tu cuenta.")
            return
        }
        firestore.collection("usuarios")
            .whereEqualTo("email", cleanEmail)
            .get()
            .addOnSuccessListener { snap ->
                if (snap.isEmpty) {
                    onResult("No existe ninguna cuenta registrada en VetPoint con el correo $cleanEmail.")
                } else {
                    FirebaseAuth.getInstance()
                        .sendPasswordResetEmail(cleanEmail)
                        .addOnSuccessListener {
                            onResult("Cuenta verificada. Enlace de recuperación enviado a $cleanEmail")
                        }
                        .addOnFailureListener { e ->
                            onResult(e.localizedMessage ?: "No se pudo enviar el correo de recuperación.")
                        }
                }
            }
            .addOnFailureListener { e ->
                onResult("Error al verificar cuenta: ${e.localizedMessage}")
            }
    }
}
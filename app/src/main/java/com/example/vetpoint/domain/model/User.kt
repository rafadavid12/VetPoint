package com.example.vetpoint.domain.model

enum class UserRole {
    CLIENT,
    VET,
    SUPERADMIN
}

data class User(
    val uid: String = "",
    val email: String = "",
    val fullName: String = "",
    val phone: String = "",
    val role: UserRole = UserRole.CLIENT,
    val isActive: Boolean = true,
    // Atributos exclusivos del rol Veterinario
    val professionalLicense: String = "",
    val clinicId: String = ""
)
package com.example.vetpoint.domain.model

data class Pet(
    val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val species: String = "Canino", // Canino, Felino, Ave, Exótico, etc.
    val breed: String = "",
    val ageYears: Int = 0,
    val ageMonths: Int = 0,
    val weightKg: Double = 0.0,
    val photoBase64: String = "", // Imagen comprimida sin costo de Storage
    val qrCodePayload: String = "", // Identificador para la placa del collar
    val isLost: Boolean = false // Bandera de extravío
) {
    fun formattedAge(): String {
        val y = ageYears.coerceAtLeast(0)
        val m = ageMonths.coerceIn(0, 11)
        return when {
            y > 0 && m > 0 -> "$y ${if (y == 1) "año" else "años"} y $m ${if (m == 1) "mes" else "meses"}"
            y > 0 -> "$y ${if (y == 1) "año" else "años"}"
            m > 0 -> "$m ${if (m == 1) "mes" else "meses"}"
            else -> "Recién nacido"
        }
    }
}
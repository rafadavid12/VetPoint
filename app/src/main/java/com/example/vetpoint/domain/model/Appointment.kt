package com.example.vetpoint.domain.model

enum class AppointmentStatus {
    PENDIENTE,
    CONFIRMADA,
    COMPLETADA,
    CANCELADA
}

data class Appointment(
    val id: String = "",
    val clinicId: String = "",
    val clientUid: String = "",
    val petId: String = "",
    val serviceName: String = "",
    val servicePrice: Double = 0.0,
    val paymentMethod: String = "Efectivo en Clínica", // "Tarjeta", "PayPal", "Efectivo en Clínica", "REEMBOLSADO"
    val paymentStatus: String = "PENDIENTE",           // "PAGADO", "PENDIENTE", "REEMBOLSADO"
    val paymentFolio: String = "",
    val date: String = "",
    val timeSlot: String = "",
    val notes: String = "",
    val status: AppointmentStatus = AppointmentStatus.PENDIENTE,
    val diagnosis: String = "",
    val prescription: String = "",
    val vetName: String = "",
    val vetLicense: String = ""
)
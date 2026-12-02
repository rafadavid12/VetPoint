package com.example.vetpoint.domain.model

data class ClinicService(
    val name: String = "",
    val price: Double = 0.0
)

data class Clinic(
    val id: String = "",
    val vetUid: String = "",
    val name: String = "",
    val address: String = "",
    val phone: String = "7221000000",
    val latitude: Double = 19.2838,
    val longitude: Double = -99.6833,
    val openingTime: String = "08:00",
    val closingTime: String = "20:00",
    val isEmergency24h: Boolean = false,
    val services: List<ClinicService> = emptyList(),
    val ratingAverage: Double = 5.0,
    val totalReviews: Int = 0,
    val isApproved: Boolean = false
)
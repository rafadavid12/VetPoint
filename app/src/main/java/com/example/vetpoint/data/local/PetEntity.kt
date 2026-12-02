package com.example.vetpoint.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.vetpoint.domain.model.Pet

@Entity(tableName = "pets")
data class PetEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val species: String,
    val breed: String,
    val ageYears: Int,
    val ageMonths: Int = 0,
    val weightKg: Double,
    val photoBase64: String,
    val qrCodePayload: String,
    val isLost: Boolean
)

fun PetEntity.toDomain(): Pet = Pet(
    id = id,
    ownerUid = ownerUid,
    name = name,
    species = species,
    breed = breed,
    ageYears = ageYears,
    ageMonths = ageMonths,
    weightKg = weightKg,
    photoBase64 = photoBase64,
    qrCodePayload = qrCodePayload,
    isLost = isLost
)

fun Pet.toEntity(): PetEntity = PetEntity(
    id = id,
    ownerUid = ownerUid,
    name = name,
    species = species,
    breed = breed,
    ageYears = ageYears,
    ageMonths = ageMonths,
    weightKg = weightKg,
    photoBase64 = photoBase64,
    qrCodePayload = qrCodePayload,
    isLost = isLost
)
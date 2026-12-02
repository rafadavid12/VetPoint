package com.example.vetpoint.data.remote

import android.content.Context
import com.example.vetpoint.data.local.AppDatabase
import com.example.vetpoint.data.local.toDomain
import com.example.vetpoint.data.local.toEntity
import com.example.vetpoint.domain.model.Clinic
import com.example.vetpoint.domain.model.ClinicService
import com.example.vetpoint.domain.model.Pet
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class ClientService(context: Context? = null) {

    private val firestore = FirebaseFirestore.getInstance()
    private val petDao = context?.let { AppDatabase.getInstance(it).petDao() }
    private val scope = CoroutineScope(Dispatchers.IO)

    fun getPetsByOwner(ownerUid: String): Flow<List<Pet>> = callbackFlow {
        if (petDao != null) {
            scope.launch {
                val cached = petDao.getPetsByOwner(ownerUid).firstOrNull().orEmpty()
                if (cached.isNotEmpty()) {
                    trySend(cached.map { it.toDomain() })
                }
            }
        }

        val listener = firestore.collection("mascotas")
            .whereEqualTo("ownerUid", ownerUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener

                val pets = snapshot?.documents?.mapNotNull { doc ->
                    Pet(
                        id = doc.id,
                        ownerUid = doc.getString("ownerUid") ?: "",
                        name = doc.getString("name") ?: "",
                        species = doc.getString("species") ?: "Canino",
                        breed = doc.getString("breed") ?: "",
                        ageYears = doc.getLong("ageYears")?.toInt() ?: 0,
                        ageMonths = doc.getLong("ageMonths")?.toInt() ?: 0,
                        weightKg = doc.getDouble("weightKg") ?: 5.0,
                        photoBase64 = doc.getString("photoBase64") ?: "",
                        qrCodePayload = doc.getString("qrCodePayload") ?: "vetpoint://pet/${doc.id}",
                        isLost = doc.getBoolean("isLost") ?: false
                    )
                } ?: emptyList()

                if (petDao != null) {
                    scope.launch {
                        petDao.deletePetsByOwner(ownerUid)
                        if (pets.isNotEmpty()) {
                            petDao.insertPets(pets.map { it.toEntity() })
                        }
                    }
                }

                trySend(pets)
            }
        awaitClose { listener.remove() }
    }

    suspend fun addPet(pet: Pet): Result<Unit> = suspendCancellableCoroutine { continuation ->
        val docRef = firestore.collection("mascotas").document()
        val petMap = hashMapOf(
            "id" to docRef.id,
            "ownerUid" to pet.ownerUid,
            "name" to pet.name,
            "species" to pet.species,
            "breed" to pet.breed,
            "ageYears" to pet.ageYears,
            "ageMonths" to pet.ageMonths,
            "weightKg" to pet.weightKg,
            "photoBase64" to pet.photoBase64,
            "qrCodePayload" to "vetpoint://pet/${docRef.id}",
            "isLost" to pet.isLost,
            "createdAt" to System.currentTimeMillis()
        )

        docRef.set(petMap)
            .addOnSuccessListener {
                if (petDao != null) {
                    scope.launch {
                        petDao.insertPet(
                            pet.copy(
                                id = docRef.id,
                                qrCodePayload = "vetpoint://pet/${docRef.id}"
                            ).toEntity()
                        )
                    }
                }
                continuation.resume(Result.success(Unit))
            }
            .addOnFailureListener { e ->
                continuation.resume(Result.failure(e))
            }
    }

    suspend fun updatePetLocal(pet: Pet) {
        petDao?.insertPet(pet.toEntity())
    }

    suspend fun removePetLocal(petId: String) {
        petDao?.deletePetById(petId)
    }

    fun getClinics(): Flow<List<Clinic>> = callbackFlow {
        val listener = firestore.collection("clinicas")
            .whereEqualTo("isApproved", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val clinics = snapshot?.documents?.mapNotNull { doc ->
                    val rawServices = doc.get("services") as? List<*> ?: emptyList<Any>()
                    val parsedServices = rawServices.mapNotNull { item ->
                        val map = item as? Map<*, *>
                        if (map != null) {
                            ClinicService(
                                name = map["name"]?.toString() ?: "",
                                price = (map["price"] as? Number)?.toDouble() ?: 0.0
                            )
                        } else null
                    }
                    Clinic(
                        id = doc.id,
                        vetUid = doc.getString("vetUid") ?: "",
                        name = doc.getString("name") ?: "",
                        address = doc.getString("address") ?: "",
                        phone = doc.getString("phone") ?: "7221000000",
                        latitude = doc.getDouble("latitude") ?: 19.2838,
                        longitude = doc.getDouble("longitude") ?: -99.6833,
                        openingTime = doc.getString("openingTime") ?: "09:00",
                        closingTime = doc.getString("closingTime") ?: "19:00",
                        isEmergency24h = doc.getBoolean("isEmergency24h") ?: false,
                        services = parsedServices,
                        ratingAverage = doc.getDouble("ratingAverage") ?: 5.0,
                        totalReviews = doc.getLong("totalReviews")?.toInt() ?: 0,
                        isApproved = doc.getBoolean("isApproved") ?: false
                    )
                } ?: emptyList()
                trySend(clinics)
            }
        awaitClose { listener.remove() }
    }
}
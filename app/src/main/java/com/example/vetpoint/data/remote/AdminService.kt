package com.example.vetpoint.data.remote

import com.example.vetpoint.domain.model.Clinic
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AdminService {
    private val firestore = FirebaseFirestore.getInstance()

    // Obtener todas las clínicas (aprobadas y pendientes de validación)
    fun getAllClinics(): Flow<List<Clinic>> = callbackFlow {
        val listener = firestore.collection("clinicas")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val clinics = snapshot?.documents?.mapNotNull { doc ->
                    Clinic(
                        id = doc.id,
                        vetUid = doc.getString("vetUid") ?: "",
                        name = doc.getString("name") ?: "Consultorio Veterinario",
                        address = doc.getString("address") ?: "Sin dirección",
                        openingTime = doc.getString("openingTime") ?: "09:00",
                        closingTime = doc.getString("closingTime") ?: "19:00",
                        isEmergency24h = doc.getBoolean("isEmergency24h") ?: false,
                        ratingAverage = doc.getDouble("ratingAverage") ?: 5.0,
                        totalReviews = doc.getLong("totalReviews")?.toInt() ?: 0,
                        isApproved = doc.getBoolean("isApproved") ?: false
                    )
                } ?: emptyList()
                trySend(clinics)
            }
        awaitClose { listener.remove() }
    }

    // Aprobar o desaprobar clínica y cuenta médica
    suspend fun setClinicApproval(clinicId: String, vetUid: String, approve: Boolean): Result<Unit> = suspendCancellableCoroutine { cont ->
        val batch = firestore.batch()
        batch.update(firestore.collection("clinicas").document(clinicId), "isApproved", approve)
        if (vetUid.isNotBlank()) {
            batch.update(firestore.collection("usuarios").document(vetUid), "isActive", approve)
        }
        batch.commit()
            .addOnSuccessListener { cont.resume(Result.success(Unit)) }
            .addOnFailureListener { cont.resume(Result.failure(it)) }
    }
}
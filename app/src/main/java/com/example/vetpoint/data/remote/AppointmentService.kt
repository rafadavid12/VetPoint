package com.example.vetpoint.data.remote

import com.example.vetpoint.domain.model.Appointment
import com.example.vetpoint.domain.model.AppointmentStatus
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AppointmentService {
    private val firestore = FirebaseFirestore.getInstance()

    fun getBookedSlots(clinicId: String, date: String): Flow<List<String>> = callbackFlow {
        val listener = firestore.collection("citas")
            .whereEqualTo("clinicId", clinicId)
            .whereEqualTo("date", date)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val booked = snapshot?.documents?.mapNotNull { doc ->
                    val status = doc.getString("status") ?: ""
                    if (status != AppointmentStatus.CANCELADA.name) {
                        doc.getString("timeSlot")
                    } else null
                } ?: emptyList()
                trySend(booked)
            }
        awaitClose { listener.remove() }
    }

    suspend fun scheduleAppointment(appointment: Appointment): Result<Unit> = suspendCancellableCoroutine { cont ->
        val query = firestore.collection("citas")
            .whereEqualTo("clinicId", appointment.clinicId)
            .whereEqualTo("date", appointment.date)
            .whereEqualTo("timeSlot", appointment.timeSlot)

        query.get().addOnSuccessListener { snapshot ->
            val hasCollision = snapshot.documents.any { doc ->
                doc.getString("status") != AppointmentStatus.CANCELADA.name
            }
            if (hasCollision) {
                cont.resume(Result.failure(Exception("El horario seleccionado ya fue ocupado. Por favor selecciona otro.")))
            } else {
                val docRef = firestore.collection("citas").document()
                val appointmentMap = hashMapOf(
                    "id" to docRef.id,
                    "clinicId" to appointment.clinicId,
                    "clientUid" to appointment.clientUid,
                    "petId" to appointment.petId,
                    "serviceName" to appointment.serviceName,
                    "servicePrice" to appointment.servicePrice,
                    "paymentMethod" to appointment.paymentMethod,
                    "paymentStatus" to appointment.paymentStatus,
                    "paymentFolio" to appointment.paymentFolio,
                    "date" to appointment.date,
                    "timeSlot" to appointment.timeSlot,
                    "notes" to appointment.notes,
                    "status" to appointment.status.name,
                    "diagnosis" to "",
                    "prescription" to "",
                    "vetName" to "",
                    "vetLicense" to "",
                    "createdAt" to System.currentTimeMillis()
                )
                docRef.set(appointmentMap)
                    .addOnSuccessListener { cont.resume(Result.success(Unit)) }
                    .addOnFailureListener { cont.resume(Result.failure(it)) }
            }
        }.addOnFailureListener { cont.resume(Result.failure(it)) }
    }

    fun getClinicAppointments(clinicId: String): Flow<List<Appointment>> = callbackFlow {
        val listener = firestore.collection("citas")
            .whereEqualTo("clinicId", clinicId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val appointments = snapshot?.documents?.mapNotNull { doc ->
                    parseAppointment(doc)
                } ?: emptyList()
                trySend(appointments)
            }
        awaitClose { listener.remove() }
    }

    fun getClientAppointments(clientUid: String): Flow<List<Appointment>> = callbackFlow {
        val listener = firestore.collection("citas")
            .whereEqualTo("clientUid", clientUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val appointments = snapshot?.documents?.mapNotNull { doc ->
                    parseAppointment(doc)
                } ?: emptyList()
                trySend(appointments)
            }
        awaitClose { listener.remove() }
    }

    suspend fun updateStatus(appointmentId: String, newStatus: AppointmentStatus): Result<Unit> = suspendCancellableCoroutine { cont ->
        firestore.collection("citas").document(appointmentId)
            .update("status", newStatus.name)
            .addOnSuccessListener { cont.resume(Result.success(Unit)) }
            .addOnFailureListener { cont.resume(Result.failure(it)) }
    }

    suspend fun savePrescription(
        appointmentId: String,
        diagnosis: String,
        prescription: String,
        vetName: String = "",
        vetLicense: String = ""
    ): Result<Unit> = suspendCancellableCoroutine { cont ->
        val updates = mapOf(
            "diagnosis" to diagnosis,
            "prescription" to prescription,
            "vetName" to vetName,
            "vetLicense" to vetLicense,
            "status" to AppointmentStatus.COMPLETADA.name
        )
        firestore.collection("citas").document(appointmentId)
            .update(updates)
            .addOnSuccessListener { cont.resume(Result.success(Unit)) }
            .addOnFailureListener { cont.resume(Result.failure(it)) }
    }

    private fun parseAppointment(doc: com.google.firebase.firestore.DocumentSnapshot): Appointment {
        val statusStr = doc.getString("status") ?: "PENDIENTE"
        val status = try { AppointmentStatus.valueOf(statusStr) } catch (_: Exception) { AppointmentStatus.PENDIENTE }
        val priceVal = (doc.get("servicePrice") as? Number)?.toDouble() ?: 0.0
        return Appointment(
            id = doc.id,
            clinicId = doc.getString("clinicId") ?: "",
            clientUid = doc.getString("clientUid") ?: "",
            petId = doc.getString("petId") ?: "",
            serviceName = doc.getString("serviceName") ?: "Consulta General",
            servicePrice = priceVal,
            paymentMethod = doc.getString("paymentMethod") ?: "Efectivo en Clínica",
            paymentStatus = doc.getString("paymentStatus") ?: "PENDIENTE",
            paymentFolio = doc.getString("paymentFolio") ?: "",
            date = doc.getString("date") ?: "",
            timeSlot = doc.getString("timeSlot") ?: "",
            notes = doc.getString("notes") ?: "",
            status = status,
            diagnosis = doc.getString("diagnosis") ?: "",
            prescription = doc.getString("prescription") ?: "",
            vetName = doc.getString("vetName") ?: "",
            vetLicense = doc.getString("vetLicense") ?: ""
        )
    }
}
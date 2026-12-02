package com.example.vetpoint.ui.screens.client

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vetpoint.core.utils.NotificationUtils
import com.example.vetpoint.core.utils.PdfUtils
import com.example.vetpoint.data.remote.AppointmentService
import com.example.vetpoint.data.remote.ClientService
import com.example.vetpoint.domain.model.Appointment
import com.example.vetpoint.domain.model.AppointmentStatus
import com.example.vetpoint.domain.model.Clinic
import com.example.vetpoint.domain.model.Pet
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

data class PendingPayPalBooking(
    val clinicId: String,
    val clinicName: String,
    val clientUid: String,
    val clientName: String,
    val petId: String,
    val petName: String,
    val serviceName: String,
    val servicePrice: Double,
    val dateKey: String,
    val timeSlot: String,
    val notes: String
)

class ClientViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val clientService = ClientService(application)
    private val appointmentService = AppointmentService()
    private val firestore = FirebaseFirestore.getInstance()
    private val prefs = application.getSharedPreferences("vetpoint_paypal_pending", Context.MODE_PRIVATE)

    private val _pets = MutableStateFlow<List<Pet>>(emptyList())
    val pets: StateFlow<List<Pet>> = _pets.asStateFlow()

    private val _clinics = MutableStateFlow<List<Clinic>>(emptyList())
    val clinics: StateFlow<List<Clinic>> = _clinics.asStateFlow()

    private val _myAppointments = MutableStateFlow<List<Appointment>>(emptyList())
    val myAppointments: StateFlow<List<Appointment>> = _myAppointments.asStateFlow()

    private val _filterEmergencyOnly = MutableStateFlow(false)
    val filterEmergencyOnly: StateFlow<Boolean> = _filterEmergencyOnly.asStateFlow()

    private val _bookedSlots = MutableStateFlow<List<String>>(emptyList())
    val bookedSlots: StateFlow<List<String>> = _bookedSlots.asStateFlow()

    private val _appointmentError = MutableStateFlow<String?>(null)
    val appointmentError: StateFlow<String?> = _appointmentError.asStateFlow()

    private val _pendingPayPal = MutableStateFlow<PendingPayPalBooking?>(loadPendingFromPrefs())
    val pendingPayPal: StateFlow<PendingPayPalBooking?> = _pendingPayPal.asStateFlow()

    private var previousAppointmentsMap: Map<String, AppointmentStatus>? = null
    private val chatListeners = mutableMapOf<String, ListenerRegistration>()
    private val knownMessageCounts = mutableMapOf<String, Int>()
    private var currentClientUid: String = ""
    private var loadDataJob: Job? = null

    private fun loadPendingFromPrefs(): PendingPayPalBooking? {
        val raw = prefs.getString("pending_json", null) ?: return null
        return try {
            val obj = JSONObject(raw)
            PendingPayPalBooking(
                clinicId = obj.getString("clinicId"),
                clinicName = obj.getString("clinicName"),
                clientUid = obj.getString("clientUid"),
                clientName = obj.getString("clientName"),
                petId = obj.getString("petId"),
                petName = obj.getString("petName"),
                serviceName = obj.getString("serviceName"),
                servicePrice = obj.getDouble("servicePrice"),
                dateKey = obj.getString("dateKey"),
                timeSlot = obj.getString("timeSlot"),
                notes = obj.getString("notes")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun setPendingPayPalBooking(booking: PendingPayPalBooking?) {
        _pendingPayPal.value = booking
        if (booking == null) {
            prefs.edit().remove("pending_json").apply()
        } else {
            val obj = JSONObject().apply {
                put("clinicId", booking.clinicId)
                put("clinicName", booking.clinicName)
                put("clientUid", booking.clientUid)
                put("clientName", booking.clientName)
                put("petId", booking.petId)
                put("petName", booking.petName)
                put("serviceName", booking.serviceName)
                put("servicePrice", booking.servicePrice)
                put("dateKey", booking.dateKey)
                put("timeSlot", booking.timeSlot)
                put("notes", booking.notes)
            }
            prefs.edit().putString("pending_json", obj.toString()).apply()
        }
    }

    fun confirmPendingPayPalBooking(onSuccess: (Appointment, File?) -> Unit) {
        val pending = _pendingPayPal.value ?: loadPendingFromPrefs() ?: return
        val folio = "PP-${System.currentTimeMillis().toString().takeLast(8)}"
        val buyerEmail = "sb-q843sx53981721@personal.example.com"
        setPendingPayPalBooking(null)

        scheduleAppointmentWithPayment(
            clinicId = pending.clinicId,
            clientUid = pending.clientUid,
            petId = pending.petId,
            serviceName = pending.serviceName,
            servicePrice = pending.servicePrice,
            paymentMethod = "PayPal ($buyerEmail)",
            paymentStatus = "PAGADO",
            paymentFolio = folio,
            date = pending.dateKey,
            timeSlot = pending.timeSlot,
            notes = pending.notes,
            onSuccess = { appt ->
                val appContext = getApplication<Application>()
                NotificationUtils.showNotification(
                    context = appContext,
                    title = "Pago PayPal Confirmado · VetPoint",
                    message = "${pending.petName} el ${pending.dateKey} a las ${pending.timeSlot} hrs en ${pending.clinicName}."
                )
                val receiptPdf = PdfUtils.generatePaymentReceiptPdf(
                    context = appContext,
                    folio = folio,
                    clinicName = pending.clinicName,
                    clientName = pending.clientName,
                    petName = pending.petName,
                    serviceName = pending.serviceName,
                    amount = pending.servicePrice,
                    paymentMethod = "PayPal ($buyerEmail)",
                    paymentStatus = "PAGADO",
                    appointmentDate = pending.dateKey,
                    timeSlot = pending.timeSlot
                )
                onSuccess(appt, receiptPdf)
            }
        )
    }

    fun loadData(ownerUid: String) {
        if (ownerUid.isBlank()) return
        if (currentClientUid != ownerUid) {
            _pets.value = emptyList()
            _myAppointments.value = emptyList()
            previousAppointmentsMap = null
            chatListeners.values.forEach { it.remove() }
            chatListeners.clear()
            knownMessageCounts.clear()
        }
        currentClientUid = ownerUid
        _pendingPayPal.value = loadPendingFromPrefs()?.takeIf { it.clientUid == ownerUid }
        loadDataJob?.cancel()

        loadDataJob = viewModelScope.launch {
            launch {
                clientService.getPetsByOwner(ownerUid).collect { _pets.value = it }
            }
            launch {
                clientService.getClinics().collect { _clinics.value = it }
            }
            launch {
                appointmentService.getClientAppointments(ownerUid).collect { list ->
                    val appContext = getApplication<Application>()
                    val prev = previousAppointmentsMap
                    if (prev != null) {
                        list.forEach { appt ->
                            val oldStatus = prev[appt.id]
                            if (oldStatus != null && oldStatus != appt.status) {
                                val title = when (appt.status) {
                                    AppointmentStatus.CONFIRMADA -> "¡Cita Confirmada por la Clínica!"
                                    AppointmentStatus.CANCELADA -> "Cita Cancelada"
                                    AppointmentStatus.COMPLETADA -> "Consulta Concluida · Receta Lista"
                                    else -> "Cita Pendiente"
                                }
                                NotificationUtils.showNotification(
                                    context = appContext,
                                    title = title,
                                    message = "${appt.serviceName} (${appt.date} · ${appt.timeSlot} hrs) ahora está ${appt.status.name}."
                                )
                            }
                        }
                    }
                    previousAppointmentsMap = list.associate { it.id to it.status }
                    _myAppointments.value = list
                    attachChatMessageListeners(list)
                }
            }
        }
    }

    private fun attachChatMessageListeners(appointments: List<Appointment>) {
        val appContext = getApplication<Application>()
        appointments.forEach { appt ->
            if (!chatListeners.containsKey(appt.id)) {
                val reg = firestore.collection("chats")
                    .document("cita_${appt.id}")
                    .collection("mensajes")
                    .addSnapshotListener { snap, _ ->
                        if (snap != null) {
                            val count = snap.size()
                            val prevCount = knownMessageCounts[appt.id]
                            if (prevCount != null && count > prevCount) {
                                val lastDoc = snap.documents.maxByOrNull { it.getLong("timestamp") ?: 0L }
                                val senderUid = lastDoc?.getString("senderUid") ?: ""
                                val senderName = lastDoc?.getString("senderName") ?: "Veterinaria"
                                val text = lastDoc?.getString("text") ?: ""
                                if (senderUid.isNotBlank() && senderUid != currentClientUid) {
                                    NotificationUtils.showNotification(
                                        context = appContext,
                                        title = "Mensaje de $senderName",
                                        message = text
                                    )
                                }
                            }
                            knownMessageCounts[appt.id] = count
                        }
                    }
                chatListeners[appt.id] = reg
            }
        }
    }

    fun toggleEmergencyFilter() {
        _filterEmergencyOnly.value = !_filterEmergencyOnly.value
    }

    fun registerPet(
        ownerUid: String,
        name: String,
        species: String,
        breed: String,
        ageYears: Int,
        ageMonths: Int,
        weight: Double,
        photoBase64: String = "",
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val extraYears = ageMonths / 12
            val finalMonths = ageMonths % 12
            val newPet = Pet(
                ownerUid = ownerUid,
                name = name.trim(),
                species = species,
                breed = breed.trim(),
                ageYears = (ageYears + extraYears).coerceAtLeast(0),
                ageMonths = finalMonths.coerceAtLeast(0),
                weightKg = weight,
                photoBase64 = photoBase64
            )
            clientService.addPet(newPet)
            onDone()
        }
    }

    fun updatePetDetails(
        pet: Pet,
        name: String,
        species: String,
        breed: String,
        ageYears: Int,
        ageMonths: Int,
        weight: Double,
        photoBase64: String,
        onDone: () -> Unit
    ) {
        val extraYears = ageMonths / 12
        val finalMonths = ageMonths % 12
        val updatedPet = pet.copy(
            name = name.trim().ifBlank { pet.name },
            species = species.ifBlank { pet.species },
            breed = breed.trim(),
            ageYears = (ageYears + extraYears).coerceAtLeast(0),
            ageMonths = finalMonths.coerceAtLeast(0),
            weightKg = weight,
            photoBase64 = photoBase64
        )
        viewModelScope.launch {
            clientService.updatePetLocal(updatedPet)
        }
        firestore.collection("mascotas").document(pet.id)
            .update(
                mapOf(
                    "name" to updatedPet.name,
                    "species" to updatedPet.species,
                    "breed" to updatedPet.breed,
                    "ageYears" to updatedPet.ageYears,
                    "ageMonths" to updatedPet.ageMonths,
                    "weightKg" to updatedPet.weightKg,
                    "photoBase64" to updatedPet.photoBase64
                )
            )
            .addOnSuccessListener { onDone() }
    }

    fun deletePet(petId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            clientService.removePetLocal(petId)
        }
        firestore.collection("mascotas").document(petId)
            .delete()
            .addOnSuccessListener { onDone() }
    }

    fun loadBookedSlots(clinicId: String, date: String) {
        viewModelScope.launch {
            appointmentService.getBookedSlots(clinicId, date).collect {
                _bookedSlots.value = it
            }
        }
    }

    fun scheduleAppointmentWithPayment(
        clinicId: String,
        clientUid: String,
        petId: String,
        serviceName: String,
        servicePrice: Double,
        paymentMethod: String,
        paymentStatus: String,
        paymentFolio: String,
        date: String,
        timeSlot: String,
        notes: String,
        onSuccess: (Appointment) -> Unit
    ) {
        viewModelScope.launch {
            _appointmentError.value = null
            val appointment = Appointment(
                clinicId = clinicId,
                clientUid = clientUid,
                petId = petId,
                serviceName = serviceName,
                servicePrice = servicePrice,
                paymentMethod = paymentMethod,
                paymentStatus = paymentStatus,
                paymentFolio = paymentFolio,
                date = date,
                timeSlot = timeSlot,
                notes = notes,
                status = AppointmentStatus.PENDIENTE
            )
            val result = appointmentService.scheduleAppointment(appointment)
            result.fold(
                onSuccess = { onSuccess(appointment) },
                onFailure = { _appointmentError.value = it.localizedMessage ?: "Horario no disponible." }
            )
        }
    }

    fun cancelAppointmentWithRefund(appointment: Appointment, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val wasPaid = appointment.paymentStatus == "PAGADO"
            val updates = if (wasPaid) {
                mapOf(
                    "status" to AppointmentStatus.CANCELADA.name,
                    "paymentStatus" to "REEMBOLSADO"
                )
            } else {
                mapOf(
                    "status" to AppointmentStatus.CANCELADA.name,
                    "paymentStatus" to "CANCELADO"
                )
            }
            firestore.collection("citas").document(appointment.id)
                .update(updates)
                .addOnSuccessListener { onDone(wasPaid) }
        }
    }

    fun clearAppointmentError() {
        _appointmentError.value = null
    }

    override fun onCleared() {
        loadDataJob?.cancel()
        chatListeners.values.forEach { it.remove() }
        super.onCleared()
    }
}
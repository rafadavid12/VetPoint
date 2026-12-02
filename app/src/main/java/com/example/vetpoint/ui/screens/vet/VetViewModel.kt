package com.example.vetpoint.ui.screens.vet

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vetpoint.core.utils.NotificationUtils
import com.example.vetpoint.data.remote.AppointmentService
import com.example.vetpoint.domain.model.Appointment
import com.example.vetpoint.domain.model.AppointmentStatus
import com.example.vetpoint.domain.model.Clinic
import com.example.vetpoint.domain.model.ClinicService
import com.example.vetpoint.domain.model.Pet
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TimeFilter { HOY, ESTE_MES, TODAS }

data class SosReportItem(
    val id: String = "",
    val mediaType: String = "PHOTO",
    val photoBase64: String = "",
    val latitude: Double = 19.2838,
    val longitude: Double = -99.6833,
    val description: String = "",
    val timestamp: Long = 0L
)

class VetViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val appointmentService = AppointmentService()
    private val firestore = FirebaseFirestore.getInstance()

    private val _rawAppointments = MutableStateFlow<List<Appointment>>(emptyList())
    val allAppointments: StateFlow<List<Appointment>> = _rawAppointments.asStateFlow()

    private val _timeFilter = MutableStateFlow(TimeFilter.TODAS)
    val timeFilter: StateFlow<TimeFilter> = _timeFilter.asStateFlow()

    private val _statusFilter = MutableStateFlow<AppointmentStatus?>(null)
    val statusFilter: StateFlow<AppointmentStatus?> = _statusFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filteredAppointments = MutableStateFlow<List<Appointment>>(emptyList())
    val filteredAppointments: StateFlow<List<Appointment>> = _filteredAppointments.asStateFlow()

    private val _clinic = MutableStateFlow<Clinic?>(null)
    val clinic: StateFlow<Clinic?> = _clinic.asStateFlow()

    private val _sosReports = MutableStateFlow<List<SosReportItem>>(emptyList())
    val sosReports: StateFlow<List<SosReportItem>> = _sosReports.asStateFlow()

    private var previousAppointmentsMap: Map<String, AppointmentStatus>? = null
    private val chatListeners = mutableMapOf<String, ListenerRegistration>()
    private val knownMessageCounts = mutableMapOf<String, Int>()
    private var currentVetUid: String = ""

    fun loadClinicData(clinicId: String, vetUid: String = "") {
        if (clinicId.isBlank()) return
        currentVetUid = vetUid
        loadClinicAppointments(clinicId)
        listenClinicInfo(clinicId)
        listenLostPetReports()
    }

    private fun listenClinicInfo(clinicId: String) {
        firestore.collection("clinicas").document(clinicId)
            .addSnapshotListener { doc, _ ->
                if (doc != null && doc.exists()) {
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
                    _clinic.value = Clinic(
                        id = doc.id,
                        vetUid = doc.getString("vetUid") ?: "",
                        name = doc.getString("name") ?: "Consultorio Veterinario",
                        address = doc.getString("address") ?: "",
                        phone = doc.getString("phone") ?: "7221000000",
                        latitude = doc.getDouble("latitude") ?: 19.2838,
                        longitude = doc.getDouble("longitude") ?: -99.6833,
                        openingTime = doc.getString("openingTime") ?: "08:00",
                        closingTime = doc.getString("closingTime") ?: "20:00",
                        isEmergency24h = doc.getBoolean("isEmergency24h") ?: false,
                        services = parsedServices,
                        isApproved = doc.getBoolean("isApproved") ?: true
                    )
                }
            }
    }

    private fun listenLostPetReports() {
        firestore.collection("reportes_gps")
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    _sosReports.value = snap.documents.map { d ->
                        SosReportItem(
                            id = d.id,
                            mediaType = d.getString("mediaType") ?: "PHOTO",
                            photoBase64 = d.getString("photoBase64") ?: "",
                            latitude = d.getDouble("latitude") ?: 19.2838,
                            longitude = d.getDouble("longitude") ?: -99.6833,
                            description = d.getString("description") ?: "Reporte de mascota perdida / rescate",
                            timestamp = d.getLong("timestamp") ?: 0L
                        )
                    }.sortedByDescending { it.timestamp }
                }
            }
    }

    fun resolveLostPetReport(reportId: String) {
        firestore.collection("reportes_gps").document(reportId).delete()
    }

    fun updateClinicSettings(
        clinicId: String,
        openingTime: String,
        closingTime: String,
        phone: String,
        isEmergency24h: Boolean,
        services: List<ClinicService>,
        onSuccess: () -> Unit
    ) {
        val servicesList = services.map { mapOf("name" to it.name, "price" to it.price) }
        firestore.collection("clinicas").document(clinicId)
            .update(
                mapOf(
                    "openingTime" to openingTime,
                    "closingTime" to closingTime,
                    "phone" to phone,
                    "isEmergency24h" to isEmergency24h,
                    "services" to servicesList
                )
            )
            .addOnSuccessListener { onSuccess() }
    }

    fun loadClinicAppointments(clinicId: String) {
        viewModelScope.launch {
            appointmentService.getClinicAppointments(clinicId).collect { list ->
                val appContext = getApplication<Application>()
                val prev = previousAppointmentsMap
                if (prev != null) {
                    list.forEach { appt ->
                        val oldStatus = prev[appt.id]
                        if (oldStatus == null) {
                            NotificationUtils.showNotification(
                                context = appContext,
                                title = "Nueva Cita Pendiente · VetPoint",
                                message = "${appt.serviceName} el ${appt.date} a las ${appt.timeSlot} hrs."
                            )
                        } else if (oldStatus != appt.status) {
                            val title = when (appt.status) {
                                AppointmentStatus.CANCELADA -> "Cita Cancelada por el Tutor"
                                AppointmentStatus.CONFIRMADA -> "Cita Confirmada"
                                AppointmentStatus.COMPLETADA -> "Cita Completada"
                                else -> "Cita Pendiente"
                            }
                            NotificationUtils.showNotification(
                                context = appContext,
                                title = title,
                                message = "${appt.serviceName} (${appt.date} · ${appt.timeSlot} hrs)."
                            )
                        }
                    }
                }
                previousAppointmentsMap = list.associate { it.id to it.status }
                _rawAppointments.value = list
                attachChatMessageListeners(list)
                applyFilters()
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
                                val senderName = lastDoc?.getString("senderName") ?: "Tutor"
                                val text = lastDoc?.getString("text") ?: ""
                                if (senderUid.isNotBlank() && senderUid != currentVetUid) {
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

    fun setTimeFilter(filter: TimeFilter) {
        _timeFilter.value = filter
        applyFilters()
    }

    fun setStatusFilter(status: AppointmentStatus?) {
        _statusFilter.value = if (_statusFilter.value == status) null else status
        applyFilters()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        applyFilters()
    }

    private fun applyFilters() {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val currentMonthStr = todayStr.substring(0, 7)

        var result = _rawAppointments.value

        result = when (_timeFilter.value) {
            TimeFilter.HOY -> result.filter { it.date == todayStr }
            TimeFilter.ESTE_MES -> result.filter { it.date.startsWith(currentMonthStr) }
            TimeFilter.TODAS -> result
        }

        if (_statusFilter.value != null) {
            result = result.filter { it.status == _statusFilter.value }
        }

        if (_searchQuery.value.isNotBlank()) {
            val q = _searchQuery.value.trim().lowercase(Locale.ROOT)
            result = result.filter {
                it.serviceName.lowercase(Locale.ROOT).contains(q) ||
                        it.date.contains(q) ||
                        it.petId.lowercase(Locale.ROOT).contains(q) ||
                        it.notes.lowercase(Locale.ROOT).contains(q)
            }
        }

        _filteredAppointments.value = result.sortedWith(compareBy({ it.date }, { it.timeSlot }))
    }

    fun updateStatus(appointmentId: String, newStatus: AppointmentStatus) {
        _rawAppointments.value = _rawAppointments.value.map {
            if (it.id == appointmentId) it.copy(status = newStatus) else it
        }
        applyFilters()
        viewModelScope.launch {
            appointmentService.updateStatus(appointmentId, newStatus)
        }
    }

    fun cancelAppointmentByVet(appointment: Appointment) {
        val wasPaid = appointment.paymentStatus == "PAGADO"
        val nextPayStatus = if (wasPaid) "REEMBOLSADO" else "CANCELADO"
        _rawAppointments.value = _rawAppointments.value.map {
            if (it.id == appointment.id) {
                it.copy(status = AppointmentStatus.CANCELADA, paymentStatus = nextPayStatus)
            } else it
        }
        applyFilters()
        val updates = mapOf(
            "status" to AppointmentStatus.CANCELADA.name,
            "paymentStatus" to nextPayStatus
        )
        firestore.collection("citas").document(appointment.id).update(updates)
    }

    fun markAppointmentPaid(appointment: Appointment) {
        if (appointment.status == AppointmentStatus.CANCELADA || appointment.paymentStatus != "PENDIENTE") return
        _rawAppointments.value = _rawAppointments.value.map {
            if (it.id == appointment.id) it.copy(paymentStatus = "PAGADO") else it
        }
        applyFilters()
        firestore.collection("citas").document(appointment.id)
            .update("paymentStatus", "PAGADO")
    }

    suspend fun fetchPetDetails(rawCodeOrId: String): Pet? {
        val cleanId = rawCodeOrId.removePrefix("vetpoint://pet/").trim()
        if (cleanId.isBlank()) return null
        return try {
            val doc = firestore.collection("mascotas").document(cleanId).get().await()
            if (doc.exists()) {
                Pet(
                    id = doc.id,
                    ownerUid = doc.getString("ownerUid") ?: "",
                    name = doc.getString("name") ?: "Mascota",
                    species = doc.getString("species") ?: "Canino",
                    breed = doc.getString("breed") ?: "",
                    ageYears = doc.getLong("ageYears")?.toInt() ?: 1,
                    weightKg = doc.getDouble("weightKg") ?: 5.0,
                    photoBase64 = doc.getString("photoBase64") ?: "",
                    qrCodePayload = doc.getString("qrCodePayload") ?: "vetpoint://pet/${doc.id}",
                    isLost = doc.getBoolean("isLost") ?: false
                )
            } else null
        } catch (_: Exception) {
            null
        }
    }

    override fun onCleared() {
        chatListeners.values.forEach { it.remove() }
        super.onCleared()
    }
}
package com.example.vetpoint.ui.screens.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vetpoint.data.remote.AdminService
import com.example.vetpoint.domain.model.Appointment
import com.example.vetpoint.domain.model.AppointmentStatus
import com.example.vetpoint.domain.model.Clinic
import com.example.vetpoint.domain.model.User
import com.example.vetpoint.domain.model.UserRole
import com.example.vetpoint.ui.screens.vet.SosReportItem
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdminViewModel(
    private val adminService: AdminService = AdminService()
) : ViewModel() {

    private val firestore = FirebaseFirestore.getInstance()

    private val _clinics = MutableStateFlow<List<Clinic>>(emptyList())
    val clinics: StateFlow<List<Clinic>> = _clinics.asStateFlow()

    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users.asStateFlow()

    private val _allAppointments = MutableStateFlow<List<Appointment>>(emptyList())
    val allAppointments: StateFlow<List<Appointment>> = _allAppointments.asStateFlow()

    private val _sosReports = MutableStateFlow<List<SosReportItem>>(emptyList())
    val sosReports: StateFlow<List<SosReportItem>> = _sosReports.asStateFlow()

    init {
        viewModelScope.launch {
            adminService.getAllClinics().collect { _clinics.value = it }
        }
        listenAllUsers()
        listenAllAppointments()
        listenSosReports()
    }

    private fun listenAllUsers() {
        firestore.collection("usuarios").addSnapshotListener { snap, _ ->
            if (snap != null) {
                _users.value = snap.documents.map { d ->
                    val roleStr = d.getString("role") ?: "CLIENT"
                    val role = try { UserRole.valueOf(roleStr) } catch (_: Exception) { UserRole.CLIENT }
                    User(
                        uid = d.id,
                        email = d.getString("email") ?: "",
                        fullName = d.getString("fullName") ?: "Sin nombre",
                        phone = d.getString("phone") ?: "",
                        role = role,
                        isActive = d.getBoolean("isActive") ?: true,
                        professionalLicense = d.getString("professionalLicense") ?: "",
                        clinicId = d.getString("clinicId") ?: ""
                    )
                }
            }
        }
    }

    private fun listenAllAppointments() {
        firestore.collection("citas").addSnapshotListener { snap, _ ->
            if (snap != null) {
                _allAppointments.value = snap.documents.map { d ->
                    val stStr = d.getString("status") ?: "PENDIENTE"
                    val st = try { AppointmentStatus.valueOf(stStr) } catch (_: Exception) { AppointmentStatus.PENDIENTE }
                    Appointment(
                        id = d.id,
                        clinicId = d.getString("clinicId") ?: "",
                        clientUid = d.getString("clientUid") ?: "",
                        petId = d.getString("petId") ?: "",
                        serviceName = d.getString("serviceName") ?: "",
                        servicePrice = d.getDouble("servicePrice") ?: 0.0,
                        paymentMethod = d.getString("paymentMethod") ?: "Efectivo",
                        paymentStatus = d.getString("paymentStatus") ?: "PENDIENTE",
                        paymentFolio = d.getString("paymentFolio") ?: "",
                        date = d.getString("date") ?: "",
                        timeSlot = d.getString("timeSlot") ?: "",
                        status = st
                    )
                }
            }
        }
    }

    private fun listenSosReports() {
        firestore.collection("reportes_gps").addSnapshotListener { snap, _ ->
            if (snap != null) {
                _sosReports.value = snap.documents.map { d ->
                    SosReportItem(
                        id = d.id,
                        mediaType = d.getString("mediaType") ?: "PHOTO",
                        photoBase64 = d.getString("photoBase64") ?: "",
                        latitude = d.getDouble("latitude") ?: 19.2838,
                        longitude = d.getDouble("longitude") ?: -99.6833,
                        description = d.getString("description") ?: "",
                        timestamp = d.getLong("timestamp") ?: 0L
                    )
                }.sortedByDescending { it.timestamp }
            }
        }
    }

    fun toggleApproval(clinic: Clinic) {
        viewModelScope.launch {
            adminService.setClinicApproval(clinic.id, clinic.vetUid, !clinic.isApproved)
        }
    }

    fun deleteClinic(clinicId: String) {
        firestore.collection("clinicas").document(clinicId).delete()
    }

    fun changeUserRole(uid: String, newRole: UserRole) {
        firestore.collection("usuarios").document(uid).update("role", newRole.name)
    }

    fun toggleUserActive(uid: String, currentActive: Boolean) {
        firestore.collection("usuarios").document(uid).update("isActive", !currentActive)
    }

    fun deleteUserRecord(uid: String) {
        firestore.collection("usuarios").document(uid).delete()
    }

    fun cancelAppointmentAdmin(appointmentId: String) {
        firestore.collection("citas").document(appointmentId).update("status", AppointmentStatus.CANCELADA.name)
    }

    fun deleteSosReport(reportId: String) {
        firestore.collection("reportes_gps").document(reportId).delete()
    }
}
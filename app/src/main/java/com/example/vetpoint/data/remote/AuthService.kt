package com.example.vetpoint.data.remote

import com.example.vetpoint.domain.model.User
import com.example.vetpoint.domain.model.UserRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class AuthService {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()

    // 1. Iniciar Sesión y obtener datos del usuario
    suspend fun login(email: String, pass: String): Result<User> = suspendCancellableCoroutine { continuation ->
        auth.signInWithEmailAndPassword(email.trim(), pass.trim())
            .addOnSuccessListener { authResult ->
                val uid = authResult.user?.uid ?: ""
                firestore.collection("usuarios").document(uid).get()
                    .addOnSuccessListener { doc ->
                        if (doc.exists()) {
                            val roleStr = doc.getString("role") ?: "CLIENT"
                            val role = try { UserRole.valueOf(roleStr) } catch (_: Exception) { UserRole.CLIENT }
                            val user = User(
                                uid = uid,
                                email = doc.getString("email") ?: email,
                                fullName = doc.getString("fullName") ?: "",
                                phone = doc.getString("phone") ?: "",
                                role = role,
                                isActive = doc.getBoolean("isActive") ?: true,
                                professionalLicense = doc.getString("professionalLicense") ?: "",
                                clinicId = doc.getString("clinicId") ?: ""
                            )
                            continuation.resume(Result.success(user))
                        } else {
                            // En caso de que sea el superadmin preconfigurado directamente
                            if (email.trim().equals("admin@vetpoint.com", ignoreCase = true)) {
                                val adminUser = User(
                                    uid = uid,
                                    email = email,
                                    fullName = "Superadministrador General",
                                    role = UserRole.SUPERADMIN
                                )
                                continuation.resume(Result.success(adminUser))
                            } else {
                                continuation.resume(Result.failure(Exception("Perfil de usuario no localizado en el sistema.")))
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        continuation.resume(Result.failure(e))
                    }
            }
            .addOnFailureListener { exception ->
                continuation.resume(Result.failure(exception))
            }
    }

    // 2. Registro para Rol Cliente (Dueño de Mascota)
    suspend fun registerClient(
        fullName: String,
        phone: String,
        email: String,
        pass: String
    ): Result<User> = suspendCancellableCoroutine { continuation ->
        auth.createUserWithEmailAndPassword(email.trim(), pass.trim())
            .addOnSuccessListener { authResult ->
                val uid = authResult.user?.uid ?: ""
                val newUser = User(
                    uid = uid,
                    email = email.trim(),
                    fullName = fullName.trim(),
                    phone = phone.trim(),
                    role = UserRole.CLIENT,
                    isActive = true
                )

                val userMap = hashMapOf(
                    "uid" to uid,
                    "email" to newUser.email,
                    "fullName" to newUser.fullName,
                    "phone" to newUser.phone,
                    "role" to newUser.role.name,
                    "isActive" to newUser.isActive,
                    "createdAt" to System.currentTimeMillis()
                )

                firestore.collection("usuarios").document(uid).set(userMap)
                    .addOnSuccessListener {
                        continuation.resume(Result.success(newUser))
                    }
                    .addOnFailureListener { e ->
                        continuation.resume(Result.failure(e))
                    }
            }
            .addOnFailureListener { exception ->
                continuation.resume(Result.failure(exception))
            }
    }

    // 3. Registro para Rol Médico Veterinario (Crea perfil y su consultorio)
    // 3. Registro para Rol Médico Veterinario (Crea perfil y su consultorio)
    suspend fun registerVet(
        fullName: String,
        phone: String,
        email: String,
        pass: String,
        license: String,
        clinicName: String,
        clinicAddress: String,
        isEmergency24h: Boolean,
        latitude: Double = 19.2838,
        longitude: Double = -99.6833
    ): Result<User> = suspendCancellableCoroutine { continuation ->
        auth.createUserWithEmailAndPassword(email.trim(), pass.trim())
            .addOnSuccessListener { authResult ->
                val uid = authResult.user?.uid ?: ""
                val clinicId = firestore.collection("clinicas").document().id

                val vetUser = User(
                    uid = uid,
                    email = email.trim(),
                    fullName = fullName.trim(),
                    phone = phone.trim(),
                    role = UserRole.VET,
                    isActive = false,
                    professionalLicense = license.trim(),
                    clinicId = clinicId
                )

                val userMap = hashMapOf(
                    "uid" to uid,
                    "email" to vetUser.email,
                    "fullName" to vetUser.fullName,
                    "phone" to vetUser.phone,
                    "role" to vetUser.role.name,
                    "professionalLicense" to vetUser.professionalLicense,
                    "clinicId" to clinicId,
                    "isActive" to false,
                    "createdAt" to System.currentTimeMillis()
                )

                val clinicMap = hashMapOf(
                    "id" to clinicId,
                    "vetUid" to uid,
                    "name" to clinicName.trim(),
                    "address" to clinicAddress.trim(),
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "openingTime" to "09:00",
                    "closingTime" to "19:00",
                    "isEmergency24h" to isEmergency24h,
                    "ratingAverage" to 5.0,
                    "totalReviews" to 0,
                    "isApproved" to false,
                    "createdAt" to System.currentTimeMillis()
                )

                val batch = firestore.batch()
                batch.set(firestore.collection("usuarios").document(uid), userMap)
                batch.set(firestore.collection("clinicas").document(clinicId), clinicMap)

                batch.commit()
                    .addOnSuccessListener { continuation.resume(Result.success(vetUser)) }
                    .addOnFailureListener { e -> continuation.resume(Result.failure(e)) }
            }
            .addOnFailureListener { exception -> continuation.resume(Result.failure(exception)) }
    }

    // 4. Cerrar sesión activa en Firebase
    fun logout() {
        auth.signOut()
    }
}
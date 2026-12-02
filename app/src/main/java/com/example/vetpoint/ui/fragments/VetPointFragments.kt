package com.example.vetpoint.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.ViewModel
import androidx.navigation.fragment.findNavController
import com.example.vetpoint.R
import com.example.vetpoint.domain.model.User
import com.example.vetpoint.domain.model.UserRole
import com.example.vetpoint.ui.screens.admin.AdminHomeScreen
import com.example.vetpoint.ui.screens.admin.AdminViewModel
import com.example.vetpoint.ui.screens.auth.AuthViewModel
import com.example.vetpoint.ui.screens.auth.LoginScreen
import com.example.vetpoint.ui.screens.capture.MediaCaptureScreen
import com.example.vetpoint.ui.screens.client.ClientHomeScreen
import com.example.vetpoint.ui.screens.client.ClientViewModel
import com.example.vetpoint.ui.screens.vet.VetHomeScreen
import com.example.vetpoint.ui.screens.vet.VetViewModel
import com.example.vetpoint.ui.theme.VetPointTheme
import com.google.firebase.auth.FirebaseAuth

class SessionViewModel : ViewModel() {
    var currentUser by mutableStateOf<User?>(null)
}

abstract class BaseVetFragment : Fragment() {
    protected val sessionViewModel: SessionViewModel by activityViewModels()
    protected val authViewModel: AuthViewModel by activityViewModels()
    protected val clientViewModel: ClientViewModel by activityViewModels()
    protected val vetViewModel: VetViewModel by activityViewModels()
    protected val adminViewModel: AdminViewModel by activityViewModels()

    protected fun composeView(content: @Composable () -> Unit): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                VetPointTheme {
                    content()
                }
            }
        }
    }

    protected fun logoutAndReturn() {
        authViewModel.logout()
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (_: Exception) {
        }
        sessionViewModel.currentUser = null
        try {
            findNavController().navigate(R.id.action_to_login)
        } catch (_: Exception) {
        }
    }
}

// 1. FRAGMENT DE LOGIN Y REGISTRO (Cliente, Veterinario y Administrador)
class LoginFragment : BaseVetFragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return composeView {
            LaunchedEffect(Unit) {
                sessionViewModel.currentUser = null
                authViewModel.resetState()
            }

            LoginScreen(
                viewModel = authViewModel,
                onAuthSuccess = { user ->
                    sessionViewModel.currentUser = user
                    navigateByRole(user.role)
                }
            )
        }
    }

    private fun navigateByRole(role: UserRole) {
        val actionId = when (role) {
            UserRole.CLIENT -> R.id.action_login_to_client
            UserRole.VET -> R.id.action_login_to_vet
            UserRole.SUPERADMIN -> R.id.action_login_to_admin
        }
        try {
            findNavController().navigate(actionId)
        } catch (_: Exception) {
        }
    }
}

// 2. FRAGMENT USUARIO FINAL (Dueño de Mascota)
class ClientFragment : BaseVetFragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return composeView {
            val user = sessionViewModel.currentUser
            if (user != null) {
                ClientHomeScreen(
                    user = user,
                    viewModel = clientViewModel,
                    onLogout = { logoutAndReturn() }
                )
            } else {
                LaunchedEffect(Unit) { logoutAndReturn() }
            }
        }
    }
}

// 3. FRAGMENT VETERINARIO / CLÍNICA
class VetFragment : BaseVetFragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return composeView {
            val user = sessionViewModel.currentUser
            if (user != null) {
                VetHomeScreen(
                    user = user,
                    viewModel = vetViewModel,
                    onLogout = { logoutAndReturn() }
                )
            } else {
                LaunchedEffect(Unit) { logoutAndReturn() }
            }
        }
    }
}

// 4. FRAGMENT ADMINISTRADOR GLOBAL (SUPERADMIN)
class AdminFragment : BaseVetFragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return composeView {
            val user = sessionViewModel.currentUser
            if (user != null) {
                AdminHomeScreen(
                    user = user,
                    viewModel = adminViewModel,
                    onLogout = { logoutAndReturn() }
                )
            } else {
                LaunchedEffect(Unit) { logoutAndReturn() }
            }
        }
    }
}

// 5. FRAGMENT DE CAPTURA DE FOTO, VIDEO, VISTA PREVIA Y PUNTERO GPS
class MediaCaptureFragment : BaseVetFragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return composeView {
            val uid = sessionViewModel.currentUser?.uid ?: FirebaseAuth.getInstance().currentUser?.uid ?: ""
            MediaCaptureScreen(
                userUid = uid,
                onBack = {
                    try {
                        findNavController().popBackStack()
                    } catch (_: Exception) {
                    }
                }
            )
        }
    }
}
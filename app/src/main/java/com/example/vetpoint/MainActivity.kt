package com.example.vetpoint

import android.content.Intent
import android.os.Bundle
import android.preference.PreferenceManager
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import org.osmdroid.config.Configuration

object PayPalReturnBus {
    val returnEvent = MutableStateFlow(0L)
    fun notifyReturned() {
        returnEvent.value = System.currentTimeMillis()
    }
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Evita que una sesión restaurada o previa entre directo sin pasar por Login
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (_: Exception) {
        }

        // Configuración segura de OpenStreetMap
        try {
            val prefs = PreferenceManager.getDefaultSharedPreferences(applicationContext)
            Configuration.getInstance().load(applicationContext, prefs)
            Configuration.getInstance().userAgentValue = "VetPoint_App_Academic_v1_Android"
        } catch (_: Exception) {
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        handlePayPalIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePayPalIntent(intent)
    }

    private fun handlePayPalIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "vetpoint" && data.host == "paypal-return") {
            PayPalReturnBus.notifyReturned()
        }
    }
}
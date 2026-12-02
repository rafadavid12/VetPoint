package com.example.vetpoint.ui.screens.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.example.vetpoint.core.utils.ImageUtils
import com.example.vetpoint.ui.components.LocationPickerModal
import com.example.vetpoint.ui.theme.VetEmergency
import com.example.vetpoint.ui.theme.VetPrimary
import com.google.android.gms.location.LocationServices
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaCaptureScreen(
    userUid: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var capturedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var capturedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var isVideoMode by remember { mutableStateOf(false) }

    var latitude by remember { mutableStateOf(19.2838) }
    var longitude by remember { mutableStateOf(-99.6833) }
    var gpsStatus by remember { mutableStateOf("Coordenadas Toluca (Por defecto)") }
    var showMapPicker by remember { mutableStateOf(false) }
    var notesText by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    var tempPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var tempVideoUri by remember { mutableStateOf<Uri?>(null) }

    fun createMediaUri(ctx: Context, prefix: String, ext: String): Uri {
        val dir = File(ctx.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}$ext")
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.provider", file)
    }

    @SuppressLint("MissingPermission")
    fun obtainDeviceGps() {
        LocationServices.getFusedLocationProviderClient(context).lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    latitude = loc.latitude
                    longitude = loc.longitude
                    gpsStatus = "GPS Satelital Activo"
                }
            }
    }

    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempPhotoUri != null) {
            capturedPhotoUri = tempPhotoUri
            capturedVideoUri = null
            isVideoMode = false
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        if (success && tempVideoUri != null) {
            capturedVideoUri = tempVideoUri
            capturedPhotoUri = null
            isVideoMode = true
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            obtainDeviceGps()
        }
    }

    LaunchedEffect(Unit) {
        permissionsLauncher.launch(
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Reportar Mascota Perdida con GPS", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Captura de Foto o Video y Ubicación", style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Regresar")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val uri = createMediaUri(context, "VET_IMG", ".jpg")
                        tempPhotoUri = uri
                        photoLauncher.launch(uri)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoCamera, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tomar Foto")
                }

                FilledTonalButton(
                    onClick = {
                        val uri = createMediaUri(context, "VET_VID", ".mp4")
                        tempVideoUri = uri
                        videoLauncher.launch(uri)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Videocam, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Grabar Video")
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isVideoMode && capturedPhotoUri != null) {
                        val bitmap = remember(capturedPhotoUri) {
                            ImageUtils.uriToBase64(context, capturedPhotoUri!!)?.let {
                                ImageUtils.base64ToBitmap(it)
                            }
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Vista Previa Foto",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = VetPrimary,
                                shape = RoundedCornerShape(bottomEnd = 12.dp),
                                modifier = Modifier.align(Alignment.TopStart)
                            ) {
                                Text(
                                    text = "VISTA PREVIA · FOTOGRAFÍA",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    } else if (isVideoMode && capturedVideoUri != null) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(capturedVideoUri)
                                    val mc = MediaController(ctx)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    start()
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.PermMedia,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(46.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Vista Previa de Foto o Video", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Revisa tu captura antes de enviarla con GPS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.MyLocation, null, tint = VetEmergency)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ubicación Puntero GPS", fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = {
                            obtainDeviceGps()
                            scope.launch { snackbarHostState.showSnackbar("Coordenadas GPS actualizadas") }
                        }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar GPS", tint = VetPrimary)
                        }
                    }
                    Text(gpsStatus, style = MaterialTheme.typography.bodySmall, color = VetPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Lat: %.5f  |  Lon: %.5f".format(latitude, longitude),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    OutlinedButton(
                        onClick = { showMapPicker = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PinDrop, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mover Puntero GPS en OpenStreetMap")
                    }
                }
            }

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("Detalles de la mascota perdida o rescate") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (capturedPhotoUri == null && capturedVideoUri == null) {
                        scope.launch { snackbarHostState.showSnackbar("Primero captura una foto o video.") }
                        return@Button
                    }
                    isSaving = true
                    scope.launch {
                        try {
                            val base64 = withContext(Dispatchers.IO) {
                                capturedPhotoUri?.let { ImageUtils.uriToBase64(context, it) } ?: ""
                            }
                            val payload = hashMapOf(
                                "userUid" to userUid,
                                "mediaType" to if (isVideoMode) "VIDEO" else "PHOTO",
                                "photoBase64" to base64,
                                "localUri" to (capturedVideoUri?.toString() ?: capturedPhotoUri?.toString() ?: ""),
                                "latitude" to latitude,
                                "longitude" to longitude,
                                "description" to notesText.ifBlank { "Mascota perdida / rescate reportado con GPS" },
                                "timestamp" to System.currentTimeMillis()
                            )
                            FirebaseFirestore.getInstance().collection("reportes_gps")
                                .add(payload)
                                .await()

                            // Limpiamos la vista de video antes de navegar para evitar pantalla en blanco
                            capturedVideoUri = null
                            capturedPhotoUri = null
                            isSaving = false
                            Toast.makeText(context, "Reporte de mascota perdida publicado con GPS", Toast.LENGTH_LONG).show()
                            onBack()
                        } catch (e: Exception) {
                            isSaving = false
                            snackbarHostState.showSnackbar("Error al publicar: ${e.localizedMessage}")
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VetPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Rounded.CloudUpload, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Publicar Reporte con Ubicación GPS", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showMapPicker) {
        LocationPickerModal(
            initialLat = latitude,
            initialLon = longitude,
            onLocationConfirmed = { lat, lon, _ ->
                latitude = lat
                longitude = lon
                gpsStatus = "Puntero ajustado manualmente en mapa"
                showMapPicker = false
            },
            onDismiss = { showMapPicker = false }
        )
    }
}
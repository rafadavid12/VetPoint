package com.example.vetpoint.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.vetpoint.core.utils.NotificationUtils
import com.example.vetpoint.ui.theme.VetPrimary
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChatMessageItem(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val timestamp: Long = 0L
)

@Composable
fun ChatDialog(
    chatId: String,
    title: String,
    subtitle: String,
    currentUserUid: String,
    currentUserName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    var messages by remember { mutableStateOf<List<ChatMessageItem>>(emptyList()) }
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var initialLoaded by remember { mutableStateOf(false) }

    DisposableEffect(chatId) {
        val listener = firestore.collection("chats")
            .document(chatId)
            .collection("mensajes")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, _ ->
                if (snap != null) {
                    val list = snap.documents.map { d ->
                        ChatMessageItem(
                            id = d.id,
                            senderUid = d.getString("senderUid") ?: "",
                            senderName = d.getString("senderName") ?: "",
                            text = d.getString("text") ?: "",
                            timestamp = d.getLong("timestamp") ?: 0L
                        )
                    }
                    if (initialLoaded && list.size > messages.size) {
                        val last = list.last()
                        if (last.senderUid != currentUserUid) {
                            NotificationUtils.showNotification(
                                context = context,
                                title = "Nuevo mensaje de ${last.senderName}",
                                message = last.text
                            )
                        }
                    }
                    messages = list
                    initialLoaded = true
                }
            }
        onDispose { listener.remove() }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Encabezado
                Surface(color = VetPrimary, contentColor = Color.White) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Forum, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                                Text(subtitle, fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = Color.White)
                        }
                    }
                }

                // Lista de mensajes en tiempo real
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 60.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Inicia la conversación en tiempo real...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    } else {
                        items(messages) { msg ->
                            val isMine = msg.senderUid == currentUserUid
                            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 14.dp,
                                        topEnd = 14.dp,
                                        bottomStart = if (isMine) 14.dp else 4.dp,
                                        bottomEnd = if (isMine) 4.dp else 14.dp
                                    ),
                                    color = if (isMine) VetPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.widthIn(max = 260.dp)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        if (!isMine) {
                                            Text(
                                                text = msg.senderName,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = VetPrimary
                                            )
                                        }
                                        Text(msg.text, fontSize = 13.sp)
                                        Text(
                                            text = timeStr,
                                            fontSize = 9.sp,
                                            color = if (isMine) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Caja de envío
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Escribe un mensaje...", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = {
                            val clean = inputText.trim()
                            if (clean.isNotEmpty()) {
                                inputText = ""
                                val msgMap = hashMapOf(
                                    "senderUid" to currentUserUid,
                                    "senderName" to currentUserName.ifBlank { "Usuario VetPoint" },
                                    "text" to clean,
                                    "timestamp" to System.currentTimeMillis()
                                )
                                firestore.collection("chats")
                                    .document(chatId)
                                    .collection("mensajes")
                                    .add(msgMap)
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = VetPrimary)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar", tint = Color.White)
                    }
                }
            }
        }
    }
}
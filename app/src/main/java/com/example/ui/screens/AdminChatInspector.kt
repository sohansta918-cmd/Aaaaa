package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.MediaUtils
import com.example.media.VoiceRecorderPlayer
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.MessageType
import com.example.ui.theme.CallDeclineRed
import com.example.ui.viewmodel.UiState

@Composable
fun AdminChatInspector(
    room: ChatRoom,
    messagesState: UiState<List<ChatMessage>>,
    onClose: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onDeleteRoom: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val voicePlayer = remember(context) { VoiceRecorderPlayer(context) }
    var playingVoiceId by remember { mutableStateOf<String?>(null) }
    var deleteMsgTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var confirmDeleteRoom by remember { mutableStateOf(false) }

    DisposableEffect(room.id) {
        onDispose {
            voicePlayer.stopPlayback()
        }
    }

    val roomTitle = if (room.groupChat) {
        "[Group] ${room.title.ifBlank { room.id }}"
    } else {
        room.memberNames.values.filter { it.isNotBlank() }.joinToString(" & ").ifBlank { room.id }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("admin_chat_inspector_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Chats")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = roomTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${room.memberUids.size} members • Inspect & moderate messages",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { confirmDeleteRoom = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = CallDeclineRed)
                ) {
                    Text("Delete Room")
                }
            }
        }
        HorizontalDivider()

        when (messagesState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is UiState.Error -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Text(messagesState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val msgs = messagesState.data
                if (msgs.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("No messages in this conversation.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(msgs, key = { it.id }) { msg ->
                            val type = msg.resolvedType()
                            val isPlaying = playingVoiceId == msg.id
                            val timeText = formatShortTime(msg.createdAt?.toDate()?.time)

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_msg_card_${msg.id}"),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = msg.senderName.ifBlank { "User" },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "${type.name} • $timeText",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { deleteMsgTarget = msg },
                                            modifier = Modifier.testTag("admin_delete_msg_${msg.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete Message",
                                                tint = CallDeclineRed
                                            )
                                        }
                                    }

                                    if (msg.deletedForAll) {
                                        Text(
                                            text = "[Deleted by sender]",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        when (type) {
                                            MessageType.VOICE -> {
                                                val audioB64 = msg.mediaBase64.orEmpty()
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable(enabled = audioB64.isNotBlank()) {
                                                            val started = voicePlayer.togglePlayback(msg.id, audioB64) {
                                                                playingVoiceId = null
                                                            }
                                                            playingVoiceId = if (started) msg.id else null
                                                        }
                                                        .testTag("admin_play_voice_${msg.id}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                            contentDescription = if (isPlaying) "Pause Voice" else "Play Voice",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                        Icon(
                                                            imageVector = Icons.Default.GraphicEq,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                        Text(
                                                            text = if (isPlaying) {
                                                                "Playing voice (${msg.mediaDurationSec ?: 0}s)..."
                                                            } else {
                                                                "Tap to listen voice (${msg.mediaDurationSec ?: 0}s)"
                                                            },
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                }
                                            }
                                            MessageType.IMAGE -> {
                                                val bmp = remember(msg.id, msg.mediaBase64) {
                                                    MediaUtils.decodeBase64Bitmap(msg.mediaBase64)
                                                }
                                                if (bmp != null) {
                                                    Image(
                                                        bitmap = bmp.asImageBitmap(),
                                                        contentDescription = "Shared photo",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(max = 220.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                    )
                                                }
                                                if (msg.text.isNotBlank()) {
                                                    Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                                }
                                            }
                                            MessageType.VIDEO -> {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(Icons.Default.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                    Text(
                                                        text = "Video: ${msg.mediaName ?: "clip"} (${msg.mediaDurationSec ?: 0}s)",
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                }
                                                if (msg.text.isNotBlank()) {
                                                    Text(msg.text, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            MessageType.DOCUMENT -> {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                    Text(
                                                        text = msg.mediaName ?: msg.text.ifBlank { "Document" },
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                }
                                            }
                                            MessageType.TEXT -> {
                                                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (deleteMsgTarget != null) {
        val target = deleteMsgTarget!!
        AlertDialog(
            onDismissRequest = { deleteMsgTarget = null },
            title = { Text("Delete Message?") },
            text = {
                Text("Permanently remove this ${target.resolvedType().name.lowercase()} message from ${target.senderName}?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (playingVoiceId == target.id) {
                            voicePlayer.stopPlayback()
                            playingVoiceId = null
                        }
                        onDeleteMessage(target.id)
                        deleteMsgTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteMsgTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmDeleteRoom) {
        AlertDialog(
            onDismissRequest = { confirmDeleteRoom = false },
            title = { Text("Delete Chat Room?") },
            text = { Text("Delete this entire conversation and all messages inside it?") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteRoom = false
                        voicePlayer.stopPlayback()
                        onDeleteRoom()
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed)
                ) {
                    Text("Delete Room")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteRoom = false }) { Text("Cancel") }
            }
        )
    }
}

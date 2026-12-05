package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.compose.foundation.border
import com.example.media.MediaUtils
import com.example.media.VoiceRecorderPlayer
import com.example.model.CallType
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.MessageType
import com.example.model.PhoneDirectoryEntry
import com.example.model.PresenceFormatter
import com.example.model.UserProfile
import com.example.model.WallpaperTheme
import com.example.ui.theme.DarkChatWallpaper
import com.example.ui.theme.DarkIncomingBubble
import com.example.ui.theme.DarkOutgoingBubble
import com.example.ui.theme.LightChatWallpaper
import com.example.ui.theme.LightIncomingBubble
import com.example.ui.theme.LightOutgoingBubble
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.ReadReceiptBlue
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val QUICK_EMOJIS = listOf(
    "❤️", "😂", "👍", "😭", "😍", "🙏", "🔥", "🎉", "😮", "😎",
    "🥰", "🤝", "👏", "💯", "✨", "😊", "🤗", "🤔", "😢", "👌"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    myProfile: UserProfile,
    chatRoom: ChatRoom,
    messagesState: UiState<List<ChatMessage>>,
    peerDirectoryEntry: PhoneDirectoryEntry? = null,
    onBack: () -> Unit,
    onSendMessage: (
        type: MessageType,
        text: String,
        mediaBase64: String?,
        mediaName: String?,
        durationSec: Long?,
        replyTo: ChatMessage?
    ) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onMarkRead: (List<ChatMessage>) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onToggleStar: (ChatMessage) -> Unit,
    onDeleteForEveryone: (ChatMessage) -> Unit,
    onUpdateChatOptions: (disappearingHours: Long?, wallpaperTheme: String?) -> Unit,
    onStartCall: (String, String, String, CallType) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceRecorderPlayer = remember(context) { VoiceRecorderPlayer(context) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorderPlayer.stopRecordingAndDiscard()
            voiceRecorderPlayer.stopPlayback()
            onTypingChanged(false)
        }
    }

    var textInput by remember { mutableStateOf("") }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showAttachmentBar by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var actionTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var playingVoiceId by remember { mutableStateOf<String?>(null) }

    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableLongStateOf(0L) }
    var pendingCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var isUploadingMedia by remember { mutableStateOf(false) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0L
            while (isRecording) {
                delay(1000L)
                recordSeconds += 1L
            }
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            scope.launch {
                isUploadingMedia = true
                if (mime.startsWith("video")) {
                    MediaUtils.encodeVideoPreview(context, uri).onSuccess { payload ->
                        onSendMessage(
                            MessageType.VIDEO,
                            textInput.trim(),
                            payload.base64.ifBlank { null },
                            payload.displayName,
                            payload.durationSec,
                            replyTarget
                        )
                        textInput = ""
                        replyTarget = null
                    }
                } else {
                    MediaUtils.encodeImageToBase64(context, uri).onSuccess { payload ->
                        onSendMessage(
                            MessageType.IMAGE,
                            textInput.trim(),
                            payload.base64,
                            payload.displayName,
                            null,
                            replyTarget
                        )
                        textInput = ""
                        replyTarget = null
                    }
                }
                isUploadingMedia = false
                showAttachmentBar = false
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val docName = MediaUtils.resolveDisplayName(context, uri) ?: "document"
            onSendMessage(MessageType.DOCUMENT, "Shared file: $docName", null, docName, null, replyTarget)
            replyTarget = null
            showAttachmentBar = false
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            scope.launch {
                isUploadingMedia = true
                MediaUtils.encodeImageToBase64(context, uri).onSuccess { payload ->
                    onSendMessage(MessageType.IMAGE, textInput.trim(), payload.base64, payload.displayName, null, replyTarget)
                    textInput = ""
                    replyTarget = null
                }
                isUploadingMedia = false
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaUtils.createTempCameraUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && voiceRecorderPlayer.startRecording()) {
            isRecording = true
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
            onMarkRead(messages)
        }
    }

    val title = chatRoom.displayTitleFor(myProfile.userId)
    val otherUid = chatRoom.otherMemberUid(myProfile.userId)
    val otherPhone = chatRoom.otherMemberPhone(myProfile.userId)
    val isOtherTyping = chatRoom.typingUid.isNotBlank() && chatRoom.typingUid != myProfile.userId
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val peerPresence = remember(peerDirectoryEntry, otherPhone, nowMs) {
        PresenceFormatter.format(
            entry = peerDirectoryEntry,
            fallbackLabel = otherPhone.ifBlank { "Offline" },
            nowMs = nowMs
        )
    }

    val darkMode = isSystemInDarkTheme() || myProfile.darkModeEnabled
    val wallpaperBg = when (WallpaperTheme.fromRaw(chatRoom.wallpaperTheme)) {
        WallpaperTheme.DEFAULT -> if (darkMode) DarkChatWallpaper else LightChatWallpaper
        WallpaperTheme.EMERALD -> if (darkMode) Color(0xFF0A241E) else Color(0xFFDCEFE8)
        WallpaperTheme.MIDNIGHT -> Color(0xFF0E1621)
        WallpaperTheme.SAND -> if (darkMode) Color(0xFF211C15) else Color(0xFFF3ECE1)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InitialsAvatar(
                            name = title,
                            isGroup = chatRoom.groupChat,
                            sizeDp = 40,
                            showOnlineBadge = !chatRoom.groupChat && peerPresence.isOnline
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.testTag("chat_peer_presence_label")
                            ) {
                                if (!isOtherTyping && !chatRoom.groupChat && peerPresence.isOnline) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(OnlineGreen)
                                    )
                                }
                                Text(
                                    text = when {
                                        isOtherTyping -> "typing..."
                                        chatRoom.groupChat -> "${chatRoom.memberUids.size} members"
                                        else -> peerPresence.label
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isOtherTyping -> MaterialTheme.colorScheme.primary
                                        !chatRoom.groupChat && peerPresence.isOnline -> OnlineGreen
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (otherUid != null) {
                        IconButton(
                            onClick = { onStartCall(otherUid, title, otherPhone, CallType.VIDEO) },
                            modifier = Modifier.testTag("chat_video_call_button")
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = "Video Call")
                        }
                        IconButton(
                            onClick = { onStartCall(otherUid, title, otherPhone, CallType.AUDIO) },
                            modifier = Modifier.testTag("chat_audio_call_button")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Audio Call")
                        }
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Wallpaper Theme") },
                                onClick = {
                                    showMenu = false
                                    showWallpaperDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (chatRoom.disappearingHours == 0L) "Enable 24h Disappearing Messages"
                                        else "Disable Disappearing Messages"
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    val next = if (chatRoom.disappearingHours == 0L) 24L else 0L
                                    onUpdateChatOptions(next, null)
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(wallpaperBg)
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (chatRoom.disappearingHours > 0L) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Disappearing messages are on (${chatRoom.disappearingHours}h)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (messagesState) {
                    is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(messagesState.message, color = MaterialTheme.colorScheme.error)
                    }
                    is UiState.Success -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                MessageBubble(
                                    message = msg,
                                    isMine = msg.senderId == myProfile.userId,
                                    isGroup = chatRoom.groupChat,
                                    darkMode = darkMode,
                                    showReadReceipts = myProfile.showReadReceipts,
                                    isPlayingVoice = playingVoiceId == msg.id,
                                    onLongPress = { actionTarget = msg },
                                    onImageClick = { bmp -> previewBitmap = bmp },
                                    onToggleVoice = {
                                        val audio = msg.mediaBase64
                                        if (!audio.isNullOrBlank()) {
                                            val started = voiceRecorderPlayer.togglePlayback(msg.id, audio) {
                                                playingVoiceId = null
                                            }
                                            playingVoiceId = if (started) msg.id else null
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (isUploadingMedia) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Preparing media...")
                        }
                    }
                }
            }

            // Reply preview bar
            AnimatedVisibility(visible = replyTarget != null) {
                replyTarget?.let { target ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(34.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(target.senderName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = target.text.ifBlank { target.messageType },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { replyTarget = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel Reply")
                            }
                        }
                    }
                }
            }

            // Attachment quick drawer
            AnimatedVisibility(visible = showAttachmentBar) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        AttachmentButton(
                            icon = Icons.Default.Image,
                            label = "Photo / Video",
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            }
                        )
                        AttachmentButton(
                            icon = Icons.Default.CameraAlt,
                            label = "Camera",
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    val uri = MediaUtils.createTempCameraUri(context)
                                    pendingCameraUri = uri
                                    cameraLauncher.launch(uri)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        )
                        AttachmentButton(
                            icon = Icons.Default.Description,
                            label = "Document",
                            onClick = { documentPicker.launch(arrayOf("*/*")) }
                        )
                    }
                }
            }

            // Emoji Picker Drawer
            AnimatedVisibility(visible = showEmojiPicker) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(QUICK_EMOJIS) { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        textInput += emoji
                                        onTypingChanged(true)
                                    }
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Composer
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isRecording) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color.Red)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Recording voice... ${recordSeconds}s",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            voiceRecorderPlayer.stopRecordingAndDiscard()
                            isRecording = false
                        }) {
                            Text("Cancel")
                        }
                        IconButton(
                            onClick = {
                                isRecording = false
                                val recorded = voiceRecorderPlayer.stopRecordingToBase64()
                                if (recorded != null) {
                                    onSendMessage(
                                        MessageType.VOICE,
                                        "",
                                        recorded.first,
                                        "Voice note",
                                        recorded.second,
                                        replyTarget
                                    )
                                    replyTarget = null
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("send_voice_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice", tint = Color.White)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        IconButton(
                            onClick = {
                                showEmojiPicker = !showEmojiPicker
                                showAttachmentBar = false
                            },
                            modifier = Modifier.testTag("chat_emoji_button")
                        ) {
                            Icon(Icons.Default.EmojiEmotions, contentDescription = "Emoji")
                        }

                        OutlinedTextField(
                            value = textInput,
                            onValueChange = {
                                textInput = it.take(2000)
                                onTypingChanged(textInput.isNotBlank())
                            },
                            placeholder = { Text("Message") },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )

                        IconButton(
                            onClick = {
                                showAttachmentBar = !showAttachmentBar
                                showEmojiPicker = false
                            },
                            modifier = Modifier.testTag("chat_attach_button")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Attach media")
                        }

                        if (textInput.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    onSendMessage(MessageType.TEXT, textInput, null, null, null, replyTarget)
                                    textInput = ""
                                    replyTarget = null
                                    showEmojiPicker = false
                                    onTypingChanged(false)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .testTag("chat_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        if (voiceRecorderPlayer.startRecording()) isRecording = true
                                    } else {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .testTag("chat_voice_record_button")
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Record Voice", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Long-Press Context Dialog
    actionTarget?.let { msg ->
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            title = { Text(msg.senderName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QUICK_EMOJIS.take(6)) { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        onToggleReaction(msg, emoji)
                                        actionTarget = null
                                    }
                                    .padding(4.dp)
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            replyTarget = msg
                            actionTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Reply", modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            onToggleStar(msg)
                            actionTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (myProfile.userId in msg.starredBy) "Unstar message" else "Star message",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (msg.text.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("message", msg.text))
                                actionTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Copy text", modifier = Modifier.weight(1f))
                        }
                    }
                    if (msg.senderId == myProfile.userId && !msg.deletedForAll) {
                        TextButton(
                            onClick = {
                                onDeleteForEveryone(msg)
                                actionTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text("Delete for everyone", color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTarget = null }) { Text("Close") }
            }
        )
    }

    if (showWallpaperDialog) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            title = { Text("Choose Chat Wallpaper") },
            text = {
                Column {
                    WallpaperTheme.entries.forEach { theme ->
                        TextButton(
                            onClick = {
                                onUpdateChatOptions(null, theme.name)
                                showWallpaperDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(theme.label, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWallpaperDialog = false }) { Text("Cancel") }
            }
        )
    }

    previewBitmap?.let { bmp ->
        Dialog(onDismissRequest = { previewBitmap = null }) {
            Surface(shape = RoundedCornerShape(16.dp), color = Color.Black) {
                Box {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Full photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().padding(8.dp)
                    )
                    IconButton(
                        onClick = { previewBitmap = null },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    darkMode: Boolean,
    showReadReceipts: Boolean,
    isPlayingVoice: Boolean,
    onLongPress: () -> Unit,
    onImageClick: (Bitmap) -> Unit,
    onToggleVoice: () -> Unit
) {
    val bubbleColor = when {
        isMine && darkMode -> DarkOutgoingBubble
        isMine -> LightOutgoingBubble
        darkMode -> DarkIncomingBubble
        else -> LightIncomingBubble
    }
    val bmp = remember(message.mediaBase64) {
        if (message.resolvedType() == MessageType.IMAGE || message.resolvedType() == MessageType.VIDEO) {
            MediaUtils.decodeBase64Bitmap(message.mediaBase64)
        } else null
    }
    val timeText = formatShortTime(message.createdAt?.toDate()?.time)
    val isReadByOther = message.readBy.any { it != message.senderId }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            shadowElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .combinedClickable(
                    onClick = {
                        if (message.resolvedType() == MessageType.IMAGE && bmp != null) onImageClick(bmp)
                        else if (message.resolvedType() == MessageType.VOICE) onToggleVoice()
                    },
                    onLongClick = onLongPress
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!isMine && isGroup) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (!message.replyToPreview.isNullOrBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = message.replyToSenderName ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = message.replyToPreview ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (message.deletedForAll) {
                    Text(
                        text = "🚫 This message was deleted",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    when (message.resolvedType()) {
                        MessageType.IMAGE -> {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Photo message",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onImageClick(bmp) }
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            if (message.text.isNotBlank()) {
                                Text(message.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }

                        MessageType.VIDEO -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Video thumbnail",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(color = Color.Black.copy(alpha = 0.6f), shape = CircleShape) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = "Video",
                                        tint = Color.White,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                                ) {
                                    Text(
                                        text = "${message.mediaName ?: "Video"} (${message.mediaDurationSec ?: 0}s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (message.text.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(message.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }

                        MessageType.VOICE -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 2.dp)
                            ) {
                                IconButton(
                                    onClick = onToggleVoice,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(
                                        imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Play voice message",
                                        tint = Color.White
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isPlayingVoice) "Playing voice note..." else "Voice message",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${message.mediaDurationSec ?: 1}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        MessageType.DOCUMENT -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(message.mediaName ?: message.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        MessageType.TEXT -> {
                            Text(message.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                Spacer(Modifier.height(3.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (message.starredBy.isNotEmpty()) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "Starred",
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isMine) {
                        Icon(
                            imageVector = if (isReadByOther || message.readBy.isNotEmpty()) Icons.Default.DoneAll else Icons.Default.Done,
                            contentDescription = "Delivery status",
                            modifier = Modifier.size(15.dp),
                            tint = if (isReadByOther && showReadReceipts) ReadReceiptBlue else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text(
                    text = message.reactions.values.distinct().joinToString(" "),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun AttachmentButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

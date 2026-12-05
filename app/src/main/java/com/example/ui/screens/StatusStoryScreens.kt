package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.media.MediaUtils
import com.example.media.StoryAudioPlayer
import com.example.media.StoryMusicLibrary
import com.example.media.StoryMusicTrack
import com.example.media.VoiceRecorderPlayer
import com.example.model.FriendContact
import com.example.model.StatusFontStyle
import com.example.model.StatusMediaType
import com.example.model.UserStatus
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.OnlineGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

data class StatusDraftPayload(
    val statusType: StatusMediaType,
    val caption: String,
    val fontStyle: String,
    val textColorHex: String,
    val stickers: List<String>,
    val musicTrackId: String,
    val musicTitle: String,
    val mediaBase64: String?,
    val audioBase64: String?,
    val mediaDurationSec: Long,
    val chunksBase64: List<String>,
    val chunkKind: String,
    val backgroundHex: String,
    val taggedFriends: List<FriendContact>
)

private val STORY_BG_PRESETS = listOf(
    "#005C4B", "#1F3A52", "#4B2C5E", "#991B1B", "#B45309",
    "#0F766E", "#312E81", "#831843", "#1E293B", "#065F46"
)

private val STORY_TEXT_COLORS = listOf(
    "#FFFFFF", "#FDE047", "#6EE7B7", "#FCA5A5", "#93C5FD", "#F9A8D4"
)

private val STORY_EMOJIS = listOf(
    "❤️", "😍", "🥰", "😘", "🔥", "✨", "🎉", "🥳",
    "😂", "😎", "🤩", "😭", "🙌", "👏", "💯", "👑",
    "🎵", "🎧", "🎤", "🎸", "🌙", "☀️", "🌈", "🌸",
    "🤲", "🕌", "💐", "🎂", "🫶", "💃", "🕺", "⚡"
)

private val STORY_QUICK_REACTIONS = listOf("❤️", "😂", "😮", "🔥", "👏")

private fun parseSafeColor(hex: String, fallback: Color = Color(0xFF005C4B)): Color =
    try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }

private fun fontFamilyFor(style: StatusFontStyle): FontFamily = when (style) {
    StatusFontStyle.CLASSIC -> FontFamily.SansSerif
    StatusFontStyle.BOLD -> FontFamily.SansSerif
    StatusFontStyle.SERIF -> FontFamily.Serif
    StatusFontStyle.MONO -> FontFamily.Monospace
    StatusFontStyle.PLAYFUL -> FontFamily.Cursive
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatusCreatorScreen(
    contacts: List<FriendContact>,
    isBusy: Boolean,
    onPostStatus: (StatusDraftPayload) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val musicPlayer = remember(context) { StoryAudioPlayer(context) }
    val voiceRecorder = remember(context) { VoiceRecorderPlayer(context) }

    var activeMode by remember { mutableStateOf(StatusMediaType.TEXT) }
    var caption by remember { mutableStateOf("") }
    var fontIndex by remember { mutableIntStateOf(0) }
    var textColorIndex by remember { mutableIntStateOf(0) }
    var bgIndex by remember { mutableIntStateOf(0) }
    val selectedStickers = remember { mutableStateListOf<String>() }
    val taggedFriends = remember { mutableStateListOf<FriendContact>() }

    // Media payloads
    var photoBase64 by remember { mutableStateOf<String?>(null) }
    var videoThumbBase64 by remember { mutableStateOf<String?>(null) }
    var pickedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoChunks by remember { mutableStateOf<List<String>>(emptyList()) }
    var videoDurationSec by remember { mutableLongStateOf(0L) }

    var selectedTrack by remember { mutableStateOf<StoryMusicTrack?>(null) }
    var previewingTrackId by remember { mutableStateOf<String?>(null) }
    var customAudioTitle by remember { mutableStateOf("") }
    var customAudioInlineB64 by remember { mutableStateOf<String?>(null) }
    var customAudioChunks by remember { mutableStateOf<List<String>>(emptyList()) }
    var customAudioDurationSec by remember { mutableLongStateOf(0L) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSec by remember { mutableLongStateOf(0L) }

    var isProcessingMedia by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    var showEmojiSheet by remember { mutableStateOf(false) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val bgHex = STORY_BG_PRESETS[bgIndex]
    val bgColor = parseSafeColor(bgHex)
    val fontStyle = StatusFontStyle.entries[fontIndex]
    val textColorHex = STORY_TEXT_COLORS[textColorIndex]
    val textColor = parseSafeColor(textColorHex, Color.White)

    DisposableEffect(Unit) {
        onDispose {
            musicPlayer.stop()
            voiceRecorder.stopRecordingAndDiscard()
            voiceRecorder.stopPlayback()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            recordingSec = 0L
            while (isRecordingVoice) {
                delay(1000L)
                recordingSec += 1L
                if (recordingSec >= 45L) {
                    val result = voiceRecorder.stopRecordingToBase64()
                    isRecordingVoice = false
                    if (result != null) {
                        selectedTrack = null
                        customAudioInlineB64 = result.first
                        customAudioChunks = emptyList()
                        customAudioDurationSec = result.second
                        customAudioTitle = "Voice Story (${result.second}s)"
                        activeMode = StatusMediaType.AUDIO
                    }
                    break
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingMedia = true
                statusNotice = null
                MediaUtils.encodeImageToBase64(context, uri, maxDim = 800).onSuccess {
                    photoBase64 = it.base64
                    pickedVideoUri = null
                    videoChunks = emptyList()
                    videoThumbBase64 = null
                    activeMode = StatusMediaType.PHOTO
                }.onFailure {
                    statusNotice = "Could not load photo"
                }
                isProcessingMedia = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            scope.launch {
                isProcessingMedia = true
                MediaUtils.encodeImageToBase64(context, uri, maxDim = 800).onSuccess {
                    photoBase64 = it.base64
                    pickedVideoUri = null
                    videoChunks = emptyList()
                    videoThumbBase64 = null
                    activeMode = StatusMediaType.PHOTO
                }
                isProcessingMedia = false
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaUtils.createTempCameraUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            statusNotice = "Camera permission required to take photo"
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingMedia = true
                statusNotice = "Preparing video story..."
                MediaUtils.encodeVideoForStatus(context, uri).onSuccess { encoded ->
                    pickedVideoUri = uri
                    videoThumbBase64 = encoded.thumbBase64.ifBlank { null }
                    videoChunks = encoded.chunksBase64
                    videoDurationSec = encoded.durationSec
                    photoBase64 = null
                    activeMode = StatusMediaType.VIDEO
                    statusNotice = if (encoded.chunksBase64.isEmpty()) {
                        "Video too large — thumbnail preview ready"
                    } else if (encoded.trimmed) {
                        "Trimmed to ${encoded.durationSec}s clip for fast delivery"
                    } else {
                        "Video ready (${encoded.durationSec}s)"
                    }
                }.onFailure {
                    statusNotice = "Could not load video"
                }
                isProcessingMedia = false
            }
        }
    }

    val audioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingMedia = true
                statusNotice = "Preparing audio file..."
                MediaUtils.encodeAudioForStatus(context, uri).onSuccess { encoded ->
                    selectedTrack = null
                    previewingTrackId = null
                    musicPlayer.stop()
                    customAudioInlineB64 = encoded.inlineBase64
                    customAudioChunks = encoded.chunksBase64
                    customAudioDurationSec = encoded.durationSec
                    customAudioTitle = encoded.displayName
                    if (activeMode == StatusMediaType.TEXT) activeMode = StatusMediaType.AUDIO
                    statusNotice = "Audio attached: ${encoded.displayName}"
                }.onFailure {
                    statusNotice = "Could not load audio file"
                }
                isProcessingMedia = false
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isRecordingVoice = voiceRecorder.startRecording()
        } else {
            statusNotice = "Microphone permission needed to record audio story"
        }
    }

    val photoBmp = remember(photoBase64) { MediaUtils.decodeBase64Bitmap(photoBase64) }
    val videoThumbBmp = remember(videoThumbBase64) { MediaUtils.decodeBase64Bitmap(videoThumbBase64) }

    val activeMusicTitle = selectedTrack?.let { "${it.title} • ${it.artist}" } ?: customAudioTitle
    val activeMusicId = selectedTrack?.id.orEmpty()
    val hasAnyAudio = activeMusicId.isNotBlank() || !customAudioInlineB64.isNullOrBlank() || customAudioChunks.isNotEmpty()
    val canPost = !isBusy && !isProcessingMedia && (
        caption.isNotBlank() ||
            !photoBase64.isNullOrBlank() ||
            pickedVideoUri != null ||
            hasAnyAudio ||
            selectedStickers.isNotEmpty()
        )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(bgColor, bgColor.copy(alpha = 0.78f), Color(0xFF0B141A))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Background media preview layer
        when (activeMode) {
            StatusMediaType.PHOTO -> {
                if (photoBmp != null) {
                    Image(
                        bitmap = photoBmp.asImageBitmap(),
                        contentDescription = "Story photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            StatusMediaType.VIDEO -> {
                if (pickedVideoUri != null) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setVideoURI(pickedVideoUri)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        update = { view ->
                            if (!view.isPlaying) {
                                runCatching { view.start() }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (videoThumbBmp != null) {
                    Image(
                        bitmap = videoThumbBmp.asImageBitmap(),
                        contentDescription = "Video thumbnail",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            else -> Unit
        }

        // Top WhatsApp-style Creator Toolbar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("status_creator_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { bgIndex = (bgIndex + 1) % STORY_BG_PRESETS.size },
                        modifier = Modifier.testTag("status_color_button")
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = "Background color", tint = Color.White)
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = CircleShape,
                        modifier = Modifier
                            .clickable {
                                if (fontIndex == StatusFontStyle.entries.lastIndex) {
                                    fontIndex = 0
                                    textColorIndex = (textColorIndex + 1) % STORY_TEXT_COLORS.size
                                } else {
                                    fontIndex += 1
                                }
                            }
                            .padding(horizontal = 2.dp)
                    ) {
                        Text(
                            text = "Aa",
                            color = textColor,
                            fontFamily = fontFamilyFor(fontStyle),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(
                        onClick = { showEmojiSheet = true },
                        modifier = Modifier.testTag("status_emoji_button")
                    ) {
                        Icon(Icons.Default.EmojiEmotions, contentDescription = "Emojis & Stickers", tint = Color.White)
                    }
                    IconButton(
                        onClick = { showMusicSheet = true },
                        modifier = Modifier.testTag("status_music_button")
                    ) {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = "Add Music",
                            tint = if (hasAnyAudio) OnlineGreen else Color.White
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showTagSheet = true },
                            modifier = Modifier.testTag("status_tag_friends_button")
                        ) {
                            Icon(
                                Icons.Default.AlternateEmail,
                                contentDescription = "Tag Friends",
                                tint = if (taggedFriends.isNotEmpty()) OnlineGreen else Color.White
                            )
                        }
                        if (taggedFriends.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(OnlineGreen),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = taggedFriends.size.toString(),
                                    fontSize = 10.sp,
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Story Type Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusModeChip(
                    selected = activeMode == StatusMediaType.TEXT,
                    icon = Icons.Default.TextFields,
                    label = "Text",
                    onClick = { activeMode = StatusMediaType.TEXT }
                )
                StatusModeChip(
                    selected = activeMode == StatusMediaType.PHOTO,
                    icon = Icons.Default.Image,
                    label = "Photo",
                    onClick = {
                        activeMode = StatusMediaType.PHOTO
                        if (photoBase64 == null) {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
                )
                StatusModeChip(
                    selected = activeMode == StatusMediaType.VIDEO,
                    icon = Icons.Default.Videocam,
                    label = "Video",
                    onClick = {
                        activeMode = StatusMediaType.VIDEO
                        if (pickedVideoUri == null) {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        }
                    }
                )
                StatusModeChip(
                    selected = activeMode == StatusMediaType.AUDIO,
                    icon = Icons.Default.GraphicEq,
                    label = "Audio/Music",
                    onClick = {
                        activeMode = StatusMediaType.AUDIO
                        if (!hasAnyAudio) showMusicSheet = true
                    }
                )
            }
        }

        // Center Live Canvas (Text + Stickers + Music Pill + Tags)
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 90.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isProcessingMedia) {
                CircularProgressIndicator(color = Color.White)
            }
            if (!statusNotice.isNullOrBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = statusNotice.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (activeMode == StatusMediaType.AUDIO && !hasAnyAudio) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = OnlineGreen, modifier = Modifier.size(38.dp))
                        Text(
                            text = if (isRecordingVoice) "Recording voice... ${recordingSec}s" else "Pick Music, Audio File, or Record Voice",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (hasAnyAudio) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = OnlineGreen, modifier = Modifier.size(18.dp))
                        Text(
                            text = activeMusicTitle.ifBlank { "Audio attached" },
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(190.dp)
                        )
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove audio",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier
                                .size(18.dp)
                                .clickable {
                                    selectedTrack = null
                                    customAudioTitle = ""
                                    customAudioInlineB64 = null
                                    customAudioChunks = emptyList()
                                    musicPlayer.stop()
                                    previewingTrackId = null
                                }
                        )
                    }
                }
            }

            if (selectedStickers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedStickers.forEachIndexed { idx, emoji ->
                        Surface(
                            color = Color.Black.copy(alpha = 0.35f),
                            shape = CircleShape,
                            modifier = Modifier.clickable { selectedStickers.removeAt(idx) }
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 30.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (taggedFriends.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    taggedFriends.forEach { friend ->
                        AssistChip(
                            onClick = { taggedFriends.remove(friend) },
                            label = {
                                Text("@${friend.friendName} ✕", color = Color.White, fontWeight = FontWeight.SemiBold)
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = Color(0xFF005C4B).copy(alpha = 0.85f)
                            )
                        )
                    }
                }
            }

            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it.take(500) },
                placeholder = {
                    Text(
                        text = if (activeMode == StatusMediaType.TEXT) "Type a WhatsApp-style status, emojis & mentions..." else "Add a caption, emoji or @note...",
                        color = Color.White.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    color = textColor,
                    fontFamily = fontFamilyFor(fontStyle),
                    fontWeight = if (fontStyle == StatusFontStyle.BOLD) FontWeight.ExtraBold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor,
                    focusedBorderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    focusedContainerColor = Color.Black.copy(alpha = 0.25f),
                    unfocusedContainerColor = Color.Black.copy(alpha = 0.18f)
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("status_caption_input")
            )
        }

        // Bottom Controls Dock (Quick Emojis, Media Pickers, Mic, & Share Button)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quick Emoji Bar
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(STORY_EMOJIS.take(16)) { emoji ->
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = CircleShape,
                        modifier = Modifier.clickable { caption = (caption + emoji).take(500) }
                    ) {
                        Text(
                            text = emoji,
                            fontSize = 20.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Bottom Media Actions + Share Story Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Default.Image, contentDescription = "Pick Photo", tint = Color.White)
                    }
                    IconButton(onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val uri = MediaUtils.createTempCameraUri(context)
                            pendingCameraUri = uri
                            cameraLauncher.launch(uri)
                        } else {
                            cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Camera Photo", tint = Color.White)
                    }
                    IconButton(onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }) {
                        Icon(Icons.Default.Videocam, contentDescription = "Pick Video", tint = Color.White)
                    }
                    IconButton(onClick = {
                        if (isRecordingVoice) {
                            val result = voiceRecorder.stopRecordingToBase64()
                            isRecordingVoice = false
                            if (result != null) {
                                selectedTrack = null
                                customAudioInlineB64 = result.first
                                customAudioChunks = emptyList()
                                customAudioDurationSec = result.second
                                customAudioTitle = "Voice Story (${result.second}s)"
                                if (activeMode == StatusMediaType.TEXT) activeMode = StatusMediaType.AUDIO
                            }
                        } else {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                isRecordingVoice = voiceRecorder.startRecording()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    }) {
                        Icon(
                            imageVector = if (isRecordingVoice) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isRecordingVoice) "Stop Voice Recording" else "Record Voice Story",
                            tint = if (isRecordingVoice) CallDeclineRed else Color.White
                        )
                    }
                    IconButton(onClick = {
                        audioFilePicker.launch(arrayOf("audio/*"))
                    }) {
                        Icon(Icons.Default.AudioFile, contentDescription = "Pick Audio Song", tint = Color.White)
                    }
                }

                Button(
                    onClick = {
                        val resolvedMedia = when (activeMode) {
                            StatusMediaType.VIDEO -> videoThumbBase64
                            StatusMediaType.PHOTO -> photoBase64
                            else -> photoBase64
                        }
                        val (chunksToUpload, chunkKind, durationSec) = when (activeMode) {
                            StatusMediaType.VIDEO -> Triple(videoChunks, "VIDEO", videoDurationSec)
                            else -> Triple(customAudioChunks, "AUDIO", customAudioDurationSec)
                        }
                        val finalType = when {
                            activeMode == StatusMediaType.VIDEO && (pickedVideoUri != null || !videoThumbBase64.isNullOrBlank()) -> StatusMediaType.VIDEO
                            activeMode == StatusMediaType.PHOTO && !photoBase64.isNullOrBlank() -> StatusMediaType.PHOTO
                            hasAnyAudio && photoBase64.isNullOrBlank() -> StatusMediaType.AUDIO
                            !photoBase64.isNullOrBlank() -> StatusMediaType.PHOTO
                            else -> StatusMediaType.TEXT
                        }
                        onPostStatus(
                            StatusDraftPayload(
                                statusType = finalType,
                                caption = caption,
                                fontStyle = fontStyle.name,
                                textColorHex = textColorHex,
                                stickers = selectedStickers.toList(),
                                musicTrackId = activeMusicId,
                                musicTitle = activeMusicTitle,
                                mediaBase64 = resolvedMedia,
                                audioBase64 = customAudioInlineB64,
                                mediaDurationSec = durationSec,
                                chunksBase64 = chunksToUpload,
                                chunkKind = chunkKind,
                                backgroundHex = bgHex,
                                taggedFriends = taggedFriends.toList()
                            )
                        )
                        onBack()
                    },
                    enabled = canPost,
                    colors = ButtonDefaults.buttonColors(containerColor = OnlineGreen, contentColor = Color.Black),
                    modifier = Modifier.testTag("post_status_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Emoji & Sticker Picker Bottom Sheet
    if (showEmojiSheet) {
        ModalBottomSheet(onDismissRequest = { showEmojiSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Stickers & Emojis", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Tap to add big sticker on story (up to 16)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(STORY_EMOJIS) { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable {
                                    if (selectedStickers.size < 16) selectedStickers.add(emoji)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 26.sp)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // Music Library & Custom Audio Picker Bottom Sheet
    if (showMusicSheet) {
        ModalBottomSheet(onDismissRequest = {
            musicPlayer.stop()
            previewingTrackId = null
            showMusicSheet = false
        }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Story Music & Audio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Select a track for your story or pick an audio file", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = {
                        musicPlayer.stop()
                        previewingTrackId = null
                        showMusicSheet = false
                        audioFilePicker.launch(arrayOf("audio/*"))
                    }) {
                        Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("My File")
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(StoryMusicLibrary.tracks, key = { it.id }) { track ->
                        val isSelected = selectedTrack?.id == track.id
                        val isPreviewing = previewingTrackId == track.id
                        Card(
                            onClick = {
                                selectedTrack = track
                                customAudioTitle = ""
                                customAudioInlineB64 = null
                                customAudioChunks = emptyList()
                                customAudioDurationSec = 10L
                                musicPlayer.stop()
                                previewingTrackId = null
                                showMusicSheet = false
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(parseSafeColor(track.accentHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${track.artist} • ${track.mood} • ${track.bpm} BPM", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = {
                                    if (isPreviewing) {
                                        musicPlayer.stop()
                                        previewingTrackId = null
                                    } else {
                                        previewingTrackId = track.id
                                        scope.launch {
                                            val wav = StoryMusicLibrary.getOrGenerateWavFile(context, track.id)
                                            if (wav != null && previewingTrackId == track.id) {
                                                musicPlayer.playFile(track.id, wav, looping = true)
                                            }
                                        }
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (isPreviewing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Preview track",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (isSelected) {
                                    Icon(Icons.Default.Check, contentDescription = "Selected", tint = OnlineGreen)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Tag Friends (@Mention) Bottom Sheet
    if (showTagSheet) {
        var tagSearch by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showTagSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text("Tag Friends in Story (@Mention)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Tagged friends are highlighted on your story", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = tagSearch,
                    onValueChange = { tagSearch = it },
                    placeholder = { Text("Search contacts...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                val activeContacts = contacts.filter { !it.blocked }.filter {
                    tagSearch.isBlank() ||
                        it.friendName.contains(tagSearch, ignoreCase = true) ||
                        it.friendPhone.contains(tagSearch, ignoreCase = true)
                }
                if (activeContacts.isEmpty()) {
                    Text(
                        text = "No saved friends yet. Add friends by phone number first to tag them!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(activeContacts, key = { it.friendUid }) { friend ->
                            val isTagged = taggedFriends.any { it.friendUid == friend.friendUid }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isTagged) {
                                            taggedFriends.removeAll { it.friendUid == friend.friendUid }
                                        } else {
                                            taggedFriends.add(friend)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isTagged,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (!isTagged) taggedFriends.add(friend)
                                        } else {
                                            taggedFriends.removeAll { it.friendUid == friend.friendUid }
                                        }
                                    }
                                )
                                Spacer(Modifier.width(8.dp))
                                InitialsAvatar(name = friend.friendName, sizeDp = 40)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(friend.friendName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(friend.friendPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = { showTagSheet = false },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                ) {
                    Text("Done (${taggedFriends.size} tagged)")
                }
            }
        }
    }
}

@Composable
private fun StatusModeChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text(label, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.White.copy(alpha = 0.14f),
            labelColor = Color.White,
            iconColor = Color.White,
            selectedContainerColor = OnlineGreen,
            selectedLabelColor = Color.Black,
            selectedLeadingIconColor = Color.Black
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatusViewerScreen(
    stories: List<UserStatus>,
    initialIndex: Int,
    myUid: String,
    contacts: List<FriendContact>,
    onLoadStatusChunks: suspend (String) -> List<String>,
    onViewed: (UserStatus) -> Unit,
    onReply: (UserStatus, String) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val storyAudioPlayer = remember(context) { StoryAudioPlayer(context) }

    var currentIndex by remember(stories.size) { mutableIntStateOf(initialIndex.coerceIn(0, (stories.size - 1).coerceAtLeast(0))) }
    val status = stories.getOrNull(currentIndex) ?: return

    var isPaused by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var progress by remember(status.id) { mutableFloatStateOf(0f) }
    var replyText by remember { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    var resolvedVideoFile by remember(status.id) { mutableStateOf<File?>(null) }
    var isLoadingMedia by remember(status.id) { mutableStateOf(false) }

    val isOwner = status.ownerUid == myUid
    val isTaggedMe = myUid in status.taggedUids
    val resolvedType = status.resolvedType()
    val contactsByUid = remember(contacts) { contacts.associateBy { it.friendUid } }

    DisposableEffect(Unit) {
        onDispose { storyAudioPlayer.stop() }
    }

    LaunchedEffect(isMuted) {
        storyAudioPlayer.setMuted(isMuted)
    }

    // Mark viewed + load audio / video chunks cleanly per slide
    LaunchedEffect(status.id) {
        onViewed(status)
        storyAudioPlayer.stop()
        resolvedVideoFile = null
        isLoadingMedia = false

        val needChunks = status.hasChunks || status.chunkCount > 0
        if (resolvedType == StatusMediaType.VIDEO && needChunks) {
            isLoadingMedia = true
            val chunks = onLoadStatusChunks(status.id)
            if (chunks.isNotEmpty()) {
                resolvedVideoFile = MediaUtils.writeChunksToCacheFile(context, chunks, "view_video_${status.id}.mp4")
            }
            isLoadingMedia = false
        }

        // Audio / Music playback (inline voice, chunked audio, or built-in track)
        if (!status.audioBase64.isNullOrBlank()) {
            val file = MediaUtils.writeBase64ToCacheFile(context, status.audioBase64!!, "view_aud_${status.id}.m4a")
            if (file != null) {
                storyAudioPlayer.playFile(status.id, file, looping = true, muted = isMuted)
            }
        } else if (resolvedType == StatusMediaType.AUDIO && needChunks) {
            isLoadingMedia = true
            val chunks = onLoadStatusChunks(status.id)
            if (chunks.isNotEmpty()) {
                val file = MediaUtils.writeChunksToCacheFile(context, chunks, "view_aud_chunk_${status.id}.mp3")
                if (file != null) {
                    storyAudioPlayer.playFile(status.id, file, looping = true, muted = isMuted)
                }
            }
            isLoadingMedia = false
        } else if (status.musicTrackId.isNotBlank()) {
            val wav = StoryMusicLibrary.getOrGenerateWavFile(context, status.musicTrackId)
            if (wav != null) {
                storyAudioPlayer.playFile(status.musicTrackId, wav, looping = true, muted = isMuted)
            }
        }
    }

    // Segmented progress auto-advance timer
    val effectivePaused = isPaused || showViewersSheet || confirmDelete || replyText.isNotBlank()
    LaunchedEffect(effectivePaused) {
        if (effectivePaused) storyAudioPlayer.pause() else storyAudioPlayer.resume()
    }

    LaunchedEffect(status.id, effectivePaused, isLoadingMedia) {
        val totalMs = (status.mediaDurationSec.takeIf { it > 0L }?.times(1000L) ?: 6500L).coerceIn(6000L, 25000L)
        val stepMs = 50L
        while (progress < 1f) {
            delay(stepMs)
            if (!effectivePaused && !isLoadingMedia) {
                progress = (progress + stepMs.toFloat() / totalMs.toFloat()).coerceAtMost(1f)
            }
        }
        if (currentIndex < stories.lastIndex) {
            currentIndex += 1
        } else {
            onClose()
        }
    }

    val bgColor = remember(status.backgroundHex) { parseSafeColor(status.backgroundHex) }
    val bmp = remember(status.mediaBase64) { MediaUtils.decodeBase64Bitmap(status.mediaBase64) }
    val fontStyle = status.resolvedFont()
    val textColor = remember(status.textColorHex) { parseSafeColor(status.textColorHex, Color.White) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(bgColor, bgColor.copy(alpha = 0.8f), Color(0xFF0B141A))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .pointerInput(status.id, currentIndex, stories.size) {
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        tryAwaitRelease()
                        isPaused = false
                    },
                    onTap = { offset ->
                        if (offset.x < size.width * 0.30f) {
                            if (currentIndex > 0) currentIndex -= 1 else progress = 0f
                        } else {
                            if (currentIndex < stories.lastIndex) currentIndex += 1 else onClose()
                        }
                    }
                )
            }
    ) {
        // Media Display Layer
        if (resolvedType == StatusMediaType.VIDEO && resolvedVideoFile != null) {
            val videoFile = resolvedVideoFile!!
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setVideoPath(videoFile.absolutePath)
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                            start()
                        }
                    }
                },
                update = { view ->
                    runCatching {
                        if (effectivePaused && view.isPlaying) view.pause()
                        else if (!effectivePaused && !view.isPlaying) view.start()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Status media",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isLoadingMedia) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = OnlineGreen, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Text("Loading story media...", color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Top Segmented Progress Bars + Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.38f))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                stories.forEachIndexed { idx, _ ->
                    val segProgress = when {
                        idx < currentIndex -> 1f
                        idx == currentIndex -> progress
                        else -> 0f
                    }
                    LinearProgressIndicator(
                        progress = { segProgress },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = Color.White)
                }
                InitialsAvatar(name = status.ownerName, sizeDp = 38)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(status.ownerName, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${formatShortTime(status.createdAt?.toDate()?.time)} • ${status.viewerUids.size} views",
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (status.musicTrackId.isNotBlank() || !status.audioBase64.isNullOrBlank() || resolvedType == StatusMediaType.VIDEO || resolvedType == StatusMediaType.AUDIO) {
                    IconButton(onClick = { isMuted = !isMuted }) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute/Unmute",
                            tint = Color.White
                        )
                    }
                }
                if (isOwner) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Story", tint = Color.White)
                    }
                }
            }
        }

        // Center / Floating Story Overlay (Audio Pill + Stickers + Tags + Styled Text)
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isTaggedMe) {
                Surface(
                    color = OnlineGreen,
                    shape = CircleShape
                ) {
                    Text(
                        text = "✨ Tagged You",
                        color = Color.Black,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            if (status.musicTitle.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = OnlineGreen, modifier = Modifier.size(18.dp))
                        Text(
                            text = status.musicTitle,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (status.stickers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    status.stickers.forEach { emoji ->
                        Text(text = emoji, fontSize = 36.sp)
                    }
                }
            }

            if (status.taggedNames.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    status.taggedNames.values.forEach { taggedName ->
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "@$taggedName",
                                color = OnlineGreen,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (status.caption.isNotBlank() && resolvedType == StatusMediaType.TEXT) {
                Text(
                    text = status.caption,
                    color = textColor,
                    fontFamily = fontFamilyFor(fontStyle),
                    fontWeight = if (fontStyle == StatusFontStyle.BOLD) FontWeight.ExtraBold else FontWeight.SemiBold,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Bottom Bar: Caption Pill (for media) + Viewers (Owner) OR Quick Reactions & Reply (Viewer)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (status.caption.isNotBlank() && resolvedType != StatusMediaType.TEXT) {
                Text(
                    text = status.caption,
                    color = textColor,
                    fontFamily = fontFamilyFor(fontStyle),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (isOwner) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    OutlinedButton(
                        onClick = { showViewersSheet = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Seen by ${status.viewerUids.size}")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    STORY_QUICK_REACTIONS.forEach { reaction ->
                        Surface(
                            color = Color.White.copy(alpha = 0.16f),
                            shape = CircleShape,
                            modifier = Modifier.clickable { onReply(status, reaction) }
                        ) {
                            Text(reaction, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it.take(300) },
                        placeholder = { Text("Reply to ${status.ownerName}...", color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = OnlineGreen,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.45f)
                        ),
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (replyText.isNotBlank()) {
                                onReply(status, replyText)
                                replyText = ""
                            }
                        },
                        enabled = replyText.isNotBlank(),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply", tint = Color.Black)
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        ModalBottomSheet(onDismissRequest = { showViewersSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Story Insights", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Viewed by ${status.viewerUids.size} people", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(10.dp))
                status.viewerUids.forEach { uid ->
                    val label = if (uid == myUid) "You" else contactsByUid[uid]?.friendName ?: "User ($uid)"
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InitialsAvatar(name = label, sizeDp = 36)
                        Spacer(Modifier.width(10.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (status.taggedNames.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Tagged Friends", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    status.taggedNames.values.forEach { name ->
                        Text("@$name", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this story?") },
            text = { Text("This story will be removed for everyone.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete(status.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

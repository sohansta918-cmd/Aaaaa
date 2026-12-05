package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.media.CallMediaEngine
import com.example.media.CallToneManager
import com.example.media.MediaUtils
import com.example.model.CallPacket
import com.example.model.CallRecord
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.OnlineGreen
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

@Composable
fun ActiveCallScreen(
    call: CallRecord,
    myUid: String,
    packets: List<CallPacket> = emptyList(),
    onSendMediaPacket: (seq: Long, kind: String, payloadBase64: String) -> Unit = { _, _, _ -> },
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onEnd: (durationSec: Long) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val callToneManager = remember(context) { CallToneManager(context) }

    val isCaller = call.callerUid == myUid
    val isVideo = call.resolvedType() == CallType.VIDEO
    val status = call.resolvedStatus()
    val peerName = if (isCaller) call.calleeName else call.callerName
    val peerPhone = if (isCaller) call.calleePhone else call.callerPhone

    var micMuted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(isVideo) }
    var videoEnabled by remember { mutableStateOf(isVideo) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableLongStateOf(0L) }

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val mediaEngine = remember(call.id, myUid) {
        CallMediaEngine(
            context = context.applicationContext,
            myUid = myUid,
            onSendAudioPacket = { seq, b64 -> onSendMediaPacket(seq, "AUDIO", b64) },
            onSendVideoPacket = { seq, b64 -> onSendMediaPacket(seq, "VIDEO", b64) }
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.containsKey(Manifest.permission.RECORD_AUDIO)) {
            hasAudioPerm = results[Manifest.permission.RECORD_AUDIO] == true
        }
        if (results.containsKey(Manifest.permission.CAMERA)) {
            hasCameraPerm = results[Manifest.permission.CAMERA] == true
        }
    }

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
            if (isVideo && !hasCameraPerm) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
    }

    LaunchedEffect(status, isCaller, call.id) {
        if (status == CallStatus.RINGING && !isCaller) {
            callToneManager.startRinging(call.id)
        } else {
            callToneManager.stopRinging()
        }
        if (status == CallStatus.ACTIVE) {
            while (true) {
                delay(1000L)
                elapsedSec += 1L
            }
        }
    }

    LaunchedEffect(status, hasAudioPerm) {
        if (status == CallStatus.ACTIVE && hasAudioPerm) {
            mediaEngine.startAudio(speakerOn)
        }
    }

    LaunchedEffect(micMuted) {
        mediaEngine.setMicMuted(micMuted)
    }

    LaunchedEffect(speakerOn) {
        mediaEngine.setSpeakerphone(speakerOn)
    }

    var remoteVideoBmp by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(packets, status) {
        if (status == CallStatus.ACTIVE) {
            mediaEngine.onIncomingPackets(packets)
            if (isVideo) {
                val latestFrame = packets
                    .filter { it.senderId != myUid && it.kind == "VIDEO" }
                    .maxByOrNull { it.seq }
                if (latestFrame != null) {
                    remoteVideoBmp = MediaUtils.decodeBase64Bitmap(latestFrame.payloadBase64)
                }
            }
        }
    }

    DisposableEffect(call.id) {
        onDispose {
            callToneManager.stopRinging()
            mediaEngine.shutdownExecutor()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B141A))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
    ) {
        if (isVideo && status == CallStatus.ACTIVE && remoteVideoBmp != null) {
            Image(
                bitmap = remoteVideoBmp!!.asImageBitmap(),
                contentDescription = "Remote video feed",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isVideo) "STA SOHAN VIDEO CALL" else "STA SOHAN VOICE CALL",
                style = MaterialTheme.typography.labelLarge,
                color = OnlineGreen
            )
            if (remoteVideoBmp == null) {
                Spacer(Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E2D36))
                        .border(2.dp, OnlineGreen, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = peerName.firstOrNull()?.uppercaseChar()?.toString() ?: "F",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(peerName, style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
            Text(peerPhone, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.78f))
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    status == CallStatus.RINGING -> if (isCaller) "Ringing..." else "Incoming call..."
                    status == CallStatus.ACTIVE && !hasAudioPerm -> "Microphone permission needed"
                    status == CallStatus.ACTIVE -> String.format("%02d:%02d • Live Audio", elapsedSec / 60, elapsedSec % 60)
                    else -> status.name
                },
                style = MaterialTheme.typography.titleMedium,
                color = OnlineGreen
            )
        }

        if (isVideo && status == CallStatus.ACTIVE && videoEnabled && hasCameraPerm) {
            val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
            var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

            DisposableEffect(Unit) {
                onDispose {
                    try {
                        ProcessCameraProvider.getInstance(context).get().unbindAll()
                    } catch (_: Exception) {
                    }
                    analysisExecutor.shutdownNow()
                }
            }

            LaunchedEffect(previewViewRef, useFrontCamera) {
                val previewView = previewViewRef ?: return@LaunchedEffect
                val providerFuture = ProcessCameraProvider.getInstance(context)
                providerFuture.addListener({
                    try {
                        val provider = providerFuture.get()
                        val selector = if (useFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        val preview = Preview.Builder().build().apply {
                            setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .apply {
                                setAnalyzer(analysisExecutor) { image ->
                                    try {
                                        val planes = image.planes
                                        if (planes.size >= 3) {
                                            mediaEngine.maybeSendCameraFrame(
                                                yBuffer = planes[0].buffer,
                                                uBuffer = planes[1].buffer,
                                                vBuffer = planes[2].buffer,
                                                yStride = planes[0].rowStride,
                                                uStride = planes[1].rowStride,
                                                uPixelStride = planes[1].pixelStride,
                                                vStride = planes[2].rowStride,
                                                vPixelStride = planes[2].pixelStride,
                                                width = image.width,
                                                height = image.height,
                                                rotationDegrees = image.imageInfo.rotationDegrees
                                            )
                                        }
                                    } finally {
                                        image.close()
                                    }
                                }
                            }
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    } catch (_: Exception) {
                    }
                }, ContextCompat.getMainExecutor(context))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 4.dp)
                    .size(width = 104.dp, height = 148.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.5.dp, OnlineGreen, RoundedCornerShape(14.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (status == CallStatus.RINGING && !isCaller) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(CallDeclineRed)
                            .testTag("decline_call_button")
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "Decline", tint = Color.White)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Decline", color = Color.White)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAnswer,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen)
                            .testTag("answer_call_button")
                    ) {
                        Icon(
                            if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = "Answer",
                            tint = Color.White
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Answer", color = Color.White)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CallControlIcon(
                        icon = if (micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (micMuted) "Unmute" else "Mute",
                        active = micMuted,
                        onClick = { micMuted = !micMuted }
                    )
                    CallControlIcon(
                        icon = Icons.Default.VolumeUp,
                        label = "Speaker",
                        active = speakerOn,
                        onClick = { speakerOn = !speakerOn }
                    )
                    if (isVideo) {
                        CallControlIcon(
                            icon = if (videoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            label = "Video",
                            active = videoEnabled,
                            onClick = { videoEnabled = !videoEnabled }
                        )
                        CallControlIcon(
                            icon = Icons.Default.Cameraswitch,
                            label = "Flip",
                            active = !useFrontCamera,
                            onClick = { useFrontCamera = !useFrontCamera }
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
                IconButton(
                    onClick = { onEnd(elapsedSec) },
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(CallDeclineRed)
                        .testTag("end_call_button")
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun CallControlIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color(0xFF202C33))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
    }
}

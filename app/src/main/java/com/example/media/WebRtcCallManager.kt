package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import com.example.model.CallSignal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Full real-time WebRTC VoIP + Video Call engine using PeerConnection,
 * hardware AcousticEchoCanceler / NoiseSuppressor via JavaAudioDeviceModule,
 * and Google STUN servers with Firestore SDP/ICE signaling.
 */
class WebRtcCallManager(
    private val context: Context,
    private val myUid: String,
    private val isCaller: Boolean,
    private val isVideo: Boolean,
    private val onSendSignal: (
        signalId: String,
        signalType: String,
        sdp: String,
        sdpMid: String,
        sdpMLineIndex: Long,
        candidate: String
    ) -> Unit
) {
    val eglBase: EglBase = EglBase.create()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var audioFocusRequest: AudioFocusRequest? = null

    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var localSink: SurfaceViewRenderer? = null
    private var remoteSink: SurfaceViewRenderer? = null

    private val started = AtomicBoolean(false)
    private val disposed = AtomicBoolean(false)
    private val iceCandidateIndex = AtomicInteger(0)
    private val processedSignalKeys = mutableSetOf<String>()
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false
    private var offerSent = false
    private var answerSent = false

    private val _iceState = MutableStateFlow(PeerConnection.IceConnectionState.NEW)
    val iceState: StateFlow<PeerConnection.IceConnectionState> = _iceState.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _statusText = MutableStateFlow("Connecting...")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        localSink = renderer
        if (renderer != null) {
            runCatching { localVideoTrack?.addSink(renderer) }
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer?) {
        remoteSink = renderer
        if (renderer != null) {
            runCatching { remoteVideoTrack?.addSink(renderer) }
        }
    }

    fun start(hasAudioPerm: Boolean, hasCameraPerm: Boolean, speakerOn: Boolean) {
        if (disposed.get() || started.getAndSet(true)) return
        if (!hasAudioPerm) {
            started.set(false)
            _statusText.value = "Microphone permission needed"
            return
        }

        ensurePeerConnectionFactoryInitialized(context.applicationContext)
        configureAudioSession(speakerOn)

        try {
            val adm = JavaAudioDeviceModule.builder(context.applicationContext)
                .setUseHardwareAcousticEchoCanceler(AcousticEchoCanceler.isAvailable())
                .setUseHardwareNoiseSuppressor(NoiseSuppressor.isAvailable())
                .setSamplesReadyCallback { samples ->
                    val data = samples.data
                    if (data.size >= 2) {
                        var sum = 0L
                        var count = 0
                        var i = 0
                        while (i + 1 < data.size) {
                            val lo = data[i].toInt() and 0xFF
                            val hi = data[i + 1].toInt()
                            val sample = (hi shl 8) or lo
                            sum += abs(sample.toShort().toInt())
                            count++
                            i += 4
                        }
                        if (count > 0) {
                            _micLevel.value = ((sum / count) / 3500f).coerceIn(0f, 1f)
                        }
                    }
                }
                .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                    override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                        Log.e(TAG, "WebRTC AudioRecord init error: $errorMessage")
                    }

                    override fun onWebRtcAudioRecordStartError(
                        errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                        errorMessage: String?
                    ) {
                        Log.e(TAG, "WebRTC AudioRecord start error ($errorCode): $errorMessage")
                    }

                    override fun onWebRtcAudioRecordError(errorMessage: String?) {
                        Log.e(TAG, "WebRTC AudioRecord error: $errorMessage")
                    }
                })
                .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                    override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                        Log.e(TAG, "WebRTC AudioTrack init error: $errorMessage")
                    }

                    override fun onWebRtcAudioTrackStartError(
                        errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                        errorMessage: String?
                    ) {
                        Log.e(TAG, "WebRTC AudioTrack start error ($errorCode): $errorMessage")
                    }

                    override fun onWebRtcAudioTrackError(errorMessage: String?) {
                        Log.e(TAG, "WebRTC AudioTrack error: $errorMessage")
                    }
                })
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
            val pcf = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            factory = pcf

            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
                PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer()
            )
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            val pc = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    if (newState != null) {
                        _iceState.value = newState
                        _statusText.value = when (newState) {
                            PeerConnection.IceConnectionState.CONNECTED,
                            PeerConnection.IceConnectionState.COMPLETED -> "HD Call Connected"
                            PeerConnection.IceConnectionState.CHECKING -> "Connecting peer audio..."
                            PeerConnection.IceConnectionState.FAILED -> "Reconnecting via Cloud Relay..."
                            PeerConnection.IceConnectionState.DISCONNECTED -> "Reconnecting..."
                            else -> "Connecting..."
                        }
                    }
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) {}

                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null || disposed.get()) return
                    val idx = iceCandidateIndex.incrementAndGet()
                    onSendSignal(
                        "ice_${myUid}_$idx",
                        "ICE",
                        "",
                        candidate.sdpMid ?: "0",
                        candidate.sdpMLineIndex.toLong().coerceIn(0L, 16L),
                        candidate.sdp
                    )
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

                override fun onAddStream(stream: MediaStream?) {
                    val vTrack = stream?.videoTracks?.firstOrNull()
                    if (vTrack != null) attachRemoteTrack(vTrack)
                }

                override fun onRemoveStream(stream: MediaStream?) {}

                override fun onDataChannel(dataChannel: DataChannel?) {}

                override fun onRenegotiationNeeded() {}

                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) attachRemoteTrack(track)
                    if (track is AudioTrack) track.setEnabled(true)
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) attachRemoteTrack(track)
                    if (track is AudioTrack) track.setEnabled(true)
                }
            })

            if (pc == null) {
                Log.e(TAG, "PeerConnection creation returned null")
                _statusText.value = "Switching to Cloud Relay..."
                return
            }
            peerConnection = pc

            // Create and attach AudioTrack
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val aSrc = pcf.createAudioSource(audioConstraints)
            audioSource = aSrc
            val aTrack = pcf.createAudioTrack("ARDAMSa0", aSrc).apply {
                setEnabled(true)
                setVolume(1.5)
            }
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("ARDAMS"))

            // Create and attach VideoTrack when video call + camera permission granted
            if (isVideo && hasCameraPerm) {
                startCameraCapture(pcf, pc)
            }

            // Caller initiates the WebRTC Offer immediately
            if (isCaller && !offerSent) {
                offerSent = true
                createAndSendOffer(pc)
            }
        } catch (e: Exception) {
            Log.e(TAG, "WebRTC start failed", e)
            _statusText.value = "Switching to Cloud Relay..."
        }
    }

    private fun startCameraCapture(pcf: PeerConnectionFactory, pc: PeerConnection) {
        try {
            val capturer = createCameraCapturer() ?: return
            videoCapturer = capturer
            val texHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", eglBase.eglBaseContext)
            surfaceTextureHelper = texHelper
            val vSrc = pcf.createVideoSource(capturer.isScreencast)
            videoSource = vSrc
            capturer.initialize(texHelper, context.applicationContext, vSrc.capturerObserver)
            capturer.startCapture(640, 480, 24)
            val vTrack = pcf.createVideoTrack("ARDAMSv0", vSrc).apply {
                setEnabled(true)
            }
            localVideoTrack = vTrack
            localSink?.let { sink -> runCatching { vTrack.addSink(sink) } }
            pc.addTrack(vTrack, listOf("ARDAMS"))
        } catch (e: Exception) {
            Log.w(TAG, "Camera capturer init error: ${e.message}")
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        val enumerator = if (Camera2Enumerator.isSupported(context)) {
            Camera2Enumerator(context)
        } else {
            Camera1Enumerator(true)
        }
        val names = enumerator.deviceNames
        val front = names.firstOrNull { enumerator.isFrontFacing(it) }
        if (front != null) {
            enumerator.createCapturer(front, null)?.let { return it }
        }
        val fallback = names.firstOrNull()
        return fallback?.let { enumerator.createCapturer(it, null) }
    }

    private fun attachRemoteTrack(track: VideoTrack) {
        track.setEnabled(true)
        remoteVideoTrack = track
        _hasRemoteVideo.value = true
        remoteSink?.let { sink ->
            runCatching { track.addSink(sink) }
        }
    }

    fun onIncomingSignals(signals: List<CallSignal>) {
        if (disposed.get()) return
        val pc = peerConnection ?: return

        val ordered = signals
            .filter { it.senderId != myUid }
            .sortedBy {
                when (it.signalType) {
                    "OFFER" -> 0
                    "ANSWER" -> 1
                    else -> 2
                }
            }

        for (sig in ordered) {
            val key = "${sig.id}_${sig.signalType}_${sig.senderId}"
            if (!processedSignalKeys.add(key)) continue

            when (sig.signalType) {
                "OFFER" -> {
                    if (!isCaller && sig.sdp.isNotBlank() && !answerSent) {
                        answerSent = true
                        val desc = SessionDescription(SessionDescription.Type.OFFER, sig.sdp)
                        pc.setRemoteDescription(SimpleSdpObserver("setRemoteOffer") {
                            synchronized(pendingRemoteCandidates) {
                                remoteDescriptionSet = true
                                pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
                                pendingRemoteCandidates.clear()
                            }
                            createAndSendAnswer(pc)
                        }, desc)
                    }
                }

                "ANSWER" -> {
                    if (isCaller && sig.sdp.isNotBlank() && !remoteDescriptionSet) {
                        val desc = SessionDescription(SessionDescription.Type.ANSWER, sig.sdp)
                        pc.setRemoteDescription(SimpleSdpObserver("setRemoteAnswer") {
                            synchronized(pendingRemoteCandidates) {
                                remoteDescriptionSet = true
                                pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
                                pendingRemoteCandidates.clear()
                            }
                        }, desc)
                    }
                }

                "ICE" -> {
                    if (sig.candidate.isNotBlank()) {
                        val ice = IceCandidate(
                            sig.sdpMid.ifBlank { "0" },
                            sig.sdpMLineIndex.toInt(),
                            sig.candidate
                        )
                        synchronized(pendingRemoteCandidates) {
                            if (remoteDescriptionSet) {
                                pc.addIceCandidate(ice)
                            } else {
                                pendingRemoteCandidates.add(ice)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun createAndSendOffer(pc: PeerConnection) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null || disposed.get()) return
                pc.setLocalDescription(SimpleSdpObserver("setLocalOffer") {
                    onSendSignal("offer_${myUid}", "OFFER", sdp.description, "", 0L, "")
                }, sdp)
            }

            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) {
                Log.w(TAG, "createOffer failed: $error")
            }

            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    private fun createAndSendAnswer(pc: PeerConnection) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
        }
        pc.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null || disposed.get()) return
                pc.setLocalDescription(SimpleSdpObserver("setLocalAnswer") {
                    onSendSignal("answer_${myUid}", "ANSWER", sdp.description, "", 0L, "")
                }, sdp)
            }

            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) {
                Log.w(TAG, "createAnswer failed: $error")
            }

            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    fun setMicMuted(muted: Boolean) {
        runCatching { localAudioTrack?.setEnabled(!muted) }
        runCatching { audioDeviceModule?.setMicrophoneMute(muted) }
    }

    fun setVideoEnabled(enabled: Boolean) {
        runCatching { localVideoTrack?.setEnabled(enabled) }
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    fun setSpeakerphone(speakerOn: Boolean) {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val target = if (speakerOn) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    } ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                }
                if (target != null) {
                    audioManager.setCommunicationDevice(target)
                }
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        } catch (e: Exception) {
            Log.w(TAG, "Audio route error: ${e.message}")
        }
    }

    private fun configureAudioSession(speakerOn: Boolean) {
        try {
            previousAudioMode = audioManager.mode
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }

            // Ensure in-call volume isn't left at 0
            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            if (curVol <= 0 && maxVol > 0) {
                audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, (maxVol * 0.65f).toInt().coerceAtLeast(1), 0)
            }

            setSpeakerphone(speakerOn)
        } catch (e: Exception) {
            Log.w(TAG, "configureAudioSession error: ${e.message}")
        }
    }

    fun isConnected(): Boolean =
        _iceState.value == PeerConnection.IceConnectionState.CONNECTED ||
            _iceState.value == PeerConnection.IceConnectionState.COMPLETED

    fun dispose() {
        if (disposed.getAndSet(true)) return
        try {
            localSink?.let { sink -> runCatching { localVideoTrack?.removeSink(sink) } }
            remoteSink?.let { sink -> runCatching { remoteVideoTrack?.removeSink(sink) } }
            runCatching { videoCapturer?.stopCapture() }
            runCatching { videoCapturer?.dispose() }
            videoCapturer = null
            runCatching { surfaceTextureHelper?.dispose() }
            surfaceTextureHelper = null
            runCatching { videoSource?.dispose() }
            videoSource = null
            runCatching { audioSource?.dispose() }
            audioSource = null
            runCatching { peerConnection?.close() }
            runCatching { peerConnection?.dispose() }
            peerConnection = null
            runCatching { audioDeviceModule?.release() }
            audioDeviceModule = null
            runCatching { factory?.dispose() }
            factory = null
            runCatching { eglBase.release() }
        } finally {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                }
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = previousAudioMode
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.abandonAudioFocus(null)
                }
            } catch (_: Exception) {
            }
        }
    }

    private class SimpleSdpObserver(
        private val tag: String,
        private val onSuccess: () -> Unit = {}
    ) : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {
            onSuccess()
        }

        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "$tag create failure: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.w(TAG, "$tag set failure: $error")
        }
    }

    companion object {
        private const val TAG = "WebRtcCallManager"
        private val factoryInitialized = AtomicBoolean(false)

        fun ensurePeerConnectionFactoryInitialized(appContext: Context) {
            if (factoryInitialized.getAndSet(true)) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
        }
    }
}

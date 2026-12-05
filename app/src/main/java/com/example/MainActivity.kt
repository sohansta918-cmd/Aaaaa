package com.example

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.ChatRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.media.IncomingCallAlertPlayer
import com.example.model.CallStatus
import com.example.model.ChatMessage
import com.example.model.MessageType
import com.example.model.PhoneUtils
import com.example.model.UserProfile
import com.example.notifications.AppForegroundState
import com.example.notifications.ChatNotificationHelper
import com.example.notifications.MessageSyncWorker
import com.example.notifications.MessengerRealtimeService
import com.example.notifications.NetworkSyncObserver
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BannedAccountScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.HomeMessengerScreen
import com.example.ui.screens.MaintenanceScreen
import com.example.ui.screens.PhoneSetupScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.SettingsAndProfileScreen
import com.example.ui.screens.StatusCreatorScreen
import com.example.ui.screens.StatusViewerScreen
import com.example.ui.theme.StaSohanTheme
import com.example.ui.viewmodel.MessengerViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await

private const val PRIMARY_ADMIN_EMAIL = "sohansta918@gmail.com"

class MainActivity : ComponentActivity() {
    private lateinit var networkSyncObserver: NetworkSyncObserver
    private var pendingChatIdState by mutableStateOf<String?>(null)
    private var pendingAnswerCallIdState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ChatNotificationHelper.ensureChannels(this)
        MessageSyncWorker.schedulePeriodicSync(this)
        networkSyncObserver = NetworkSyncObserver(this)
        handleIncomingIntent(intent)

        setContent {
            val isOnline by networkSyncObserver.isOnline.collectAsStateWithLifecycle()
            AppRoot(
                isOnline = isOnline,
                pendingNotificationChatId = pendingChatIdState,
                onConsumeNotificationChatId = { pendingChatIdState = null },
                pendingAnswerCallId = pendingAnswerCallIdState,
                onConsumeAnswerCallId = { pendingAnswerCallIdState = null },
                onWakeForIncomingCall = { dismissKeyguard -> applyLockScreenWake(dismissKeyguard) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val chatId = intent.getStringExtra(ChatNotificationHelper.EXTRA_CHAT_ID)
        if (!chatId.isNullOrBlank()) {
            pendingChatIdState = chatId
        }
        val callId = intent.getStringExtra(ChatNotificationHelper.EXTRA_CALL_ID)
        val shouldAnswer = intent.getBooleanExtra(ChatNotificationHelper.EXTRA_CALL_ANSWER, false)
        if (!callId.isNullOrBlank()) {
            applyLockScreenWake(dismissKeyguard = shouldAnswer)
            if (shouldAnswer) {
                IncomingCallAlertPlayer.stopRinging()
                ChatNotificationHelper.cancelCallNotification(this, callId)
                pendingAnswerCallIdState = callId
            }
        }
    }

    private fun applyLockScreenWake(dismissKeyguard: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        if (dismissKeyguard && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        }
    }

    override fun onStart() {
        super.onStart()
        AppForegroundState.isActivityVisible = true
        networkSyncObserver.start()
        MessageSyncWorker.triggerImmediateSync(this)
        MessengerRealtimeService.startIfSignedIn(this)
    }

    override fun onStop() {
        super.onStop()
        AppForegroundState.isActivityVisible = false
        networkSyncObserver.stop()
    }
}

@Composable
private fun AppRoot(
    isOnline: Boolean,
    pendingNotificationChatId: String?,
    onConsumeNotificationChatId: () -> Unit,
    pendingAnswerCallId: String?,
    onConsumeAnswerCallId: () -> Unit,
    onWakeForIncomingCall: (Boolean) -> Unit
) {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        StaSohanTheme {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: MessengerViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        MessengerViewModel(ChatRepository(db), uid)
                    }
                }
            )
            AuthenticatedAppContent(
                viewModel = viewModel,
                isOnline = isOnline,
                pendingNotificationChatId = pendingNotificationChatId,
                onConsumeNotificationChatId = onConsumeNotificationChatId,
                pendingAnswerCallId = pendingAnswerCallId,
                onConsumeAnswerCallId = onConsumeAnswerCallId,
                onWakeForIncomingCall = onWakeForIncomingCall
            )
        }
    }
}

@Composable
private fun AuthenticatedAppContent(
    viewModel: MessengerViewModel,
    isOnline: Boolean,
    pendingNotificationChatId: String?,
    onConsumeNotificationChatId: () -> Unit,
    pendingAnswerCallId: String?,
    onConsumeAnswerCallId: () -> Unit,
    onWakeForIncomingCall: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val contactsState by viewModel.contactsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val callsState by viewModel.callsState.collectAsStateWithLifecycle()
    val isPinUnlocked by viewModel.isPinUnlocked.collectAsStateWithLifecycle()
    val activeChatId by viewModel.activeChatId.collectAsStateWithLifecycle()
    val lookupState by viewModel.lookupState.collectAsStateWithLifecycle()
    val isLookingUp by viewModel.isLookingUp.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        if (!bannerMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(bannerMessage!!)
            viewModel.clearBanner()
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ChatNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val currentProfile = (profileState as? UiState.Success)?.data
    val isCurrentUserBanned = currentProfile?.banned == true
    val authUser = Firebase.auth.currentUser
    val directEmailMatches = remember(authUser?.uid, authUser?.email, authUser?.isEmailVerified) {
        val candidateEmails = buildList {
            authUser?.email?.let { add(it.trim()) }
            authUser?.providerData?.forEach { info ->
                info.email?.let { add(it.trim()) }
            }
        }
        val emailMatch = candidateEmails.any { it.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true) }
        val verifiedOrGoogle = authUser?.isEmailVerified == true ||
            authUser?.providerData?.any {
                it.providerId == "google.com" && it.email.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)
            } == true
        emailMatch && verifiedOrGoogle
    }
    var verifiedAdminByClaimsOrDoc by remember(authUser?.uid) { mutableStateOf(false) }
    LaunchedEffect(authUser?.uid) {
        val u = Firebase.auth.currentUser ?: return@LaunchedEffect
        val tokenResult = runCatching { u.getIdToken(false).await() }.getOrNull()
        val claimEmail = (tokenResult?.claims?.get("email") as? String)?.trim()
        val claimVerified = tokenResult?.claims?.get("email_verified") as? Boolean ?: false
        if (claimEmail.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true) && claimVerified) {
            verifiedAdminByClaimsOrDoc = true
            return@LaunchedEffect
        }
        val dbId = context.getString(R.string.firestore_database_id)
        val isCoAdminDoc = runCatching {
            FirebaseFirestore.getInstance(dbId)
                .collection("admins")
                .document(u.uid)
                .get()
                .await()
                .exists()
        }.getOrDefault(false)
        if (isCoAdminDoc) {
            verifiedAdminByClaimsOrDoc = true
            return@LaunchedEffect
        }
        runCatching { u.reload().await() }
        val refreshed = Firebase.auth.currentUser
        val refreshedEmail = refreshed?.email ?: refreshed?.providerData?.firstNotNullOfOrNull { it.email }
        if (refreshedEmail.equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true) && refreshed?.isEmailVerified == true) {
            verifiedAdminByClaimsOrDoc = true
        }
    }
    val isAdminAccount = directEmailMatches || verifiedAdminByClaimsOrDoc
    val darkTheme = currentProfile?.darkModeEnabled ?: isSystemInDarkTheme()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(currentProfile?.userId, currentProfile?.normalizedPhone, isCurrentUserBanned) {
        val phone = currentProfile?.normalizedPhone
        if (!isCurrentUserBanned && !phone.isNullOrBlank()) {
            while (isActive) {
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    viewModel.updatePresence(true, phone)
                }
                delay(40_000L)
            }
        }
    }
    DisposableEffect(lifecycleOwner, currentProfile?.normalizedPhone, isCurrentUserBanned) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (!isCurrentUserBanned) {
                        viewModel.updatePresence(true, currentProfile?.normalizedPhone)
                    }
                }
                Lifecycle.Event.ON_STOP -> viewModel.updatePresence(false, currentProfile?.normalizedPhone)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel.currentUserId) {
        MessengerRealtimeService.startIfSignedIn(context)
    }

    // Real-time notification listener for new messages in background or non-active chats
    val chatsList = (chatsState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(chatsList, activeChatId, currentProfile?.userId) {
        val myUid = currentProfile?.userId ?: return@LaunchedEffect
        val storedWatermark = ChatNotificationHelper.getLastNotifiedMs(context)
        val lastWatermark = if (storedWatermark > 0L) {
            storedWatermark
        } else {
            (System.currentTimeMillis() - 10_000L).also {
                ChatNotificationHelper.updateLastNotifiedMs(context, it)
            }
        }
        chatsList.forEach { room ->
            val msgTimeMs = (room.lastMessageAt ?: room.updatedAt)?.toDate()?.time ?: 0L
            val viewingSameChat = AppForegroundState.isActivityVisible && room.id == activeChatId
            if (room.lastMessageSenderId.isNotBlank() &&
                room.lastMessageSenderId != myUid &&
                !viewingSameChat &&
                myUid !in room.mutedBy &&
                ChatNotificationHelper.shouldNotifyForChat(context, room.id, msgTimeMs, lastWatermark)
            ) {
                val syntheticMsg = ChatMessage(
                    id = "notif_${room.id}_$msgTimeMs",
                    chatId = room.id,
                    senderId = room.lastMessageSenderId,
                    senderName = room.memberNames[room.lastMessageSenderId] ?: room.displayTitleFor(myUid),
                    messageType = room.lastMessageType,
                    text = room.lastMessageText,
                    createdAt = room.lastMessageAt ?: room.updatedAt
                )
                ChatNotificationHelper.showMessageNotification(context, room, syntheticMsg, myUid)
            }
        }
    }

    // Incoming/Active Call Watcher
    val callsList = (callsState as? UiState.Success)?.data.orEmpty()
    val liveCall = callsList.firstOrNull {
        it.resolvedStatus() == CallStatus.RINGING || it.resolvedStatus() == CallStatus.ACTIVE
    }
    var lastRingingCallId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(liveCall?.id, liveCall?.callStatus, pendingAnswerCallId) {
        val currentLive = liveCall
        if (currentLive != null &&
            currentLive.resolvedStatus() == CallStatus.RINGING &&
            currentLive.calleeUid == viewModel.currentUserId
        ) {
            if (pendingAnswerCallId == currentLive.id) {
                IncomingCallAlertPlayer.stopRinging()
                ChatNotificationHelper.cancelCallNotification(context, currentLive.id)
                viewModel.updateCallStatus(currentLive.id, CallStatus.ACTIVE)
                onConsumeAnswerCallId()
            } else {
                lastRingingCallId = currentLive.id
                onWakeForIncomingCall(false)
                ChatNotificationHelper.showIncomingCallNotification(context, currentLive)
                IncomingCallAlertPlayer.startRinging(context, currentLive.id)
            }
        } else {
            lastRingingCallId?.let { oldId ->
                ChatNotificationHelper.cancelCallNotification(context, oldId)
                lastRingingCallId = null
            }
            IncomingCallAlertPlayer.stopRinging()
            if (pendingAnswerCallId != null && (currentLive == null || currentLive.id == pendingAnswerCallId)) {
                onConsumeAnswerCallId()
            }
        }
    }

    val performSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = {
                IncomingCallAlertPlayer.stopRinging()
                MessengerRealtimeService.stop(context)
                viewModel.updatePresence(false, currentProfile?.normalizedPhone)
            }
        )
    }

    StaSohanTheme(darkTheme = darkTheme) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { outerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(outerPadding)) {
                when (val pState = profileState) {
                    is UiState.Loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(pState.message, color = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.height(12.dp))
                                TextButton(onClick = performSignOut) { Text("Sign Out") }
                            }
                        }
                    }

                    is UiState.Success -> {
                        val profile = pState.data
                        when {
                            profile?.banned == true -> {
                                BannedAccountScreen(
                                    reason = profile.banReason,
                                    onSignOut = performSignOut
                                )
                            }

                            appConfig.maintenanceMode && !isAdminAccount -> {
                                MaintenanceScreen(
                                    message = appConfig.maintenanceMessage,
                                    onSignOut = performSignOut
                                )
                            }

                            profile == null || profile.normalizedPhone.isBlank() -> {
                                PhoneSetupScreen(
                                    isBusy = isBusy,
                                    bannerMessage = bannerMessage,
                                    allowNewRegistrations = appConfig.allowNewRegistrations,
                                    onSaveProfile = { name, phone, about, pin, hint ->
                                        viewModel.saveProfile(
                                            displayName = name,
                                            phone = phone,
                                            about = about,
                                            pinCode = pin,
                                            recoveryHint = hint
                                        )
                                    },
                                    onSignOut = performSignOut
                                )
                            }

                            profile.appPinHash.isNotBlank() && !isPinUnlocked -> {
                                PinLockScreen(
                                    profile = profile,
                                    bannerMessage = bannerMessage,
                                    onVerifyPin = { entered ->
                                        viewModel.unlockWithPin(entered, profile.appPinHash)
                                    },
                                    onResetPinAfterGoogleVerify = { newPin, newHint ->
                                        viewModel.updatePinLock(newPin, newHint)
                                        viewModel.bypassPinAfterGoogleVerify()
                                    },
                                    onSignOut = performSignOut
                                )
                            }

                            else -> {
                                MainMessengerNavHost(
                                    myProfile = profile,
                                    viewModel = viewModel,
                                    isOnline = isOnline,
                                    isAdminAccount = isAdminAccount,
                                    broadcastBanner = appConfig.broadcastBanner,
                                    chatsState = chatsState,
                                    contactsState = contactsState,
                                    statusesState = statusesState,
                                    callsState = callsState,
                                    lookupState = lookupState,
                                    isLookingUp = isLookingUp,
                                    isBusy = isBusy,
                                    pendingNotificationChatId = pendingNotificationChatId,
                                    onConsumeNotificationChatId = onConsumeNotificationChatId,
                                    onSignOut = performSignOut
                                )
                            }
                        }
                    }
                }

                if (liveCall != null && !isCurrentUserBanned && !(appConfig.maintenanceMode && !isAdminAccount)) {
                    val callPackets by viewModel.callPacketsForCall(liveCall.id).collectAsStateWithLifecycle()
                    ActiveCallScreen(
                        call = liveCall,
                        myUid = viewModel.currentUserId,
                        packets = callPackets,
                        onSendMediaPacket = { seq, kind, payloadBase64 ->
                            viewModel.sendCallMediaPacket(
                                callId = liveCall.id,
                                memberUids = liveCall.memberUids,
                                seq = seq,
                                kind = kind,
                                payloadBase64 = payloadBase64
                            )
                        },
                        onAnswer = { viewModel.updateCallStatus(liveCall.id, CallStatus.ACTIVE) },
                        onDecline = { viewModel.updateCallStatus(liveCall.id, CallStatus.DECLINED) },
                        onEnd = { duration ->
                            val finalStatus = if (liveCall.resolvedStatus() == CallStatus.RINGING) {
                                CallStatus.MISSED
                            } else {
                                CallStatus.ENDED
                            }
                            viewModel.updateCallStatus(liveCall.id, finalStatus, duration)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MainMessengerNavHost(
    myProfile: UserProfile,
    viewModel: MessengerViewModel,
    isOnline: Boolean,
    isAdminAccount: Boolean,
    broadcastBanner: String,
    chatsState: UiState<List<com.example.model.ChatRoom>>,
    contactsState: UiState<List<com.example.model.FriendContact>>,
    statusesState: UiState<List<com.example.model.UserStatus>>,
    callsState: UiState<List<com.example.model.CallRecord>>,
    lookupState: Result<com.example.model.PhoneDirectoryEntry?>?,
    isLookingUp: Boolean,
    isBusy: Boolean,
    pendingNotificationChatId: String?,
    onConsumeNotificationChatId: () -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val peerPresenceMap by viewModel.peerPresenceMapState.collectAsStateWithLifecycle()

    var permissionRefreshTick by remember { mutableIntStateOf(0) }
    var dismissedBgBanner by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { permissionRefreshTick += 1 }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefreshTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val notifReady = remember(permissionRefreshTick) { ChatNotificationHelper.hasNotificationPermission(context) }
    val fullScreenReady = remember(permissionRefreshTick) { ChatNotificationHelper.canUseFullScreenCalls(context) }
    val batteryReady = remember(permissionRefreshTick) { ChatNotificationHelper.isBatteryOptimizationIgnored(context) }

    LaunchedEffect(pendingNotificationChatId) {
        if (!pendingNotificationChatId.isNullOrBlank()) {
            navController.navigate("chat/$pendingNotificationChatId") {
                launchSingleTop = true
            }
            onConsumeNotificationChatId()
        }
    }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            LaunchedEffect(Unit) { viewModel.setActiveChat(null) }
            HomeMessengerScreen(
                myProfile = myProfile,
                chatsState = chatsState,
                contactsState = contactsState,
                statusesState = statusesState,
                callsState = callsState,
                isOnline = isOnline,
                broadcastBanner = broadcastBanner,
                lookupState = lookupState,
                isLookingUp = isLookingUp,
                onLookupPhone = { viewModel.lookupFriendByPhone(it) },
                onClearLookup = { viewModel.clearLookup() },
                onAddFriendAndChat = { entry, alias ->
                    viewModel.addFriendAndOpenChat(entry, alias, myProfile) { chatId ->
                        navController.navigate("chat/$chatId")
                    }
                },
                onOpenChat = { chatId -> navController.navigate("chat/$chatId") },
                onOpenChatWithFriend = { friend ->
                    viewModel.openChatWithFriend(myProfile, friend) { chatId ->
                        navController.navigate("chat/$chatId")
                    }
                },
                onCreateGroup = { title, selected ->
                    viewModel.createGroup(myProfile, title, selected) { chatId ->
                        navController.navigate("chat/$chatId")
                    }
                },
                onToggleChatSettings = { room, pin, mute, archive ->
                    viewModel.updateChatSettings(room, pinToggle = pin, muteToggle = mute, archiveToggle = archive)
                },
                onToggleBlockFriend = { friend -> viewModel.toggleBlockFriend(friend) },
                onOpenStatusCreator = { navController.navigate("status_creator") },
                onViewStatus = { status -> navController.navigate("status_viewer/${status.id}") },
                onStartCall = { calleeUid, calleeName, calleePhone, callType ->
                    viewModel.startCall(myProfile, calleeUid, calleeName, calleePhone, callType)
                },
                onOpenSettings = { navController.navigate("settings") },
                isAdminAccount = isAdminAccount,
                onOpenAdminPanel = {
                    if (isAdminAccount) navController.navigate("admin_panel")
                },
                peerPresenceMap = peerPresenceMap,
                backgroundAlertsBanner = {
                    if (!dismissedBgBanner && (!notifReady || !fullScreenReady || !batteryReady)) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Enable Background Call & Message Alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        !notifReady -> "Allow notifications so incoming calls & messages alert you when closed."
                                        !fullScreenReady -> "Allow Full-Screen Call Alerts so calls ring even when the screen is locked."
                                        else -> "Set Battery usage to Unrestricted so calls arrive reliably in background."
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            when {
                                                !notifReady && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                                                    permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                !fullScreenReady ->
                                                    ChatNotificationHelper.openFullScreenIntentSettings(context)
                                                else ->
                                                    ChatNotificationHelper.openBatteryOptimizationSettings(context)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("Allow Now")
                                    }
                                    TextButton(onClick = { dismissedBgBanner = true }) {
                                        Text("Later")
                                    }
                                }
                            }
                        }
                    }
                }
            )
        }

        composable(
            route = "chat/{chatId}",
            arguments = listOf(navArgument("chatId") { type = NavType.StringType })
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId").orEmpty()
            LaunchedEffect(chatId) { viewModel.setActiveChat(chatId) }

            val chats = (chatsState as? UiState.Success)?.data.orEmpty()
            val chatRoom = chats.firstOrNull { it.id == chatId }
            if (chatRoom == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Loading conversation...")
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { navController.popBackStack() }) { Text("Back") }
                    }
                }
            } else {
                val messagesState by viewModel.messagesForChat(chatId).collectAsStateWithLifecycle()
                val contactsList = (contactsState as? UiState.Success)?.data.orEmpty()
                val normalizedPeerPhone = remember(chatRoom.id, chatRoom.memberPhones, contactsList) {
                    if (chatRoom.groupChat) {
                        ""
                    } else {
                        val directPhone = PhoneUtils.normalizePhone(chatRoom.otherMemberPhone(myProfile.userId))
                        if (directPhone.isNotBlank()) {
                            directPhone
                        } else {
                            val otherUid = chatRoom.otherMemberUid(myProfile.userId)
                            val contact = otherUid?.let { uid -> contactsList.firstOrNull { it.friendUid == uid } }
                            contact?.normalizedPhone?.ifBlank { PhoneUtils.normalizePhone(contact.friendPhone) }.orEmpty()
                        }
                    }
                }
                val peerDirectoryEntry by viewModel.observePeerPresence(normalizedPeerPhone).collectAsStateWithLifecycle()
                ChatDetailScreen(
                    myProfile = myProfile,
                    chatRoom = chatRoom,
                    messagesState = messagesState,
                    peerDirectoryEntry = peerDirectoryEntry,
                    onBack = {
                        viewModel.setActiveChat(null)
                        navController.popBackStack()
                    },
                    onSendMessage = { type, text, base64, name, duration, reply ->
                        viewModel.sendMessage(
                            chatRoom = chatRoom,
                            senderName = myProfile.displayName,
                            messageType = type,
                            text = text,
                            mediaBase64 = base64,
                            mediaName = name,
                            mediaDurationSec = duration,
                            replyTo = reply
                        )
                    },
                    onTypingChanged = { typing -> viewModel.setTyping(chatRoom.id, typing) },
                    onMarkRead = { msgs -> viewModel.markChatRead(chatRoom.id, msgs) },
                    onToggleReaction = { msg, emoji -> viewModel.toggleReaction(chatRoom.id, msg, emoji) },
                    onToggleStar = { msg -> viewModel.toggleStar(chatRoom.id, msg) },
                    onDeleteForEveryone = { msg -> viewModel.deleteForEveryone(chatRoom.id, msg) },
                    onUpdateChatOptions = { hours, wallpaper ->
                        viewModel.updateChatSettings(
                            chatRoom = chatRoom,
                            disappearingHours = hours,
                            wallpaperTheme = wallpaper
                        )
                    },
                    onStartCall = { calleeUid, calleeName, calleePhone, callType ->
                        viewModel.startCall(myProfile, calleeUid, calleeName, calleePhone, callType)
                    }
                )
            }
        }

        composable("status_creator") {
            val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
            StatusCreatorScreen(
                contacts = contacts,
                isBusy = isBusy,
                onPostStatus = { payload ->
                    viewModel.postStatus(
                        myProfile = myProfile,
                        contacts = contacts,
                        statusType = payload.statusType,
                        caption = payload.caption,
                        fontStyle = payload.fontStyle,
                        textColorHex = payload.textColorHex,
                        stickers = payload.stickers,
                        musicTrackId = payload.musicTrackId,
                        musicTitle = payload.musicTitle,
                        mediaBase64 = payload.mediaBase64,
                        audioBase64 = payload.audioBase64,
                        mediaDurationSec = payload.mediaDurationSec,
                        chunksBase64 = payload.chunksBase64,
                        chunkKind = payload.chunkKind,
                        backgroundHex = payload.backgroundHex,
                        taggedFriends = payload.taggedFriends
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "status_viewer/{statusId}",
            arguments = listOf(navArgument("statusId") { type = NavType.StringType })
        ) { backStackEntry ->
            val statusId = backStackEntry.arguments?.getString("statusId").orEmpty()
            val statuses = (statusesState as? UiState.Success)?.data.orEmpty()
            val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
            val status = statuses.firstOrNull { it.id == statusId }
            if (status == null) {
                LaunchedEffect(Unit) { navController.popBackStack() }
            } else {
                val authorStories = remember(statuses, status.ownerUid) {
                    statuses.filter { it.ownerUid == status.ownerUid }
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                }
                val startIdx = remember(authorStories, statusId) {
                    authorStories.indexOfFirst { it.id == statusId }.coerceAtLeast(0)
                }
                StatusViewerScreen(
                    stories = authorStories.ifEmpty { listOf(status) },
                    initialIndex = startIdx,
                    myUid = myProfile.userId,
                    contacts = contacts,
                    onLoadStatusChunks = { id -> viewModel.loadStatusChunks(id) },
                    onViewed = { viewedStatus -> viewModel.markStatusViewed(viewedStatus) },
                    onReply = { targetStatus, text -> viewModel.replyToStatus(myProfile, targetStatus, text) },
                    onDelete = { targetId ->
                        viewModel.deleteOwnStatus(targetId)
                        navController.popBackStack()
                    },
                    onClose = { navController.popBackStack() }
                )
            }
        }

        composable("settings") {
            SettingsAndProfileScreen(
                myProfile = myProfile,
                isAdminAccount = isAdminAccount,
                onOpenAdminPanel = {
                    if (isAdminAccount) navController.navigate("admin_panel")
                },
                onBack = { navController.popBackStack() },
                onUpdateProfile = { name, phone, about ->
                    viewModel.saveProfile(
                        displayName = name,
                        phone = phone,
                        about = about,
                        pinCode = "",
                        recoveryHint = myProfile.recoveryHint,
                        existingPinHash = myProfile.appPinHash,
                        showLastSeen = myProfile.showLastSeen,
                        showReadReceipts = myProfile.showReadReceipts,
                        darkModeEnabled = myProfile.darkModeEnabled
                    )
                },
                onUpdateThemeAndPrivacy = { dark, lastSeen, receipts ->
                    viewModel.updateThemeAndPrivacy(dark, lastSeen, receipts, myProfile.normalizedPhone)
                },
                onUpdatePin = { newPin, hint ->
                    viewModel.updatePinLock(newPin, hint)
                },
                onSignOut = onSignOut
            )
        }

        composable("admin_panel") {
            if (!isAdminAccount) {
                LaunchedEffect(Unit) { navController.popBackStack() }
            } else {
                val adminUsers by viewModel.adminUsersFlow().collectAsStateWithLifecycle()
                val adminChats by viewModel.adminChatsFlow().collectAsStateWithLifecycle()
                val adminStatuses by viewModel.adminStatusesFlow().collectAsStateWithLifecycle()
                val adminCalls by viewModel.adminCallsFlow().collectAsStateWithLifecycle()
                val adminConfig by viewModel.appConfigState.collectAsStateWithLifecycle()

                AdminPanelScreen(
                    isAdminAccount = isAdminAccount,
                    usersState = adminUsers,
                    chatsState = adminChats,
                    statusesState = adminStatuses,
                    callsState = adminCalls,
                    appConfig = adminConfig,
                    onBack = { navController.popBackStack() },
                    onShowMessage = { viewModel.postBanner(it) },
                    onBanToggle = { u, ban, reason -> viewModel.adminSetUserBan(u, ban, reason) },
                    onBanOrUnbanAll = { targets, banAll, reason -> viewModel.adminBanOrUnbanAll(targets, banAll, reason) },
                    onSetAllOffline = { targets -> viewModel.adminSetAllOffline(targets) },
                    onTogglePresence = { u -> viewModel.adminToggleUserPresence(u) },
                    onResetPin = { u -> viewModel.adminResetUserPin(u) },
                    onRenameUser = { u, newName -> viewModel.adminRenameUser(u, newName) },
                    onDeleteUser = { u -> viewModel.adminDeleteUser(u) },
                    observeChatMessages = { chatId -> viewModel.adminMessagesForChat(chatId) },
                    onDeleteChatMessage = { chatId, msgId -> viewModel.adminDeleteChatMessage(chatId, msgId) },
                    onDeleteChatRoom = { chatId -> viewModel.adminDeleteChatRoom(chatId) },
                    onDeleteStatus = { statusId -> viewModel.adminDeleteStatus(statusId) },
                    onForceEndCall = { callId -> viewModel.adminForceEndCall(callId) },
                    onDeleteCall = { callId -> viewModel.adminDeleteCall(callId) },
                    onSaveGlobalConfig = { banner, maint, msg, reg ->
                        viewModel.adminSaveGlobalConfig(banner, maint, msg, reg)
                    }
                )
            }
        }
    }
}

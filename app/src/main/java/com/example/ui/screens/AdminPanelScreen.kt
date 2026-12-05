package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AppConfig
import com.example.model.CallRecord
import com.example.model.CallStatus
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.PhoneDirectoryEntry
import com.example.model.PresenceFormatter
import com.example.model.UserProfile
import com.example.model.UserStatus
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.OnlineGreen
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    isAdminAccount: Boolean,
    usersState: UiState<List<UserProfile>>,
    chatsState: UiState<List<ChatRoom>>,
    statusesState: UiState<List<UserStatus>>,
    callsState: UiState<List<CallRecord>>,
    appConfig: AppConfig,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBanToggle: (UserProfile, Boolean, String) -> Unit,
    onBanOrUnbanAll: (List<UserProfile>, Boolean, String) -> Unit,
    onSetAllOffline: (List<UserProfile>) -> Unit,
    onTogglePresence: (UserProfile) -> Unit,
    onResetPin: (UserProfile) -> Unit,
    onRenameUser: (UserProfile, String) -> Unit,
    onDeleteUser: (UserProfile) -> Unit,
    observeChatMessages: (String) -> StateFlow<UiState<List<ChatMessage>>>,
    onDeleteChatMessage: (String, String) -> Unit,
    onDeleteChatRoom: (String) -> Unit,
    onDeleteStatus: (String) -> Unit,
    onForceEndCall: (String) -> Unit,
    onDeleteCall: (String) -> Unit,
    onSaveGlobalConfig: (String, Boolean, String, Boolean) -> Unit
) {
    if (!isAdminAccount) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var userFilter by remember { mutableStateOf("ALL") }
    var inspectingChatId by remember { mutableStateOf<String?>(null) }

    var banTarget by remember { mutableStateOf<UserProfile?>(null) }
    var banReasonInput by remember { mutableStateOf("Blocked by Admin") }
    var renameTarget by remember { mutableStateOf<UserProfile?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteUserTarget by remember { mutableStateOf<UserProfile?>(null) }
    var bulkBanDialog by remember { mutableStateOf<Boolean?>(null) } // true=ban all, false=unban all
    var bulkBanReason by remember { mutableStateOf("Global lock by Admin") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val statuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val calls = (callsState as? UiState.Success)?.data.orEmpty()

    val isEffectivelyOnline: (UserProfile) -> Boolean = { u ->
        !u.banned && PresenceFormatter.format(
            entry = PhoneDirectoryEntry(
                onlineStatus = u.onlineStatus,
                showLastSeen = true,
                lastSeenAt = u.lastSeenAt,
                updatedAt = u.updatedAt
            ),
            fallbackLabel = "Offline",
            nowMs = nowMs
        ).isOnline
    }
    val onlineCount = users.count { isEffectivelyOnline(it) }
    val bannedCount = users.count { it.banned }
    val offlineCount = (users.size - onlineCount - bannedCount).coerceAtLeast(0)

    val activeAdminEmail = Firebase.auth.currentUser?.email ?: "sohansta918@gmail.com"
    val copyAdminToken: () -> Unit = {
        scope.launch {
            try {
                val tokenResult = Firebase.auth.currentUser?.getIdToken(true)?.await()
                val token = tokenResult?.token.orEmpty()
                if (token.isNotBlank()) {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Admin Session Token", token))
                    onShowMessage("Web HTML Admin Token copied! Paste it in admin-panel.html")
                } else {
                    onShowMessage("Could not get token")
                }
            } catch (e: Exception) {
                onShowMessage(e.localizedMessage ?: "Token error")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Master Admin Panel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$activeAdminEmail • Users: ${users.size} • Online: $onlineCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = copyAdminToken,
                        modifier = Modifier.testTag("admin_copy_token_button")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = "Copy Web HTML Admin Token")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "HTML Web Admin Token",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Copy token to unlock admin-panel.html on phone or PC",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = copyAdminToken,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Token")
                    }
                }
            }

            // Summary Stats Strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { AdminStatChip("Total Users", users.size.toString(), MaterialTheme.colorScheme.primary) }
                item { AdminStatChip("Online", onlineCount.toString(), OnlineGreen) }
                item { AdminStatChip("Offline", offlineCount.toString(), Color.Gray) }
                item { AdminStatChip("Banned", bannedCount.toString(), CallDeclineRed) }
                item { AdminStatChip("Chats", chats.size.toString(), MaterialTheme.colorScheme.tertiary) }
                item { AdminStatChip("Calls", calls.size.toString(), MaterialTheme.colorScheme.secondary) }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Users") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("System") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Chats") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Calls/Status") })
            }

            when (selectedTab) {
                0 -> {
                    when (usersState) {
                        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        is UiState.Error -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            Text(usersState.message, color = MaterialTheme.colorScheme.error)
                        }
                        is UiState.Success -> {
                            val filtered = users.filter { u ->
                                val matchesFilter = when (userFilter) {
                                    "ONLINE" -> isEffectivelyOnline(u)
                                    "OFFLINE" -> !isEffectivelyOnline(u) && !u.banned
                                    "BANNED" -> u.banned
                                    else -> true
                                }
                                val q = searchQuery.trim()
                                val matchesQuery = q.isEmpty() ||
                                    u.displayName.contains(q, ignoreCase = true) ||
                                    u.phoneNumber.contains(q, ignoreCase = true) ||
                                    u.userId.contains(q, ignoreCase = true)
                                matchesFilter && matchesQuery
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Search user by name, phone or UID...") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("admin_user_search")
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val filters = listOf("ALL" to "All", "ONLINE" to "Online", "OFFLINE" to "Offline", "BANNED" to "Banned")
                                        items(filters) { (key, label) ->
                                            FilterChip(
                                                selected = userFilter == key,
                                                onClick = { userFilter = key },
                                                label = { Text(label) }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { bulkBanDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed),
                                            modifier = Modifier.weight(1f).testTag("admin_ban_all_button")
                                        ) {
                                            Text("Ban All", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { bulkBanDialog = false },
                                            modifier = Modifier.weight(1f).testTag("admin_unban_all_button")
                                        ) {
                                            Text("Unban All", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { onSetAllOffline(users) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("All Offline", maxLines = 1)
                                        }
                                    }
                                }

                                items(filtered, key = { it.userId }) { u ->
                                    val userPresence = PresenceFormatter.format(
                                        entry = PhoneDirectoryEntry(
                                            onlineStatus = u.onlineStatus && !u.banned,
                                            showLastSeen = true,
                                            lastSeenAt = u.lastSeenAt,
                                            updatedAt = u.updatedAt
                                        ),
                                        fallbackLabel = "Offline",
                                        nowMs = nowMs
                                    )
                                    Card(
                                        modifier = Modifier.fillMaxWidth().testTag("admin_user_card_${u.userId}"),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                InitialsAvatar(
                                                    name = u.displayName,
                                                    showOnlineBadge = !u.banned && userPresence.isOnline
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(u.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                    Text(u.phoneNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                                    Text(
                                                        u.userId,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Surface(
                                                        color = when {
                                                            u.banned -> CallDeclineRed.copy(alpha = 0.16f)
                                                            userPresence.isOnline -> OnlineGreen.copy(alpha = 0.16f)
                                                            else -> Color.Gray.copy(alpha = 0.16f)
                                                        },
                                                        shape = CircleShape
                                                    ) {
                                                        Text(
                                                            text = when {
                                                                u.banned -> "BANNED"
                                                                userPresence.isOnline -> "ONLINE"
                                                                else -> "OFFLINE"
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = when {
                                                                u.banned -> CallDeclineRed
                                                                userPresence.isOnline -> OnlineGreen
                                                                else -> Color.Gray
                                                            },
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    if (!u.banned && !userPresence.isOnline && userPresence.label.isNotBlank()) {
                                                        Spacer(Modifier.height(3.dp))
                                                        Text(
                                                            text = userPresence.label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                            if (u.banned && u.banReason.isNotBlank()) {
                                                Text(
                                                    text = "Ban reason: ${u.banReason}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = CallDeclineRed
                                                )
                                            }
                                            HorizontalDivider()
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                item {
                                                    Button(
                                                        onClick = {
                                                            if (u.banned) {
                                                                onBanToggle(u, false, "")
                                                            } else {
                                                                banReasonInput = "Blocked by Admin"
                                                                banTarget = u
                                                            }
                                                        },
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = if (u.banned) OnlineGreen else CallDeclineRed
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(
                                                            if (u.banned) Icons.Default.CheckCircle else Icons.Default.Block,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(if (u.banned) "Unban" else "Ban")
                                                    }
                                                }
                                                item {
                                                    OutlinedButton(
                                                        onClick = { onTogglePresence(u) },
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(if (u.onlineStatus) "Set Offline" else "Set Online")
                                                    }
                                                }
                                                item {
                                                    OutlinedButton(
                                                        onClick = {
                                                            renameInput = u.displayName
                                                            renameTarget = u
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Rename")
                                                    }
                                                }
                                                if (u.appPinHash.isNotBlank()) {
                                                    item {
                                                        OutlinedButton(
                                                            onClick = { onResetPin(u) },
                                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                        ) {
                                                            Icon(Icons.Default.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Reset PIN")
                                                        }
                                                    }
                                                }
                                                item {
                                                    OutlinedButton(
                                                        onClick = { deleteUserTarget = u },
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CallDeclineRed),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Delete")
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

                1 -> {
                    var bannerText by remember(appConfig.broadcastBanner) { mutableStateOf(appConfig.broadcastBanner) }
                    var maintMode by remember(appConfig.maintenanceMode) { mutableStateOf(appConfig.maintenanceMode) }
                    var maintMsg by remember(appConfig.maintenanceMessage) { mutableStateOf(appConfig.maintenanceMessage) }
                    var allowReg by remember(appConfig.allowNewRegistrations) { mutableStateOf(appConfig.allowNewRegistrations) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Global Broadcast Notice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Shows live at the top of every user's home screen.", style = MaterialTheme.typography.bodySmall)
                                    OutlinedTextField(
                                        value = bannerText,
                                        onValueChange = { bannerText = it.take(400) },
                                        label = { Text("Announcement Text") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { onSaveGlobalConfig(bannerText, maintMode, maintMsg, allowReg) }) {
                                            Text("Publish Live")
                                        }
                                        OutlinedButton(onClick = {
                                            bannerText = ""
                                            onSaveGlobalConfig("", maintMode, maintMsg, allowReg)
                                        }) {
                                            Text("Clear")
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("App Access & Maintenance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Maintenance Mode", style = MaterialTheme.typography.bodyLarge)
                                            Text("Locks non-admin users out of the app", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Switch(checked = maintMode, onCheckedChange = {
                                            maintMode = it
                                            onSaveGlobalConfig(bannerText, maintMode, maintMsg, allowReg)
                                        })
                                    }
                                    OutlinedTextField(
                                        value = maintMsg,
                                        onValueChange = { maintMsg = it.take(400) },
                                        label = { Text("Maintenance Message") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Allow New Registrations", style = MaterialTheme.typography.bodyLarge)
                                            Text("Turn off to pause new phone signups", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Switch(checked = allowReg, onCheckedChange = {
                                            allowReg = it
                                            onSaveGlobalConfig(bannerText, maintMode, maintMsg, allowReg)
                                        })
                                    }
                                    Button(
                                        onClick = { onSaveGlobalConfig(bannerText, maintMode, maintMsg, allowReg) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Save All System Settings")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val activeInspectRoom = inspectingChatId?.let { id -> chats.firstOrNull { it.id == id } }
                    if (activeInspectRoom != null) {
                        val inspectMessages by observeChatMessages(activeInspectRoom.id).collectAsStateWithLifecycle()
                        AdminChatInspector(
                            room = activeInspectRoom,
                            messagesState = inspectMessages,
                            onClose = { inspectingChatId = null },
                            onDeleteMessage = { msgId -> onDeleteChatMessage(activeInspectRoom.id, msgId) },
                            onDeleteRoom = { onDeleteChatRoom(activeInspectRoom.id) }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (chats.isEmpty()) {
                                item { Text("No chats yet.", modifier = Modifier.padding(16.dp)) }
                            } else {
                                item {
                                    Text(
                                        text = "Tap any chat to read messages, listen to voice notes & delete messages",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                items(chats, key = { it.id }) { room ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { inspectingChatId = room.id }
                                            .testTag("admin_chat_card_${room.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (room.groupChat) "[Group] ${room.title}" else room.memberNames.values.joinToString(" • "),
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                Text(
                                                    text = room.lastMessageText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text("${room.memberUids.size} members • Tap to open", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(onClick = { onDeleteChatRoom(room.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete Chat", tint = CallDeclineRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item { Text("Statuses (${statuses.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                        items(statuses, key = { it.id }) { st ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${st.ownerName} (${st.ownerPhone}) • ${st.resolvedType().name}", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            st.caption.ifBlank { "${st.resolvedType().name} Story" },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        val extras = buildList {
                                            add("${st.viewerUids.size} views")
                                            if (st.musicTitle.isNotBlank()) add("🎵 ${st.musicTitle}")
                                            if (st.taggedNames.isNotEmpty()) add("Tags: ${st.taggedNames.values.joinToString()}")
                                        }.joinToString(" • ")
                                        Text(extras, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onDeleteStatus(st.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Status", tint = CallDeclineRed)
                                    }
                                }
                            }
                        }
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text("Call Logs (${calls.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        items(calls, key = { it.id }) { call ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${call.callerName} → ${call.calleeName}", style = MaterialTheme.typography.titleSmall)
                                        Text("${call.callType} • ${call.callStatus} • ${call.durationSec}s", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (call.resolvedStatus() == CallStatus.RINGING || call.resolvedStatus() == CallStatus.ACTIVE) {
                                        TextButton(onClick = { onForceEndCall(call.id) }) { Text("End") }
                                    }
                                    IconButton(onClick = { onDeleteCall(call.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Call", tint = CallDeclineRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (banTarget != null) {
        val target = banTarget!!
        AlertDialog(
            onDismissRequest = { banTarget = null },
            title = { Text("Ban ${target.displayName}") },
            text = {
                OutlinedTextField(
                    value = banReasonInput,
                    onValueChange = { banReasonInput = it.take(200) },
                    label = { Text("Ban Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onBanToggle(target, true, banReasonInput)
                        banTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed)
                ) { Text("Ban User") }
            },
            dismissButton = { TextButton(onClick = { banTarget = null }) { Text("Cancel") } }
        )
    }

    if (renameTarget != null) {
        val target = renameTarget!!
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename User") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it.take(50) },
                    label = { Text("New Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameUser(target, renameInput)
                        renameTarget = null
                    },
                    enabled = renameInput.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    if (deleteUserTarget != null) {
        val target = deleteUserTarget!!
        AlertDialog(
            onDismissRequest = { deleteUserTarget = null },
            title = { Text("Delete ${target.displayName}?") },
            text = { Text("This permanently deletes their profile and phone directory entry.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteUser(target)
                        deleteUserTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteUserTarget = null }) { Text("Cancel") } }
        )
    }

    if (bulkBanDialog != null) {
        val banAll = bulkBanDialog!!
        AlertDialog(
            onDismissRequest = { bulkBanDialog = null },
            title = { Text(if (banAll) "Ban All Users?" else "Unban All Users?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (banAll) "All non-admin users will be banned immediately."
                        else "All currently banned users will regain access."
                    )
                    if (banAll) {
                        OutlinedTextField(
                            value = bulkBanReason,
                            onValueChange = { bulkBanReason = it.take(200) },
                            label = { Text("Reason") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onBanOrUnbanAll(users, banAll, bulkBanReason)
                        bulkBanDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (banAll) CallDeclineRed else MaterialTheme.colorScheme.primary
                    )
                ) { Text(if (banAll) "Ban All" else "Unban All") }
            },
            dismissButton = { TextButton(onClick = { bulkBanDialog = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminStatChip(label: String, value: String, accent: Color) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.14f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}

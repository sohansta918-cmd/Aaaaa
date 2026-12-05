package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CallRecord
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.ChatRoom
import com.example.model.FriendContact
import com.example.model.PhoneDirectoryEntry
import com.example.model.PhoneUtils
import com.example.model.PresenceFormatter
import com.example.model.StatusMediaType
import com.example.model.UserProfile
import com.example.model.UserStatus
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.OnlineGreen
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeMessengerScreen(
    myProfile: UserProfile,
    chatsState: UiState<List<ChatRoom>>,
    contactsState: UiState<List<FriendContact>>,
    statusesState: UiState<List<UserStatus>>,
    callsState: UiState<List<CallRecord>>,
    isOnline: Boolean,
    broadcastBanner: String = "",
    lookupState: Result<PhoneDirectoryEntry?>?,
    isLookingUp: Boolean,
    onLookupPhone: (String) -> Unit,
    onClearLookup: () -> Unit,
    onAddFriendAndChat: (PhoneDirectoryEntry, String?) -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenChatWithFriend: (FriendContact) -> Unit,
    onCreateGroup: (String, List<FriendContact>) -> Unit,
    onToggleChatSettings: (ChatRoom, Boolean, Boolean, Boolean) -> Unit,
    onToggleBlockFriend: (FriendContact) -> Unit,
    onOpenStatusCreator: () -> Unit,
    onViewStatus: (UserStatus) -> Unit,
    onStartCall: (String, String, String, CallType) -> Unit,
    onOpenSettings: () -> Unit,
    isAdminAccount: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    peerPresenceMap: Map<String, PhoneDirectoryEntry> = emptyMap(),
    backgroundAlertsBanner: @Composable () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var dismissedBannerText by remember { mutableStateOf<String?>(null) }

    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var chatMenuTarget by remember { mutableStateOf<ChatRoom?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val statuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val calls = (callsState as? UiState.Success)?.data.orEmpty()

    val tabs = listOf(
        Triple(stringResource(R.string.tab_chats), Icons.AutoMirrored.Filled.Chat, Icons.Outlined.Chat),
        Triple(stringResource(R.string.tab_updates), Icons.Default.DonutLarge, Icons.Outlined.DonutLarge),
        Triple(stringResource(R.string.tab_calls), Icons.Default.Call, Icons.Outlined.Call),
        Triple(stringResource(R.string.tab_contacts), Icons.Default.Contacts, Icons.Outlined.Contacts)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        if (searchOpen) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search chats, friends, numbers...") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_search_input")
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.app_logo),
                                    contentDescription = stringResource(id = R.string.app_name),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                )
                                Column {
                                    Text(
                                        text = stringResource(id = R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (isOnline) OnlineGreen else Color.Gray)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (isOnline) "Online • ${myProfile.phoneNumber}" else "Offline • Queued sync",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (searchOpen) {
                                    searchQuery = ""
                                    searchOpen = false
                                } else {
                                    searchOpen = true
                                }
                            },
                            modifier = Modifier.testTag("home_search_toggle")
                        ) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "Search"
                            )
                        }
                        IconButton(
                            onClick = { showAddFriendDialog = true },
                            modifier = Modifier.testTag("home_add_friend_top_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = "Add Friend")
                        }
                        if (isAdminAccount) {
                            IconButton(
                                onClick = onOpenAdminPanel,
                                modifier = Modifier.testTag("home_admin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = "Master Admin Panel",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEachIndexed { idx, (label, activeIcon, inactiveIcon) ->
                            val badgeCount = when (idx) {
                                0 -> chats.count { it.lastMessageSenderId.isNotBlank() && it.lastMessageSenderId != myProfile.userId }
                                2 -> calls.count { it.calleeUid == myProfile.userId && it.resolvedStatus() == CallStatus.MISSED }
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {
                                    if (badgeCount > 0 && idx == 0) {
                                        BadgedBox(badge = { Badge { Text(badgeCount.toString()) } }) {
                                            Icon(
                                                imageVector = if (selectedTab == idx) activeIcon else inactiveIcon,
                                                contentDescription = label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selectedTab == idx) activeIcon else inactiveIcon,
                                            contentDescription = label
                                        )
                                    }
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_tab_$idx")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    if (selectedTab == 0) {
                        SmallFloatingActionButton(
                            onClick = { showCreateGroupDialog = true },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.testTag("fab_new_group")
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = "New Group")
                        }
                    }
                    FloatingActionButton(
                        onClick = {
                            when (selectedTab) {
                                1 -> onOpenStatusCreator()
                                else -> showAddFriendDialog = true
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("fab_primary_action")
                    ) {
                        Icon(
                            imageVector = when (selectedTab) {
                                1 -> Icons.Default.CameraAlt
                                2 -> Icons.Default.Call
                                else -> Icons.Default.PersonAdd
                            },
                            contentDescription = "Primary Action",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        tabs.forEachIndexed { idx, (label, activeIcon, inactiveIcon) ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == idx) activeIcon else inactiveIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (broadcastBanner.isNotBlank() && dismissedBannerText != broadcastBanner) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_broadcast_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = "Admin Notice",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = broadcastBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { dismissedBannerText = broadcastBanner },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss Notice",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    backgroundAlertsBanner()

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (selectedTab) {
                        0 -> ChatsTabContent(
                            myUid = myProfile.userId,
                            chatsState = chatsState,
                            contacts = contacts,
                            peerPresenceMap = peerPresenceMap,
                            nowMs = nowMs,
                            searchQuery = searchQuery,
                            showArchived = showArchived,
                            onToggleArchivedView = { showArchived = !showArchived },
                            onOpenChat = onOpenChat,
                            onLongPressChat = { chatMenuTarget = it },
                            onAddFriend = { showAddFriendDialog = true }
                        )

                        1 -> UpdatesTabContent(
                            myProfile = myProfile,
                            statusesState = statusesState,
                            onCreateStatus = onOpenStatusCreator,
                            onViewStatus = onViewStatus
                        )

                        2 -> CallsTabContent(
                            myUid = myProfile.userId,
                            callsState = callsState,
                            onRedial = { record ->
                                val targetUid = if (record.callerUid == myProfile.userId) record.calleeUid else record.callerUid
                                val targetName = if (record.callerUid == myProfile.userId) record.calleeName else record.callerName
                                val targetPhone = if (record.callerUid == myProfile.userId) record.calleePhone else record.callerPhone
                                onStartCall(targetUid, targetName, targetPhone, record.resolvedType())
                            }
                        )

                        3 -> ContactsTabContent(
                            contactsState = contactsState,
                            peerPresenceMap = peerPresenceMap,
                            nowMs = nowMs,
                            searchQuery = searchQuery,
                            onAddFriend = { showAddFriendDialog = true },
                            onOpenChatWithFriend = onOpenChatWithFriend,
                            onCallFriend = { friend, type ->
                                onStartCall(friend.friendUid, friend.friendName, friend.friendPhone, type)
                            },
                            onToggleBlock = onToggleBlockFriend
                        )
                    }
                }
                }
            }
        }
    }

    if (chatMenuTarget != null) {
        val target = chatMenuTarget!!
        val isPinned = myProfile.userId in target.pinnedBy
        val isMuted = myProfile.userId in target.mutedBy
        val isArchived = myProfile.userId in target.archivedBy
        AlertDialog(
            onDismissRequest = { chatMenuTarget = null },
            title = { Text(target.displayTitleFor(myProfile.userId)) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            onToggleChatSettings(target, true, false, false)
                            chatMenuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PushPin, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isPinned) "Unpin chat" else "Pin chat", modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            onToggleChatSettings(target, false, true, false)
                            chatMenuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.NotificationsOff, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isMuted) "Unmute notifications" else "Mute notifications", modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            onToggleChatSettings(target, false, false, true)
                            chatMenuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isArchived) "Unarchive chat" else "Archive chat", modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { chatMenuTarget = null }) { Text("Close") }
            }
        )
    }

    if (showAddFriendDialog) {
        AddFriendByPhoneDialog(
            lookupState = lookupState,
            isLookingUp = isLookingUp,
            onSearch = onLookupPhone,
            onAddAndChat = { entry, alias ->
                onAddFriendAndChat(entry, alias)
                showAddFriendDialog = false
            },
            onDismiss = {
                onClearLookup()
                showAddFriendDialog = false
            }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            contacts = contacts.filter { !it.blocked },
            onCreate = { title, selected ->
                onCreateGroup(title, selected)
                showCreateGroupDialog = false
            },
            onDismiss = { showCreateGroupDialog = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatsTabContent(
    myUid: String,
    chatsState: UiState<List<ChatRoom>>,
    contacts: List<FriendContact>,
    peerPresenceMap: Map<String, PhoneDirectoryEntry>,
    nowMs: Long,
    searchQuery: String,
    showArchived: Boolean,
    onToggleArchivedView: () -> Unit,
    onOpenChat: (String) -> Unit,
    onLongPressChat: (ChatRoom) -> Unit,
    onAddFriend: () -> Unit
) {
    val contactsByUid = remember(contacts) { contacts.associateBy { it.friendUid } }
    when (chatsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(chatsState.message, color = MaterialTheme.colorScheme.error)
        }

        is UiState.Success -> {
            val allChats = chatsState.data
            val archivedCount = allChats.count { myUid in it.archivedBy }
            val filtered = allChats.filter { room ->
                val archived = myUid in room.archivedBy
                (if (showArchived) archived else !archived) &&
                    (searchQuery.isBlank() ||
                        room.displayTitleFor(myUid).contains(searchQuery, ignoreCase = true) ||
                        room.lastMessageText.contains(searchQuery, ignoreCase = true))
            }

            if (allChats.isEmpty()) {
                EmptyMessengerState(
                    title = "No chats yet",
                    subtitle = "Add your friend using their phone number to start messaging, sending photos, videos, voice notes & calls.",
                    actionLabel = stringResource(R.string.add_friend_by_phone),
                    onAction = onAddFriend
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    if (archivedCount > 0 || showArchived) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleArchivedView() }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    text = if (showArchived) "Back to Active Chats" else "Archived ($archivedCount)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            HorizontalDivider()
                        }
                    }

                    items(filtered, key = { it.id }) { room ->
                        val title = room.displayTitleFor(myUid)
                        val isPinned = myUid in room.pinnedBy
                        val isMuted = myUid in room.mutedBy
                        val timeText = formatShortTime(room.lastMessageAt?.toDate()?.time)
                        val isTyping = room.typingUid.isNotBlank() && room.typingUid != myUid
                        val otherUid = room.otherMemberUid(myUid)
                        val fallbackPhone = otherUid?.let { uid ->
                            contactsByUid[uid]?.let { it.normalizedPhone.ifBlank { it.friendPhone } }
                        }.orEmpty()
                        val rawPeerPhone = room.otherMemberPhone(myUid).ifBlank { fallbackPhone }
                        val peerKey = if (room.groupChat) "" else PhoneUtils.normalizePhone(rawPeerPhone)
                        val peerEntry = if (peerKey.isNotBlank()) peerPresenceMap[peerKey] else null
                        val peerPresence = PresenceFormatter.format(peerEntry, fallbackLabel = "", nowMs = nowMs)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenChat(room.id) },
                                    onLongClick = { onLongPressChat(room) }
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("chat_item_${room.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InitialsAvatar(
                                name = title,
                                isGroup = room.groupChat,
                                showOnlineBadge = !room.groupChat && peerPresence.isOnline
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = timeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!room.groupChat && peerPresence.label.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (peerPresence.isOnline) OnlineGreen else Color.Gray)
                                        )
                                        Text(
                                            text = peerPresence.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (peerPresence.isOnline) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (peerPresence.isOnline) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isTyping) "typing..." else room.lastMessageText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isTyping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isMuted) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            Icons.Default.NotificationsOff,
                                            contentDescription = "Muted",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isPinned) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            Icons.Default.PushPin,
                                            contentDescription = "Pinned",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 78.dp), thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdatesTabContent(
    myProfile: UserProfile,
    statusesState: UiState<List<UserStatus>>,
    onCreateStatus: () -> Unit,
    onViewStatus: (UserStatus) -> Unit
) {
    when (statusesState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(statusesState.message) }
        is UiState.Success -> {
            val statuses = statusesState.data
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        onClick = onCreateStatus,
                        modifier = Modifier.fillMaxWidth().testTag("my_status_card"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                InitialsAvatar(name = myProfile.displayName)
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("My Status", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Tap to add Photo, Video, Music, Text & @Tags (24h)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (statuses.isEmpty()) {
                    item {
                        Text(
                            text = "No recent updates from your contacts yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                } else {
                    items(statuses, key = { it.id }) { status ->
                        val viewed = myProfile.userId in status.viewerUids
                        val taggedMe = myProfile.userId in status.taggedUids
                        val typeLabel = when (status.resolvedType()) {
                            StatusMediaType.VIDEO -> "🎥 Video"
                            StatusMediaType.PHOTO -> "🖼️ Photo"
                            StatusMediaType.AUDIO -> "🎵 Audio"
                            StatusMediaType.TEXT -> "Aa Story"
                        }
                        val previewSummary = buildList {
                            if (status.caption.isNotBlank()) add(status.caption) else add(typeLabel)
                            if (status.musicTitle.isNotBlank()) add("🎵 ${status.musicTitle}")
                            if (status.taggedNames.isNotEmpty()) {
                                val tags = status.taggedNames.values.take(2).joinToString(", ") { "@$it" }
                                add(tags)
                            }
                        }.joinToString(" • ")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onViewStatus(status) }
                                .padding(vertical = 8.dp)
                                .testTag("status_item_${status.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(
                                        2.5.dp,
                                        if (viewed) MaterialTheme.colorScheme.outline else OnlineGreen,
                                        CircleShape
                                    )
                                    .padding(3.dp)
                            ) {
                                InitialsAvatar(name = status.ownerName)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(status.ownerName, style = MaterialTheme.typography.titleMedium)
                                    if (taggedMe) {
                                        Surface(
                                            color = OnlineGreen.copy(alpha = 0.18f),
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = "Tagged You",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = OnlineGreen,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "$previewSummary • ${formatShortTime(status.createdAt?.toDate()?.time)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${status.viewerUids.size} views",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallsTabContent(
    myUid: String,
    callsState: UiState<List<CallRecord>>,
    onRedial: (CallRecord) -> Unit
) {
    when (callsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(callsState.message) }
        is UiState.Success -> {
            val calls = callsState.data
            if (calls.isEmpty()) {
                EmptyMessengerState(
                    title = "No calls yet",
                    subtitle = "Open any friend's chat or contacts tab to start an audio or video call.",
                    actionLabel = null,
                    onAction = {}
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(calls, key = { it.id }) { call ->
                        val outgoing = call.callerUid == myUid
                        val otherName = if (outgoing) call.calleeName else call.callerName
                        val missed = !outgoing && (call.resolvedStatus() == CallStatus.MISSED || call.resolvedStatus() == CallStatus.DECLINED)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRedial(call) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InitialsAvatar(name = otherName)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = otherName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (missed) CallDeclineRed else MaterialTheme.colorScheme.onSurface
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (outgoing) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived,
                                        contentDescription = null,
                                        tint = if (missed) CallDeclineRed else OnlineGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${call.callStatus.lowercase().replaceFirstChar { it.uppercase() }} • ${formatShortTime(call.createdAt?.toDate()?.time)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onRedial(call) }) {
                                Icon(
                                    imageVector = if (call.resolvedType() == CallType.VIDEO) Icons.Default.Videocam else Icons.Default.Call,
                                    contentDescription = "Redial",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactsTabContent(
    contactsState: UiState<List<FriendContact>>,
    peerPresenceMap: Map<String, PhoneDirectoryEntry>,
    nowMs: Long,
    searchQuery: String,
    onAddFriend: () -> Unit,
    onOpenChatWithFriend: (FriendContact) -> Unit,
    onCallFriend: (FriendContact, CallType) -> Unit,
    onToggleBlock: (FriendContact) -> Unit
) {
    when (contactsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(contactsState.message) }
        is UiState.Success -> {
            val contacts = contactsState.data.filter {
                searchQuery.isBlank() ||
                    it.friendName.contains(searchQuery, ignoreCase = true) ||
                    it.friendPhone.contains(searchQuery, ignoreCase = true)
            }
            if (contacts.isEmpty()) {
                EmptyMessengerState(
                    title = "No friends added yet",
                    subtitle = "Tap below to search a friend by their phone number and start chatting.",
                    actionLabel = stringResource(R.string.add_friend_by_phone),
                    onAction = onAddFriend
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(contacts, key = { it.friendUid }) { friend ->
                        val normKey = friend.normalizedPhone.ifBlank { PhoneUtils.normalizePhone(friend.friendPhone) }
                        val peerPresence = PresenceFormatter.format(
                            entry = peerPresenceMap[normKey],
                            fallbackLabel = "Offline",
                            nowMs = nowMs
                        )
                        Card(
                            onClick = { onOpenChatWithFriend(friend) },
                            modifier = Modifier.fillMaxWidth().testTag("contact_card_${friend.friendUid}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                InitialsAvatar(
                                    name = friend.friendName,
                                    showOnlineBadge = peerPresence.isOnline
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(friend.friendName, style = MaterialTheme.typography.titleMedium)
                                    Text(friend.friendPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (peerPresence.isOnline) OnlineGreen else Color.Gray)
                                        )
                                        Text(
                                            text = peerPresence.label.ifBlank { friend.friendAbout },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (peerPresence.isOnline) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (peerPresence.isOnline) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { onCallFriend(friend, CallType.AUDIO) }) {
                                    Icon(Icons.Default.Call, contentDescription = "Audio Call", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onCallFriend(friend, CallType.VIDEO) }) {
                                    Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onToggleBlock(friend) }) {
                                    Icon(
                                        Icons.Default.Block,
                                        contentDescription = if (friend.blocked) "Unblock" else "Block",
                                        tint = if (friend.blocked) CallDeclineRed else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddFriendByPhoneDialog(
    lookupState: Result<PhoneDirectoryEntry?>?,
    isLookingUp: Boolean,
    onSearch: (String) -> Unit,
    onAddAndChat: (PhoneDirectoryEntry, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var phoneInput by remember { mutableStateOf("") }
    var aliasInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Friend by Number") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your friend's registered mobile number (e.g. 017XXXXXXXX or +880...).",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it.take(20) },
                    label = { Text("Friend's Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_friend_phone_input")
                )
                Button(
                    onClick = { onSearch(phoneInput) },
                    enabled = !isLookingUp && phoneInput.filter { it.isDigit() }.length >= 6,
                    modifier = Modifier.fillMaxWidth().testTag("search_friend_button")
                ) {
                    if (isLookingUp) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text("Find Friend")
                    }
                }

                lookupState?.let { result ->
                    result.onSuccess { entry ->
                        if (entry == null) {
                            Text(
                                text = "No account found for this number yet. Ask your friend to open STA SOHAN CHOWDHURY and save this phone number.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Found: ${entry.displayName}", style = MaterialTheme.typography.titleMedium)
                                    Text(entry.phoneNumber, style = MaterialTheme.typography.bodySmall)
                                    OutlinedTextField(
                                        value = aliasInput,
                                        onValueChange = { aliasInput = it.take(50) },
                                        label = { Text("Nickname (Optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = { onAddAndChat(entry, aliasInput.takeIf { it.isNotBlank() }) },
                                        modifier = Modifier.fillMaxWidth().testTag("confirm_add_friend_button")
                                    ) {
                                        Text("Add & Start Chat")
                                    }
                                }
                            }
                        }
                    }.onFailure { err ->
                        Text(err.localizedMessage ?: "Search failed", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun CreateGroupDialog(
    contacts: List<FriendContact>,
    onCreate: (String, List<FriendContact>) -> Unit,
    onDismiss: () -> Unit
) {
    var groupTitle by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<FriendContact>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Group Chat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = groupTitle,
                    onValueChange = { groupTitle = it.take(80) },
                    label = { Text("Group Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("group_name_input")
                )
                if (contacts.isEmpty()) {
                    Text("Add friends by phone number first before creating a group.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Select Members (${selected.size} selected):", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(modifier = Modifier.height(180.dp)) {
                        items(contacts, key = { it.friendUid }) { friend ->
                            val isChecked = friend in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (isChecked) selected.remove(friend) else selected.add(friend) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = isChecked, onCheckedChange = {
                                    if (it) selected.add(friend) else selected.remove(friend)
                                })
                                Column {
                                    Text(friend.friendName, style = MaterialTheme.typography.bodyLarge)
                                    Text(friend.friendPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(groupTitle, selected.toList()) },
                enabled = groupTitle.isNotBlank() && selected.isNotEmpty(),
                modifier = Modifier.testTag("create_group_confirm_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun InitialsAvatar(
    name: String,
    isGroup: Boolean = false,
    sizeDp: Int = 48,
    showOnlineBadge: Boolean = false
) {
    val initials = name.trim().split(" ").filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }.ifEmpty { "S" }
    Box(modifier = Modifier.size(sizeDp.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isGroup) "G" else initials,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (showOnlineBadge) {
            Box(
                modifier = Modifier
                    .size((sizeDp * 0.27f).dp.coerceIn(10.dp, 14.dp))
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(OnlineGreen)
            )
        }
    }
}

@Composable
private fun EmptyMessengerState(
    title: String,
    subtitle: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), CircleShape)
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank()) {
            Spacer(Modifier.height(18.dp))
            OutlinedButton(onClick = onAction, modifier = Modifier.testTag("empty_state_action_button")) {
                Text(actionLabel)
            }
        }
    }
}

fun formatShortTime(epochMs: Long?): String {
    if (epochMs == null || epochMs <= 0L) return ""
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(epochMs))
}

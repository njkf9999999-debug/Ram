package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.ui.LinkupViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LinkupAvatar
import com.example.ui.components.formatRelativeTime
import com.example.util.ImageUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ChatScreen(
    viewModel: LinkupViewModel,
    myProfile: PublicProfile
) {
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val discoverState by viewModel.discoverProfilesState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val privateUserState by viewModel.privateUserState.collectAsStateWithLifecycle()

    val blockedIds = remember(privateUserState) {
        (privateUserState as? UiState.Success)?.data?.blockedUserIds.orEmpty().toSet()
    }
    val allProfiles = remember(discoverState) {
        (discoverState as? UiState.Success)?.data.orEmpty().filter { it.userId != myProfile.userId }
    }
    val conversations = remember(conversationsState) {
        (conversationsState as? UiState.Success)?.data.orEmpty()
    }

    var searchQuery by remember { mutableStateOf("") }
    var showNewDmDialog by remember { mutableStateOf(false) }
    var showNewGroupChatDialog by remember { mutableStateOf(false) }

    val activeConversation = remember(conversations, activeConversationId) {
        conversations.firstOrNull { it.id == activeConversationId }
    }

    if (activeConversation != null) {
        BackHandler { viewModel.openConversation(null) }
        ConversationDetailPane(
            conversation = activeConversation,
            messages = activeMessages,
            myProfile = myProfile,
            onBack = { viewModel.openConversation(null) },
            onSend = { text, media, voiceSec, reply ->
                viewModel.sendChatMessage(activeConversation, myProfile, text, media, voiceSec, reply)
            },
            onReact = { msg, emoji -> viewModel.toggleMessageReaction(activeConversation.id, msg, emoji) },
            onTypingChanged = { typing -> viewModel.setTyping(activeConversation, typing) },
            onBlockOther = { targetUid ->
                viewModel.blockUser(targetUid)
                viewModel.openConversation(null)
            },
            onReportOther = { targetUid ->
                viewModel.submitReport("USER", targetUid, "Abusive messaging", "")
            }
        )
        return
    }

    val filteredConvs = remember(conversations, searchQuery, blockedIds, myProfile.userId) {
        val q = searchQuery.trim().lowercase()
        conversations.filter { conv ->
            val otherIds = conv.memberUids.filter { it != myProfile.userId }
            val hasBlocked = !conv.groupChat && otherIds.any { it in blockedIds }
            val title = conversationTitle(conv, myProfile.userId).lowercase()
            !hasBlocked && (q.isBlank() || title.contains(q) || conv.lastMessage.lowercase().contains(q))
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("chat_conversations_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Messages", style = MaterialTheme.typography.headlineMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showNewGroupChatDialog = true }) {
                            Icon(Icons.Default.GroupAdd, contentDescription = "Group chat", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Group")
                        }
                        Button(
                            onClick = { showNewDmDialog = true },
                            modifier = Modifier.testTag("new_chat_button")
                        ) {
                            Icon(Icons.Default.AddComment, contentDescription = "New chat", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Chat")
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search conversations...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filteredConvs.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        title = "No messages yet",
                        subtitle = "Start a real-time 1-on-1 DM or creator group chat.",
                        actionLabel = "Start Chat",
                        onAction = { showNewDmDialog = true }
                    )
                }
            } else {
                items(filteredConvs, key = { it.id }) { conv ->
                    val title = conversationTitle(conv, myProfile.userId)
                    val avatar = conversationAvatar(conv, myProfile.userId)
                    val unread = conv.unreadCounts[myProfile.userId] ?: 0L

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openConversation(conv.id) },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LinkupAvatar(imageData = avatar, displayName = title, size = 48.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatRelativeTime(conv.lastMessageAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (conv.typingUids.any { it != myProfile.userId }) "Typing..." else conv.lastMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (unread > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Badge { Text("$unread") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDmDialog) {
        AlertDialog(
            onDismissRequest = { showNewDmDialog = false },
            title = { Text("Start Direct Message") },
            text = {
                if (allProfiles.isEmpty()) {
                    Text("No other creators discovered yet.")
                } else {
                    LazyColumn(
                        modifier = Modifier.height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(allProfiles.filter { it.userId !in blockedIds }, key = { it.userId }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showNewDmDialog = false
                                        viewModel.startDirectChat(myProfile, user) {}
                                    }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LinkupAvatar(imageData = user.avatarData, displayName = user.displayName, size = 40.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${user.username}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewDmDialog = false }) { Text("Close") }
            }
        )
    }

    if (showNewGroupChatDialog) {
        var groupTitle by remember { mutableStateOf("") }
        val selectedUsers = remember { mutableStateListOf<PublicProfile>() }
        AlertDialog(
            onDismissRequest = { showNewGroupChatDialog = false },
            title = { Text("New Group Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it.take(100) },
                        label = { Text("Group Chat Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(allProfiles, key = { it.userId }) { user ->
                            val checked = selectedUsers.any { it.userId == user.userId }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedUsers.removeAll { it.userId == user.userId }
                                        else selectedUsers.add(user)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("${user.displayName} (@${user.username})", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createGroupChat(groupTitle, selectedUsers.toList(), myProfile) {}
                        showNewGroupChatDialog = false
                    },
                    enabled = selectedUsers.isNotEmpty()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewGroupChatDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ConversationDetailPane(
    conversation: Conversation,
    messages: List<ChatMessage>,
    myProfile: PublicProfile,
    onBack: () -> Unit,
    onSend: (text: String, mediaData: String, voiceSec: Long, replyTo: ChatMessage?) -> Unit,
    onReact: (ChatMessage, String) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onBlockOther: (String) -> Unit,
    onReportOther: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inputText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var reactingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    // Voice recording state
    var isRecording by remember { mutableStateOf(false) }
    var recordingSec by remember { mutableLongStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var tempAudioFile by remember { mutableStateOf<File?>(null) }

    val startRecording: () -> Unit = {
        try {
            val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            tempAudioFile = outFile
            recordingSec = 1L
            isRecording = true
        } catch (_: Exception) {
            isRecording = false
        }
    }

    val stopAndSendRecording: () -> Unit = {
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        tempAudioFile?.delete()
        tempAudioFile = null
        val sec = recordingSec.coerceAtLeast(1L)
        isRecording = false
        recordingSec = 0L
        onSend("Voice message", "", sec, replyTarget)
        replyTarget = null
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000L)
            recordingSec++
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
            tempAudioFile?.delete()
            onTypingChanged(false)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ImageUtils.compressUriToDataUri(context, uri, maxDimension = 640, maxChars = 110_000)
                    .onSuccess { imgData ->
                        onSend("", imgData, 0L, replyTarget)
                        replyTarget = null
                    }
            }
        }
    }

    LaunchedEffect(inputText) {
        onTypingChanged(inputText.isNotBlank())
    }

    val title = conversationTitle(conversation, myProfile.userId)
    val otherUid = conversation.memberUids.firstOrNull { it != myProfile.userId }
    val othersTyping = conversation.typingUids.any { it != myProfile.userId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
    ) {
        // Header
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                LinkupAvatar(
                    imageData = conversationAvatar(conversation, myProfile.userId),
                    displayName = title,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (othersTyping) "Typing..." else if (conversation.groupChat) "${conversation.memberUids.size} members" else "Online",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (othersTyping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!conversation.groupChat && otherUid != null) {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Chat options")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Block User") },
                                leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onBlockOther(otherUid)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Report User") },
                                leadingIcon = { Icon(Icons.Default.Report, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onReportOther(otherUid)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Messages List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == myProfile.userId
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    if (conversation.groupChat && !isMine) {
                        Text(msg.senderName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Surface(
                        color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .clickable { reactingMessage = msg }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (msg.replyToText.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Replying to: ${msg.replyToText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(6.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            if (msg.mediaData.isNotBlank()) {
                                val bytes = remember(msg.mediaData) { ImageUtils.decodeDataUriToBytes(msg.mediaData) }
                                AsyncImage(
                                    model = bytes ?: msg.mediaData,
                                    contentDescription = "Shared photo",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                if (msg.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                            }
                            if (msg.voiceDurationSec > 0L) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.GraphicEq, contentDescription = "Voice note")
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Voice Note • ${msg.voiceDurationSec}s", style = MaterialTheme.typography.labelLarge)
                                }
                            } else if (msg.text.isNotBlank()) {
                                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (msg.reactions.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.padding(top = 2.dp, end = 6.dp)
                            ) {
                                Text(
                                    text = msg.reactions.values.distinct().joinToString(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { replyTarget = msg },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = "Reply", modifier = Modifier.size(14.dp))
                        }
                        Text(formatRelativeTime(msg.createdAt), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Reply Banner
        replyTarget?.let { rep ->
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Replying to ${rep.senderName}: ${rep.text.ifBlank { "[Media]" }}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel reply", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Composer Bar
        Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) {
                    Icon(Icons.Default.Image, contentDescription = "Share photo")
                }

                if (isRecording) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Recording voice... ${recordingSec}s", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    IconButton(onClick = stopAndSendRecording) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop and send voice", tint = MaterialTheme.colorScheme.error)
                    }
                } else {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it.take(2000) },
                        placeholder = { Text("Message...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    IconButton(onClick = {
                        val hasAudioPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasAudioPerm) startRecording() else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) {
                        Icon(Icons.Default.Mic, contentDescription = "Voice message")
                    }
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSend(inputText, "", 0L, replyTarget)
                                inputText = ""
                                replyTarget = null
                            }
                        },
                        modifier = Modifier.testTag("chat_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    reactingMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { reactingMessage = null },
            title = { Text("React to Message") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "🔥", "😂", "👍", "🙌").forEach { emoji ->
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onReact(msg, emoji)
                                    reactingMessage = null
                                }
                                .padding(8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { reactingMessage = null }) { Text("Close") }
            }
        )
    }
}

private fun conversationTitle(conv: Conversation, myUid: String): String {
    if (conv.groupChat && conv.title.isNotBlank()) return conv.title
    val other = conv.memberUids.firstOrNull { it != myUid }
    return if (other != null) conv.memberNames[other] ?: "Creator" else conv.title.ifBlank { "Chat" }
}

private fun conversationAvatar(conv: Conversation, myUid: String): String {
    if (conv.groupChat) return ""
    val other = conv.memberUids.firstOrNull { it != myUid }
    return if (other != null) conv.memberAvatars[other].orEmpty() else ""
}

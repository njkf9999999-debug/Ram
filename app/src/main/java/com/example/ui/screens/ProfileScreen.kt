package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.firebase.FeedAndContentRepository
import com.example.data.model.LinkPlatform
import com.example.data.model.Post
import com.example.data.model.PostType
import com.example.data.model.PublicProfile
import com.example.data.model.SocialLink
import com.example.data.model.UiState
import com.example.data.network.LinkPreviewFetcher
import com.example.ui.LinkupViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LinkupAvatar
import com.example.ui.components.PlatformPill
import com.example.ui.components.PostCard
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.formatRelativeTime
import com.example.util.ImageUtils
import com.example.util.ProfileQrMatrix
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    targetProfile: PublicProfile,
    isMe: Boolean,
    viewModel: LinkupViewModel,
    feedRepo: FeedAndContentRepository,
    myProfile: PublicProfile,
    onBack: (() -> Unit)? = null,
    onInspectProfile: (String) -> Unit,
    onStartDirectChat: (PublicProfile) -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onSignOut: () -> Unit
) {
    if (!isMe && onBack != null) {
        BackHandler { onBack() }
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val mySocialLinksState by viewModel.mySocialLinksState.collectAsStateWithLifecycle()
    val inspectedLinks by viewModel.selectedProfileLinks.collectAsStateWithLifecycle()
    val myPosts by viewModel.myPosts.collectAsStateWithLifecycle()
    val inspectedPosts by viewModel.selectedProfilePosts.collectAsStateWithLifecycle()

    val socialLinks = if (isMe) (mySocialLinksState as? UiState.Success)?.data.orEmpty() else inspectedLinks
    val userPosts = if (isMe) myPosts else inspectedPosts

    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val incomingRequests by viewModel.incomingRequests.collectAsStateWithLifecycle()
    val outgoingRequests by viewModel.outgoingRequests.collectAsStateWithLifecycle()
    val friendships by viewModel.friendships.collectAsStateWithLifecycle()
    val privateUserState by viewModel.privateUserState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val savedCollections by viewModel.savedCollections.collectAsStateWithLifecycle()
    val savedItems by viewModel.savedItems.collectAsStateWithLifecycle()
    val verificationRequest by viewModel.myVerificationRequest.collectAsStateWithLifecycle()
    val discoverState by viewModel.discoverProfilesState.collectAsStateWithLifecycle()
    val activeComments by viewModel.activeComments.collectAsStateWithLifecycle()

    val privateUser = (privateUserState as? UiState.Success)?.data
    val discoverProfiles = (discoverState as? UiState.Success)?.data.orEmpty()
    val savedPostIds = remember(savedItems) { savedItems.map { it.targetId }.toSet() }

    val likedMap = remember { mutableStateMapOf<String, Boolean>() }
    val pollVoteMap = remember { mutableStateMapOf<String, Int?>() }

    LaunchedEffect(userPosts.size) {
        userPosts.take(25).forEach { post ->
            if (!likedMap.containsKey(post.id)) {
                likedMap[post.id] = feedRepo.isPostLikedByMe(post.id)
            }
            if (post.postType == PostType.POLL.name && !pollVoteMap.containsKey(post.id)) {
                pollVoteMap[post.id] = feedRepo.getMyPollVote(post.id)
            }
        }
    }

    val tabs = if (isMe) {
        listOf("Posts", "Photos", "Videos", "Link Hub", "Analytics", "Saved", "Settings")
    } else {
        listOf("Posts", "Photos", "Videos", "Link Hub", "About")
    }
    var selectedTab by remember(targetProfile.userId) { mutableStateOf("Posts") }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var editingLink by remember { mutableStateOf<SocialLink?>(null) }
    var editingPost by remember { mutableStateOf<Post?>(null) }
    var commentingPost by remember { mutableStateOf<Post?>(null) }
    var reportingTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && isMe) {
            scope.launch {
                ImageUtils.compressUriToDataUri(context, uri, maxDimension = 420, maxChars = 90_000)
                    .onSuccess { compressed ->
                        viewModel.updateProfile(
                            myProfile.displayName, myProfile.bio, myProfile.category,
                            myProfile.accentColorHex, myProfile.privateAccount, myProfile.allowMessagesFrom,
                            compressed, null
                        )
                    }
                    .onFailure { viewModel.showMessage(it.localizedMessage ?: "Image upload failed") }
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && isMe) {
            scope.launch {
                ImageUtils.compressUriToDataUri(context, uri, maxDimension = 840, maxChars = 130_000)
                    .onSuccess { compressed ->
                        viewModel.updateProfile(
                            myProfile.displayName, myProfile.bio, myProfile.category,
                            myProfile.accentColorHex, myProfile.privateAccount, myProfile.allowMessagesFrom,
                            null, compressed
                        )
                    }
                    .onFailure { viewModel.showMessage(it.localizedMessage ?: "Cover upload failed") }
            }
        }
    }

    val accentColor = remember(targetProfile.accentColorHex) {
        try {
            Color(android.graphics.Color.parseColor(targetProfile.accentColorHex))
        } catch (_: Exception) {
            Color(0xFF06B6D4)
        }
    }

    val isFollowing = followingIds.contains(targetProfile.userId)
    val isFriend = friendships.any { targetProfile.userId in it.userIds }
    val pendingIncoming = incomingRequests.firstOrNull { it.fromUserId == targetProfile.userId }
    val pendingOutgoing = outgoingRequests.firstOrNull { it.toUserId == targetProfile.userId }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cover + Avatar Header
            item(key = "profile_header_${targetProfile.userId}") {
                val coverBytes = remember(targetProfile.coverData) { ImageUtils.decodeDataUriToBytes(targetProfile.coverData) }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                            .background(
                                Brush.linearGradient(
                                    listOf(accentColor.copy(alpha = 0.85f), MaterialTheme.colorScheme.secondaryContainer)
                                )
                            )
                    ) {
                        if (coverBytes != null || targetProfile.coverData.startsWith("http")) {
                            AsyncImage(
                                model = coverBytes ?: targetProfile.coverData,
                                contentDescription = "Cover photo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        if (!isMe && onBack != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("public_profile_back")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            }
                        }
                        if (isMe) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                                    .clickable {
                                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = "Change cover photo", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cover", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                ) {
                                    IconButton(onClick = { moreMenuExpanded = true }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "More user options")
                                    }
                                }
                                DropdownMenu(expanded = moreMenuExpanded, onDismissRequest = { moreMenuExpanded = false }) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null) },
                                        text = { Text("Mute @${targetProfile.username}") },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.muteUser(targetProfile.userId)
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        text = { Text("Block User", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.blockUser(targetProfile.userId)
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Report, contentDescription = null) },
                                        text = { Text("Report Profile") },
                                        onClick = {
                                            moreMenuExpanded = false
                                            reportingTarget = "USER" to targetProfile.userId
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Avatar + Top Action Buttons
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(82.dp)
                                    .clip(CircleShape)
                                    .border(3.dp, accentColor, CircleShape)
                                    .clickable(enabled = isMe) {
                                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                            ) {
                                LinkupAvatar(
                                    imageData = targetProfile.avatarData,
                                    displayName = targetProfile.displayName,
                                    size = 82.dp
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showQrDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("profile_qr_button")
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = "Profile QR code")
                                }
                                IconButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Connect with ${targetProfile.displayName} (@${targetProfile.username}) on LINKUP: https://linkup.social/@${targetProfile.username}"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Profile"))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Share profile")
                                }
                                if (isMe) {
                                    OutlinedButton(
                                        onClick = { showEditProfileDialog = true },
                                        modifier = Modifier.testTag("edit_profile_button")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Edit")
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = targetProfile.displayName,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (targetProfile.verified) {
                                Spacer(modifier = Modifier.width(6.dp))
                                VerifiedBadge(modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = accentColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = targetProfile.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = "@${targetProfile.username}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (targetProfile.bio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = targetProfile.bio, style = MaterialTheme.typography.bodyMedium)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Follower / Following / Friends Counters
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatPill("Followers", targetProfile.followersCount)
                            StatPill("Following", targetProfile.followingCount)
                            StatPill("Friends", targetProfile.friendsCount)
                            StatPill("Posts", userPosts.size.toLong())
                        }

                        // Social Controls for Other Creators
                        if (!isMe) {
                            Spacer(modifier = Modifier.height(12.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isFollowing) {
                                    OutlinedButton(onClick = { viewModel.toggleFollow(targetProfile, myProfile) }) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Following")
                                    }
                                } else {
                                    Button(onClick = { viewModel.toggleFollow(targetProfile, myProfile) }) {
                                        Text("Follow")
                                    }
                                }

                                when {
                                    isFriend -> {
                                        OutlinedButton(onClick = { viewModel.removeFriend(targetProfile.userId) }) {
                                            Text("Friends ✓")
                                        }
                                    }
                                    pendingIncoming != null -> {
                                        Button(onClick = { viewModel.acceptFriendRequest(pendingIncoming, myProfile) }) {
                                            Text("Accept Friend")
                                        }
                                    }
                                    pendingOutgoing != null -> {
                                        OutlinedButton(onClick = { viewModel.rejectOrCancelFriendRequest(pendingOutgoing.id) }) {
                                            Text("Requested")
                                        }
                                    }
                                    else -> {
                                        OutlinedButton(onClick = { viewModel.sendFriendRequest(myProfile, targetProfile) }) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Add Friend")
                                        }
                                    }
                                }

                                val canMessage = when (targetProfile.allowMessagesFrom) {
                                    "FRIENDS" -> isFriend
                                    "FOLLOWERS" -> isFollowing || isFriend
                                    else -> true
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (canMessage) {
                                            onStartDirectChat(targetProfile)
                                        } else {
                                            viewModel.showMessage("@${targetProfile.username} restricts messages to ${targetProfile.allowMessagesFrom.lowercase()}")
                                        }
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Message")
                                }
                            }
                        }
                    }
                }
            }

            // Profile Sub-Tabs
            item(key = "profile_tabs") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tabs) { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab) },
                            modifier = Modifier.testTag("profile_tab_${tab.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }

            // Tab Content
            when (selectedTab) {
                "Posts", "Photos", "Videos" -> {
                    val filtered = userPosts.filter { post ->
                        when (selectedTab) {
                            "Photos" -> post.postType == PostType.PHOTO.name
                            "Videos" -> post.postType == PostType.VIDEO.name || post.postType == PostType.REEL.name
                            else -> true
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                EmptyStateCard(
                                    icon = Icons.Default.Link,
                                    title = "No ${selectedTab.lowercase()} yet",
                                    subtitle = if (isMe) "Publish a post from the Create tab to showcase it on your profile."
                                    else "@${targetProfile.username} hasn't shared public ${selectedTab.lowercase()} yet."
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { post ->
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                PostCard(
                                    post = post,
                                    isOwner = post.authorId == myProfile.userId,
                                    isLiked = likedMap[post.id] == true,
                                    isSaved = savedPostIds.contains(post.id),
                                    myPollVoteIndex = pollVoteMap[post.id],
                                    onAuthorClick = onInspectProfile,
                                    onLikeClick = {
                                        val next = !(likedMap[post.id] ?: false)
                                        likedMap[post.id] = next
                                        viewModel.toggleLike(post, myProfile)
                                    },
                                    onCommentClick = {
                                        commentingPost = post
                                        viewModel.openComments(post.id)
                                    },
                                    onShareClick = {
                                        val shareText = buildString {
                                            append("${post.authorName} (@${post.authorUsername}) on LINKUP:\n")
                                            if (post.caption.isNotBlank()) append("${post.caption}\n")
                                            if (post.linkUrl.isNotBlank()) append(post.linkUrl)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                                },
                                                "Share Post"
                                            )
                                        )
                                    },
                                    onSaveClick = {
                                        if (savedPostIds.contains(post.id)) {
                                            viewModel.removeSavedItem("post_${post.id}")
                                        } else {
                                            viewModel.savePost(post)
                                        }
                                    },
                                    onVotePoll = { idx ->
                                        pollVoteMap[post.id] = idx
                                        viewModel.votePoll(post, idx)
                                    },
                                    onEditClick = { editingPost = post },
                                    onDeleteClick = { viewModel.deletePost(post.id) },
                                    onReportClick = { reportingTarget = "POST" to post.id }
                                )
                            }
                        }
                    }
                }

                "Link Hub" -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Creator Link Hub", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "All official channels, stores & websites",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isMe) {
                                Button(
                                    onClick = {
                                        editingLink = null
                                        showLinkDialog = true
                                    },
                                    modifier = Modifier.testTag("add_social_link_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Link")
                                }
                            }
                        }
                    }

                    if (socialLinks.isEmpty()) {
                        item {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                EmptyStateCard(
                                    icon = Icons.Default.Link,
                                    title = "Link Hub is empty",
                                    subtitle = if (isMe) "Add your YouTube, Instagram, Telegram, or portfolio links." else "No links added yet."
                                )
                            }
                        }
                    } else {
                        itemsIndexed(socialLinks, key = { _, link -> link.id }) { index, link ->
                            SocialLinkHubCard(
                                link = link,
                                isMe = isMe,
                                canMoveUp = index > 0,
                                canMoveDown = index < socialLinks.lastIndex,
                                onOpen = {
                                    viewModel.recordLinkClick(targetProfile.userId, link.id)
                                    val safeUrl = LinkPreviewFetcher.normalizeAndValidateUrl(link.url)
                                    if (safeUrl != null) {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                                        } catch (_: Exception) {
                                        }
                                    } else {
                                        viewModel.showMessage("Invalid link URL")
                                    }
                                },
                                onMoveUp = {
                                    val prev = socialLinks[index - 1]
                                    viewModel.swapSocialLinkOrder(link, prev, prev.orderIndex, link.orderIndex)
                                },
                                onMoveDown = {
                                    val next = socialLinks[index + 1]
                                    viewModel.swapSocialLinkOrder(link, next, next.orderIndex, link.orderIndex)
                                },
                                onEdit = {
                                    editingLink = link
                                    showLinkDialog = true
                                },
                                onDelete = { viewModel.deleteSocialLink(link.id) },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }

                "Analytics" -> {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            CreatorAnalyticsSection(
                                profile = targetProfile,
                                posts = userPosts,
                                socialLinks = socialLinks
                            )
                        }
                    }
                }

                "Saved" -> {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            SavedCollectionsSection(
                                collections = savedCollections,
                                savedItems = savedItems,
                                onCreateCollection = { viewModel.createSavedCollection(it) },
                                onRemoveSavedItem = { viewModel.removeSavedItem(it) }
                            )
                        }
                    }
                }

                "Settings" -> {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            ProfileSettingsSection(
                                viewModel = viewModel,
                                myProfile = myProfile,
                                privateUser = privateUser,
                                themeMode = themeMode,
                                language = language,
                                verificationRequest = verificationRequest,
                                incomingRequests = incomingRequests,
                                discoverProfiles = discoverProfiles,
                                onOpenAdminDashboard = onOpenAdminDashboard,
                                onSignOut = onSignOut
                            )
                        }
                    }
                }

                "About" -> {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("About @${targetProfile.username}", style = MaterialTheme.typography.titleMedium)
                                Text("Category: ${targetProfile.category}", style = MaterialTheme.typography.bodyMedium)
                                if (targetProfile.bio.isNotBlank()) {
                                    Text("Bio: ${targetProfile.bio}", style = MaterialTheme.typography.bodyMedium)
                                }
                                Text(
                                    text = "Joined ${formatRelativeTime(targetProfile.createdAt)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Messages allowed from: ${targetProfile.allowMessagesFrom.lowercase().replaceFirstChar { it.uppercase() }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // QR Code Dialog
    if (showQrDialog) {
        Dialog(onDismissRequest = { showQrDialog = false }) {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(targetProfile.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("@${targetProfile.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(16.dp))
                    ProfileQrMatrix(
                        payload = "https://linkup.social/@${targetProfile.username}",
                        modifier = Modifier.size(200.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Scan to visit LINKUP profile & Link Hub",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { showQrDialog = false }) { Text("Close") }
                }
            }
        }
    }

    // Edit Profile Dialog
    if (showEditProfileDialog && isMe) {
        var name by remember { mutableStateOf(myProfile.displayName) }
        var bio by remember { mutableStateOf(myProfile.bio) }
        var category by remember { mutableStateOf(myProfile.category) }
        var selectedAccent by remember { mutableStateOf(myProfile.accentColorHex) }
        val accents = listOf("#06B6D4", "#F43F5E", "#8B5CF6", "#10B981", "#F59E0B")
        val categories = listOf("Creator", "Tech", "Design", "Music", "Gaming", "Education", "Lifestyle")

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(300) },
                        label = { Text("Bio") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    Text("Profile Theme Accent", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        accents.forEach { hex ->
                            val c = Color(android.graphics.Color.parseColor(hex))
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (selectedAccent == hex) 3.dp else 1.dp,
                                        color = if (selectedAccent == hex) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedAccent = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateProfile(
                            name, bio, category, selectedAccent,
                            myProfile.privateAccount, myProfile.allowMessagesFrom, null, null
                        )
                        showEditProfileDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Add / Edit Social Link Dialog
    if (showLinkDialog && isMe) {
        var linkPlatform by remember(editingLink) { mutableStateOf(LinkPlatform.from(editingLink?.platform)) }
        var linkTitle by remember(editingLink) { mutableStateOf(editingLink?.title.orEmpty()) }
        var linkUrl by remember(editingLink) { mutableStateOf(editingLink?.url.orEmpty()) }
        var linkError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text(if (editingLink == null) "Add Social Link" else "Edit Social Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinkPlatform.entries.forEach { p ->
                            FilterChip(
                                selected = linkPlatform == p,
                                onClick = { linkPlatform = p },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = linkTitle,
                        onValueChange = { linkTitle = it.take(80) },
                        label = { Text("Button Title (e.g., My YouTube Channel)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = {
                            linkUrl = it.take(1000)
                            if (linkUrl.isNotBlank()) {
                                val detected = LinkPreviewFetcher.detectPlatform(
                                    LinkPreviewFetcher.normalizeAndValidateUrl(linkUrl) ?: linkUrl
                                )
                                if (detected != LinkPlatform.WEBSITE) linkPlatform = detected
                            }
                        },
                        label = { Text("URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (linkError != null) {
                        Text(linkError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val validUrl = LinkPreviewFetcher.normalizeAndValidateUrl(linkUrl)
                        if (linkTitle.isBlank() || validUrl == null) {
                            linkError = "Enter a title and a valid public http/https URL."
                            return@Button
                        }
                        val existing = editingLink
                        if (existing == null) {
                            val nextIndex = ((socialLinks.maxOfOrNull { it.orderIndex } ?: -1L) + 1L).coerceIn(0L, 200L)
                            viewModel.addSocialLink(linkPlatform.name, linkTitle, validUrl, nextIndex)
                        } else {
                            viewModel.updateSocialLink(existing.id, linkPlatform.name, linkTitle, validUrl, existing.orderIndex)
                        }
                        showLinkDialog = false
                    }
                ) { Text("Save Link") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Edit Post Dialog
    editingPost?.let { post ->
        var updatedCaption by remember(post.id) { mutableStateOf(post.caption) }
        AlertDialog(
            onDismissRequest = { editingPost = null },
            title = { Text("Edit Post") },
            text = {
                OutlinedTextField(
                    value = updatedCaption,
                    onValueChange = { updatedCaption = it.take(2000) },
                    label = { Text("Caption") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.editPost(post.id, updatedCaption, post.visibility)
                        editingPost = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingPost = null }) { Text("Cancel") }
            }
        )
    }

    // Comments Bottom Sheet
    commentingPost?.let { post ->
        var commentText by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = {
                commentingPost = null
                viewModel.openComments(null)
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Comments (${activeComments.size})", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))
                if (activeComments.isEmpty()) {
                    Text(
                        text = "No comments yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(activeComments, key = { it.id }) { comment ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                LinkupAvatar(imageData = comment.authorAvatar, displayName = comment.authorName, size = 32.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${comment.authorName} • ${formatRelativeTime(comment.createdAt)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(text = comment.text, style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch { feedRepo.toggleCommentLike(post.id, comment.id, true) }
                                    }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Favorite, contentDescription = "Like comment", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text("${comment.likesCount}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { commentText = it.take(1000) },
                        placeholder = { Text("Add a comment...") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (commentText.isNotBlank()) {
                                viewModel.addComment(post, myProfile, commentText)
                                commentText = ""
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send comment", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    // Report Dialog
    reportingTarget?.let { (type, id) ->
        var reason by remember { mutableStateOf("Spam or misleading") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportingTarget = null },
            title = { Text("Report $type") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(100) },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it.take(500) },
                        label = { Text("Details (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitReport(type, id, reason, details)
                        reportingTarget = null
                    }
                ) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { reportingTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatPill(label: String, count: Long) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = "$count", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SocialLinkHubCard(
    link: SocialLink,
    isMe: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpen: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val platform = remember(link.platform) { LinkPlatform.from(link.platform) }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlatformPill(platform = platform)
                    Text(
                        text = "${link.clicksCount} clicks",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = link.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = link.url,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isMe) {
                if (canMoveUp) {
                    IconButton(onClick = onMoveUp, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                    }
                }
                if (canMoveDown) {
                    IconButton(onClick = onMoveDown, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit link")
                }
                IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete link", tint = MaterialTheme.colorScheme.error)
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open link",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

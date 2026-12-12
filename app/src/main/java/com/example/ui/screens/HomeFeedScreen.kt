package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import com.example.data.model.Post
import com.example.data.model.PublicProfile
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.ui.LinkupViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LinkupAvatar
import com.example.ui.components.PostCard
import com.example.ui.components.formatRelativeTime
import com.example.util.ImageUtils
import com.example.util.StringsL10n
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeFeedScreen(
    viewModel: LinkupViewModel,
    feedRepo: FeedAndContentRepository,
    myProfile: PublicProfile,
    language: String,
    onNavigateToCreate: (initialType: String) -> Unit,
    onInspectProfile: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onSearchHashtag: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val extraPosts by viewModel.extraPagedPosts.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val stories by viewModel.activeStories.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val friendships by viewModel.friendships.collectAsStateWithLifecycle()
    val savedItems by viewModel.savedItems.collectAsStateWithLifecycle()
    val savedCollections by viewModel.savedCollections.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val privateUserState by viewModel.privateUserState.collectAsStateWithLifecycle()
    val activeComments by viewModel.activeComments.collectAsStateWithLifecycle()

    val blockedIds = remember(privateUserState) {
        (privateUserState as? UiState.Success)?.data?.blockedUserIds.orEmpty().toSet()
    }
    val mutedIds = remember(privateUserState) {
        (privateUserState as? UiState.Success)?.data?.mutedUserIds.orEmpty().toSet()
    }
    val friendIds = remember(friendships, myProfile.userId) {
        friendships.mapNotNull { f ->
            if (f.userA == myProfile.userId) f.userB else if (f.userB == myProfile.userId) f.userA else null
        }.toSet()
    }
    val savedPostIds = remember(savedItems) { savedItems.map { it.targetId }.toSet() }
    val unreadNotifications = remember(notifications) { notifications.count { !it.read } }

    var selectedCategory by remember { mutableStateOf("FOR_YOU") }
    var activeStory by remember { mutableStateOf<Story?>(null) }
    var commentingPost by remember { mutableStateOf<Post?>(null) }
    var editingPost by remember { mutableStateOf<Post?>(null) }
    var reportingPost by remember { mutableStateOf<Post?>(null) }
    var savingPost by remember { mutableStateOf<Post?>(null) }

    val likedMap = remember { mutableStateMapOf<String, Boolean>() }
    val pollVoteMap = remember { mutableStateMapOf<String, Int?>() }

    val listState = rememberLazyListState()
    val nearBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(nearBottom) {
        if (nearBottom) viewModel.loadMorePosts()
    }

    val allFeedPosts = remember(feedState, extraPosts) {
        val base = (feedState as? UiState.Success)?.data.orEmpty()
        (base + extraPosts).distinctBy { it.id }
    }

    val filteredPosts = remember(allFeedPosts, selectedCategory, followingIds, friendIds, blockedIds, mutedIds) {
        val clean = allFeedPosts.filter { it.authorId !in blockedIds && it.authorId !in mutedIds }
        when (selectedCategory) {
            "FOLLOWING" -> clean.filter { it.authorId in followingIds || it.authorId == myProfile.userId }
            "FRIENDS" -> clean.filter { it.authorId in friendIds || it.authorId == myProfile.userId }
            "TRENDING" -> clean.sortedByDescending { it.likesCount * 2 + it.commentsCount * 3 + it.viewsCount }
            "REELS" -> clean.filter { it.postType == "REEL" || it.postType == "VIDEO" }
            else -> clean
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("home_feed_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Brand Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "LINKUP",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Hello, ${myProfile.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotifications > 0) {
                                        Badge { Text("$unreadNotifications") }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                            }
                        }
                    }
                }
            }

            // 24-Hour Stories Strip
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(72.dp)
                                .clickable { onNavigateToCreate("STORY") }
                                .testTag("add_story_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                LinkupAvatar(
                                    imageData = myProfile.avatarData,
                                    displayName = myProfile.displayName,
                                    size = 64.dp
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add Story",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Your Story",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    items(stories.filter { it.authorId !in blockedIds }, key = { it.id }) { story ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(72.dp)
                                .clickable {
                                    activeStory = story
                                    viewModel.viewStory(story)
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .border(
                                        width = 2.5.dp,
                                        brush = Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        ),
                                        shape = CircleShape
                                    )
                                    .padding(3.dp)
                            ) {
                                LinkupAvatar(
                                    imageData = story.authorAvatar.ifBlank { story.mediaData },
                                    displayName = story.authorName,
                                    size = 58.dp
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "@${story.authorUsername}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Feed Category Filter Chips
            item {
                val tabs = listOf(
                    "FOR_YOU" to StringsL10n.forYou(language),
                    "FOLLOWING" to StringsL10n.following(language),
                    "FRIENDS" to StringsL10n.friends(language),
                    "TRENDING" to StringsL10n.trending(language),
                    "REELS" to StringsL10n.reels(language)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs) { (key, label) ->
                        FilterChip(
                            selected = selectedCategory == key,
                            onClick = { selectedCategory = key },
                            label = { Text(label) },
                            leadingIcon = if (key == "REELS") {
                                { Icon(Icons.Default.PlayCircleFilled, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }
            }

            // Feed State Content
            when (val state = feedState) {
                is UiState.Loading -> {
                    items(3) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.AutoAwesome,
                            title = "Could not load feed",
                            subtitle = state.message
                        )
                    }
                }

                is UiState.Success -> {
                    if (filteredPosts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.AutoAwesome,
                                title = "Your feed is ready",
                                subtitle = "Share a YouTube link, photo, poll, or story to start connecting with creators.",
                                actionLabel = "Create First Post",
                                onAction = { onNavigateToCreate("LINK") }
                            )
                        }
                    } else {
                        items(filteredPosts, key = { it.id }) { post ->
                            LaunchedEffect(post.id) {
                                if (!likedMap.containsKey(post.id)) {
                                    likedMap[post.id] = feedRepo.isPostLikedByMe(post.id)
                                }
                                if (post.postType == "POLL" && !pollVoteMap.containsKey(post.id)) {
                                    pollVoteMap[post.id] = feedRepo.getMyPollVote(post.id)
                                }
                                viewModel.recordPostView(post.id)
                            }
                            PostCard(
                                post = post,
                                isOwner = post.authorId == myProfile.userId,
                                isLiked = likedMap[post.id] == true,
                                isSaved = savedPostIds.contains(post.id),
                                myPollVoteIndex = pollVoteMap[post.id],
                                onAuthorClick = onInspectProfile,
                                onLikeClick = {
                                    val prev = likedMap[post.id] == true
                                    likedMap[post.id] = !prev
                                    viewModel.toggleLike(post, myProfile)
                                },
                                onCommentClick = {
                                    commentingPost = post
                                    viewModel.openComments(post.id)
                                },
                                onShareClick = {
                                    val shareBody = buildString {
                                        append("${post.authorName} (@${post.authorUsername}) on LINKUP\n")
                                        if (post.caption.isNotBlank()) append("${post.caption}\n")
                                        if (post.linkUrl.isNotBlank()) append(post.linkUrl)
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareBody)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share via"))
                                },
                                onSaveClick = { savingPost = post },
                                onVotePoll = { optIdx ->
                                    pollVoteMap[post.id] = optIdx
                                    viewModel.votePoll(post, optIdx)
                                },
                                onEditClick = { editingPost = post },
                                onDeleteClick = { viewModel.deletePost(post.id) },
                                onReportClick = { reportingPost = post },
                                onHashtagClick = onSearchHashtag
                            )
                        }
                        if (isLoadingMore) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Story Viewer Dialog
    activeStory?.let { story ->
        Dialog(onDismissRequest = { activeStory = null }) {
            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LinkupAvatar(imageData = story.authorAvatar, displayName = story.authorName, size = 36.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(story.authorName, color = Color.White, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "@${story.authorUsername} • ${formatRelativeTime(story.createdAt)}",
                                    color = Color(0xFF94A3B8),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        IconButton(onClick = { activeStory = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close story", tint = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    val storyBytes = remember(story.mediaData) { ImageUtils.decodeDataUriToBytes(story.mediaData) }
                    AsyncImage(
                        model = storyBytes ?: story.mediaData,
                        contentDescription = "Story content",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop
                    )
                    if (story.caption.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(story.caption, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Visibility, contentDescription = "Views", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("${story.viewCount} views", color = Color(0xFF94A3B8), style = MaterialTheme.typography.labelSmall)
                        }
                        Button(onClick = { viewModel.reactToStory(story, myProfile) }) {
                            Icon(Icons.Default.Favorite, contentDescription = "React", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("React (${story.reactionsCount})")
                        }
                    }
                }
            }
        }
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
                Text(
                    text = "Comments (${activeComments.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (activeComments.isEmpty()) {
                    Text(
                        text = "No comments yet. Start the conversation!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(activeComments, key = { it.id }) { comment ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                LinkupAvatar(imageData = comment.authorAvatar, displayName = comment.authorName, size = 34.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${comment.authorName} • ${formatRelativeTime(comment.createdAt)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            feedRepo.toggleCommentLike(post.id, comment.id, true)
                                        }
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
                Spacer(modifier = Modifier.height(10.dp))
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

    // Save to Collection Dialog
    savingPost?.let { post ->
        var newCollectionName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { savingPost = null },
            title = { Text("Save to Collection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.savePost(post, "default")
                                savingPost = null
                            },
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text("All Saved Items", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    savedCollections.forEach { col ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.savePost(post, col.id)
                                    savingPost = null
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(col.name, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newCollectionName,
                            onValueChange = { newCollectionName = it.take(60) },
                            label = { Text("New collection") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(
                            onClick = {
                                if (newCollectionName.isNotBlank()) {
                                    viewModel.createSavedCollection(newCollectionName)
                                    newCollectionName = ""
                                }
                            }
                        ) { Text("Create") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { savingPost = null }) { Text("Close") }
            }
        )
    }

    // Edit Post Dialog
    editingPost?.let { post ->
        var editedCaption by remember(post.id) { mutableStateOf(post.caption) }
        var editedVisibility by remember(post.id) { mutableStateOf(post.visibility) }
        AlertDialog(
            onDismissRequest = { editingPost = null },
            title = { Text("Edit Post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editedCaption,
                        onValueChange = { editedCaption = it.take(2000) },
                        label = { Text("Caption") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PUBLIC", "FOLLOWERS", "PRIVATE").forEach { vis ->
                            FilterChip(
                                selected = editedVisibility == vis,
                                onClick = { editedVisibility = vis },
                                label = { Text(vis) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.editPost(post.id, editedCaption, editedVisibility)
                    editingPost = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingPost = null }) { Text("Cancel") }
            }
        )
    }

    // Report Post Dialog
    reportingPost?.let { post ->
        var reason by remember { mutableStateOf("Spam or misleading") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportingPost = null },
            title = { Text("Report Post") },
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
                        label = { Text("Additional details (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.submitReport("POST", post.id, reason, details)
                    reportingPost = null
                }) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { reportingPost = null }) { Text("Cancel") }
            }
        )
    }
}

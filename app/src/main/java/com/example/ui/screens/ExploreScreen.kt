package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CommunityGroup
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.ui.LinkupViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LinkupAvatar
import com.example.ui.components.SmartLinkPreviewCard
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.formatRelativeTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    viewModel: LinkupViewModel,
    myProfile: PublicProfile,
    initialQuery: String = "",
    onInspectProfile: (String) -> Unit,
    onOpenGroupChat: (String) -> Unit
) {
    val profilesState by viewModel.discoverProfilesState.collectAsStateWithLifecycle()
    val postsState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIds.collectAsStateWithLifecycle()
    val incomingRequests by viewModel.incomingRequests.collectAsStateWithLifecycle()
    val outgoingRequests by viewModel.outgoingRequests.collectAsStateWithLifecycle()
    val friendships by viewModel.friendships.collectAsStateWithLifecycle()
    val activeGroupMembers by viewModel.activeGroupMembers.collectAsStateWithLifecycle()
    val activeGroupPosts by viewModel.activeGroupPosts.collectAsStateWithLifecycle()

    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var selectedSection by remember { mutableStateOf("ALL") } // ALL, CREATORS, POSTS, LINKS, GROUPS
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedGroup by remember { mutableStateOf<CommunityGroup?>(null) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    val profiles = remember(profilesState) {
        (profilesState as? UiState.Success)?.data.orEmpty()
    }
    val posts = remember(postsState) {
        (postsState as? UiState.Success)?.data.orEmpty()
    }
    val groups = remember(groupsState) {
        (groupsState as? UiState.Success)?.data.orEmpty()
    }
    val friendIds = remember(friendships, myProfile.userId) {
        friendships.mapNotNull { f ->
            if (f.userA == myProfile.userId) f.userB else if (f.userB == myProfile.userId) f.userA else null
        }.toSet()
    }
    val outgoingTargetIds = remember(outgoingRequests) { outgoingRequests.map { it.toUserId }.toSet() }

    // Group Detail Sub-Screen
    selectedGroup?.let { group ->
        BackHandler {
            selectedGroup = null
            viewModel.openGroup(null)
        }
        GroupDetailPane(
            group = group,
            myProfile = myProfile,
            members = activeGroupMembers,
            posts = activeGroupPosts,
            allProfiles = profiles,
            onBack = {
                selectedGroup = null
                viewModel.openGroup(null)
            },
            onJoin = { viewModel.joinGroup(group, myProfile) },
            onApprove = { uid -> viewModel.approveGroupMember(group.id, uid) },
            onPost = { text -> viewModel.createGroupPost(group.id, myProfile, text) },
            onOpenGroupChat = {
                val activeProfiles = activeGroupMembers
                    .filter { it.status == "ACTIVE" }
                    .mapNotNull { m -> profiles.firstOrNull { it.userId == m.userId } }
                viewModel.createGroupChat(
                    title = "${group.name} Chat",
                    members = activeProfiles,
                    me = myProfile,
                    groupId = group.id,
                    onOpened = onOpenGroupChat
                )
            }
        )
        return
    }

    val q = query.trim().lowercase()
    val filteredCreators = remember(profiles, q, selectedCategory, myProfile.userId) {
        profiles.filter { p ->
            p.userId != myProfile.userId &&
                (selectedCategory == "All" || p.category.equals(selectedCategory, ignoreCase = true)) &&
                (q.isBlank() || p.displayName.lowercase().contains(q) || p.username.lowercase().contains(q) || p.category.lowercase().contains(q))
        }
    }
    val filteredPosts = remember(posts, q) {
        posts.filter { p ->
            q.isBlank() ||
                p.caption.lowercase().contains(q) ||
                p.authorUsername.lowercase().contains(q) ||
                p.hashtags.any { it.lowercase().contains(q.removePrefix("#")) } ||
                p.linkTitle.lowercase().contains(q)
        }
    }
    val popularLinks = remember(filteredPosts) {
        filteredPosts.filter { it.linkUrl.isNotBlank() }
            .sortedByDescending { it.likesCount + it.viewsCount }
    }
    val filteredGroups = remember(groups, q, selectedCategory) {
        groups.filter { g ->
            (selectedCategory == "All" || g.category.equals(selectedCategory, ignoreCase = true)) &&
                (q.isBlank() || g.name.lowercase().contains(q) || g.description.lowercase().contains(q))
        }
    }

    val sections = listOf(
        "ALL" to "All",
        "CREATORS" to "Creators",
        "POSTS" to "Posts & Tags",
        "LINKS" to "Trending Links",
        "GROUPS" to "Communities"
    )
    val categories = listOf("All", "Creator", "Tech", "Design", "Music", "Gaming", "Education")

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("explore_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Explore & Communities",
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search creators, posts, #hashtags, or groups...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_search_input")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sections) { (key, label) ->
                        FilterChip(
                            selected = selectedSection == key,
                            onClick = { selectedSection = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            // Incoming Friend Requests Banner
            if (incomingRequests.isNotEmpty() && (selectedSection == "ALL" || selectedSection == "CREATORS")) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Friend Requests (${incomingRequests.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            incomingRequests.forEach { req ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LinkupAvatar(imageData = req.fromAvatar, displayName = req.fromName, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(req.fromName, style = MaterialTheme.typography.titleSmall)
                                        Text("@${req.fromUsername}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(onClick = { viewModel.acceptFriendRequest(req, myProfile) }) {
                                        Icon(Icons.Default.Check, contentDescription = "Accept", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { viewModel.rejectOrCancelFriendRequest(req.id) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Reject", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Creators & Recommended Friends
            if (selectedSection == "ALL" || selectedSection == "CREATORS") {
                item {
                    Text(
                        text = if (q.isBlank()) "Popular Creators & Friends" else "Matching Creators (${filteredCreators.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                if (filteredCreators.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Explore,
                            title = "No creators match your filter",
                            subtitle = "Invite friends to join LINKUP or clear your search filter."
                        )
                    }
                } else {
                    items(filteredCreators.take(if (selectedSection == "ALL") 8 else 40), key = { "creator_${it.userId}" }) { creator ->
                        val isFollowing = followingIds.contains(creator.userId)
                        val isFriend = friendIds.contains(creator.userId)
                        val isPendingOut = outgoingTargetIds.contains(creator.userId)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onInspectProfile(creator.userId) },
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LinkupAvatar(imageData = creator.avatarData, displayName = creator.displayName, size = 48.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(creator.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (creator.verified) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            VerifiedBadge()
                                        }
                                    }
                                    Text(
                                        text = "@${creator.username} • ${creator.category} • ${creator.followersCount} followers",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Button(
                                        onClick = { viewModel.toggleFollow(creator, myProfile) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(if (isFollowing) "Following" else "Follow", style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (!isFriend) {
                                        TextButton(
                                            onClick = {
                                                if (!isPendingOut) viewModel.sendFriendRequest(myProfile, creator)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (isPendingOut) "Requested" else "Add Friend", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Communities & Groups
            if (selectedSection == "ALL" || selectedSection == "GROUPS") {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Communities & Groups", style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(
                            onClick = { showCreateGroupDialog = true },
                            modifier = Modifier.testTag("create_group_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Create Group")
                        }
                    }
                }
                if (filteredGroups.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Groups,
                            title = "No communities yet",
                            subtitle = "Create a public or private creator group to host discussions and group chats.",
                            actionLabel = "Create Community",
                            onAction = { showCreateGroupDialog = true }
                        )
                    }
                } else {
                    items(filteredGroups, key = { "grp_${it.id}" }) { group ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedGroup = group
                                    viewModel.openGroup(group.id)
                                },
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (group.privacy == "PRIVATE") Icons.Default.Lock else Icons.Default.Public,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(group.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${group.category} • ${group.membersCount} members • ${group.privacy}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (group.description.isNotBlank()) {
                                        Text(
                                            text = group.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Popular Shared Links
            if (selectedSection == "ALL" || selectedSection == "LINKS") {
                if (popularLinks.isNotEmpty()) {
                    item {
                        Text("Popular Shared Links", style = MaterialTheme.typography.titleLarge)
                    }
                    items(popularLinks.take(8), key = { "link_${it.id}" }) { post ->
                        SmartLinkPreviewCard(
                            url = post.linkUrl,
                            platformRaw = post.linkPlatform,
                            title = post.linkTitle,
                            description = post.linkDescription,
                            thumbnail = post.linkThumbnail,
                            channelName = post.linkChannelName
                        )
                    }
                }
            }

            // Matching Posts & Hashtags
            if (selectedSection == "POSTS") {
                item {
                    Text("Matching Posts (${filteredPosts.size})", style = MaterialTheme.typography.titleLarge)
                }
                items(filteredPosts.take(25), key = { "search_post_${it.id}" }) { post ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInspectProfile(post.authorId) },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("@${post.authorUsername} • ${post.postType}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(post.caption.ifBlank { post.linkTitle }, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Creator") }
        var privacy by remember { mutableStateOf("PUBLIC") }

        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            title = { Text("Create Community Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(80) },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(500) },
                        label = { Text("Description") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Creator", "Tech", "Design", "Music", "Gaming").forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PUBLIC", "PRIVATE").forEach { priv ->
                            FilterChip(selected = privacy == priv, onClick = { privacy = priv }, label = { Text(priv) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createGroup(myProfile, name, description, category, privacy, "")
                        showCreateGroupDialog = false
                    },
                    enabled = name.trim().length >= 2
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GroupDetailPane(
    group: CommunityGroup,
    myProfile: PublicProfile,
    members: List<com.example.data.model.GroupMember>,
    posts: List<com.example.data.model.GroupPost>,
    allProfiles: List<PublicProfile>,
    onBack: () -> Unit,
    onJoin: () -> Unit,
    onApprove: (String) -> Unit,
    onPost: (String) -> Unit,
    onOpenGroupChat: () -> Unit
) {
    val myMembership = members.firstOrNull { it.userId == myProfile.userId }
    val isOwner = group.ownerId == myProfile.userId
    val pendingMembers = members.filter { it.status == "PENDING" }
    val activeMembers = members.filter { it.status == "ACTIVE" }
    var postText by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to communities")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(group.name, style = MaterialTheme.typography.headlineSmall)
                        Text("${group.privacy} • ${activeMembers.size} members", style = MaterialTheme.typography.labelSmall)
                    }
                    if (myMembership?.status == "ACTIVE") {
                        OutlinedButton(onClick = onOpenGroupChat) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Group Chat")
                        }
                    } else {
                        Button(
                            onClick = onJoin,
                            enabled = myMembership == null
                        ) {
                            Text(if (myMembership?.status == "PENDING") "Pending" else if (group.privacy == "PUBLIC") "Join" else "Request Join")
                        }
                    }
                }
            }

            if (group.description.isNotBlank()) {
                item {
                    Text(group.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (isOwner && pendingMembers.isNotEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Pending Join Requests (${pendingMembers.size})", style = MaterialTheme.typography.titleSmall)
                            pendingMembers.forEach { member ->
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${member.displayName} (@${member.username})", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { onApprove(member.userId) }) { Text("Approve") }
                                }
                            }
                        }
                    }
                }
            }

            if (myMembership?.status == "ACTIVE") {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = postText,
                            onValueChange = { postText = it.take(2000) },
                            placeholder = { Text("Start a community discussion...") },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = {
                            if (postText.isNotBlank()) {
                                onPost(postText)
                                postText = ""
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Post to group", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            items(posts, key = { it.id }) { gPost ->
                val avatar = allProfiles.firstOrNull { it.userId == gPost.authorId }?.avatarData.orEmpty()
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LinkupAvatar(imageData = avatar, displayName = gPost.authorName, size = 32.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(gPost.authorName, style = MaterialTheme.typography.titleSmall)
                                Text("@${gPost.authorUsername} • ${formatRelativeTime(gPost.createdAt)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(gPost.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

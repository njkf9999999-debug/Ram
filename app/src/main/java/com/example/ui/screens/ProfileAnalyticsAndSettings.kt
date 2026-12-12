package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AllowMessagesFrom
import com.example.data.model.FriendRequest
import com.example.data.model.Post
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.SavedCollection
import com.example.data.model.SavedItem
import com.example.data.model.SocialLink
import com.example.data.model.VerificationRequest
import com.example.ui.LinkupViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LinkupAvatar
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VerifiedBlue

@Composable
fun CreatorAnalyticsSection(
    profile: PublicProfile,
    posts: List<Post>,
    socialLinks: List<SocialLink>
) {
    var rangeFilter by remember { mutableStateOf("ALL") } // 7D, 30D, ALL
    val cutoffMs = remember(rangeFilter) {
        val now = System.currentTimeMillis()
        when (rangeFilter) {
            "7D" -> now - 7L * 24 * 60 * 60 * 1000
            "30D" -> now - 30L * 24 * 60 * 60 * 1000
            else -> 0L
        }
    }

    val filteredPosts = remember(posts, cutoffMs) {
        if (cutoffMs == 0L) posts
        else posts.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoffMs }
    }

    val totalViews = remember(filteredPosts) { filteredPosts.sumOf { it.viewsCount } }
    val totalLikes = remember(filteredPosts) { filteredPosts.sumOf { it.likesCount } }
    val totalComments = remember(filteredPosts) { filteredPosts.sumOf { it.commentsCount } }
    val totalSaves = remember(filteredPosts) { filteredPosts.sumOf { it.savesCount } }
    val totalLinkClicks = remember(socialLinks) { socialLinks.sumOf { it.clicksCount } }
    val engagementRate = remember(totalViews, totalLikes, totalComments, totalSaves) {
        val denom = totalViews.coerceAtLeast(1L).toDouble()
        val rate = ((totalLikes + totalComments + totalSaves).toDouble() / denom) * 100.0
        String.format("%.1f%%", rate.coerceAtMost(100.0))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Creator Analytics", style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("7D" to "7D", "30D" to "30D", "ALL" to "All").forEach { (key, label) ->
                    FilterChip(
                        selected = rangeFilter == key,
                        onClick = { rangeFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Metric Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnalyticsMetricCard("Followers", "${profile.followersCount}", Modifier.weight(1f))
            AnalyticsMetricCard("Profile Visits", "${profile.profileVisitsCount}", Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnalyticsMetricCard("Post Views", "$totalViews", Modifier.weight(1f))
            AnalyticsMetricCard("Engagement", engagementRate, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnalyticsMetricCard("Total Likes", "$totalLikes", Modifier.weight(1f))
            AnalyticsMetricCard("Link Clicks", "$totalLinkClicks", Modifier.weight(1f))
        }

        // Performance Canvas Bar Chart
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Engagement Breakdown", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(12.dp))
                val metrics = listOf(
                    "Views" to totalViews.toFloat(),
                    "Likes" to totalLikes.toFloat(),
                    "Comments" to totalComments.toFloat(),
                    "Saves" to totalSaves.toFloat(),
                    "Clicks" to totalLinkClicks.toFloat()
                )
                val maxVal = metrics.maxOfOrNull { it.second }?.coerceAtLeast(1f) ?: 1f
                val primaryColor = MaterialTheme.colorScheme.primary
                val secondaryColor = MaterialTheme.colorScheme.secondary
                val tertiaryColor = MaterialTheme.colorScheme.tertiary

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    val count = metrics.size
                    val slotW = size.width / count
                    val barW = slotW * 0.48f
                    val colors = listOf(primaryColor, secondaryColor, CyanPrimary, tertiaryColor, SuccessGreen)
                    metrics.forEachIndexed { idx, (_, value) ->
                        val ratio = (value / maxVal).coerceIn(0f, 1f)
                        val barH = (size.height - 16f) * ratio.coerceAtLeast(0.05f)
                        val left = idx * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = colors[idx % colors.size],
                            topLeft = Offset(left, size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    metrics.forEach { (label, valFloat) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${valFloat.toLong()}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Top Posts
        val topPosts = remember(filteredPosts) {
            filteredPosts.sortedByDescending { it.likesCount * 2 + it.commentsCount * 3 + it.viewsCount }.take(5)
        }
        if (topPosts.isNotEmpty()) {
            Text("Top Performing Posts", style = MaterialTheme.typography.titleSmall)
            topPosts.forEach { post ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = post.linkTitle.ifBlank { post.caption.ifBlank { "${post.postType} Post" } },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${post.viewsCount} views • ${post.likesCount} likes • ${post.commentsCount} comments",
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
private fun AnalyticsMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SavedCollectionsSection(
    collections: List<SavedCollection>,
    savedItems: List<SavedItem>,
    onCreateCollection: (String) -> Unit,
    onRemoveSavedItem: (String) -> Unit
) {
    var selectedCollectionId by remember { mutableStateOf("ALL") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newCollectionName by remember { mutableStateOf("") }

    val filtered = remember(savedItems, selectedCollectionId) {
        if (selectedCollectionId == "ALL") savedItems
        else savedItems.filter { it.collectionId == selectedCollectionId }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CollectionsBookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Saved Collections", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("create_collection_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Folder")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedCollectionId == "ALL",
                onClick = { selectedCollectionId = "ALL" },
                label = { Text("All (${savedItems.size})") }
            )
            FilterChip(
                selected = selectedCollectionId == "default",
                onClick = { selectedCollectionId = "default" },
                label = { Text("Quick Saves") }
            )
            collections.forEach { col ->
                FilterChip(
                    selected = selectedCollectionId == col.id,
                    onClick = { selectedCollectionId = col.id },
                    label = { Text(col.name) }
                )
            }
        }

        if (filtered.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.CollectionsBookmark,
                title = "No saved posts yet",
                subtitle = "Bookmark posts, links, or videos from the feed to find them here anytime."
            )
        } else {
            filtered.forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitle.ifBlank { item.itemType },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onRemoveSavedItem(item.id) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.BookmarkRemove, contentDescription = "Remove saved item")
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Saved Collection") },
            text = {
                OutlinedTextField(
                    value = newCollectionName,
                    onValueChange = { newCollectionName = it.take(60) },
                    label = { Text("Collection Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCollectionName.isNotBlank()) {
                            onCreateCollection(newCollectionName)
                            newCollectionName = ""
                            showCreateDialog = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsSection(
    viewModel: LinkupViewModel,
    myProfile: PublicProfile,
    privateUser: PrivateUser?,
    themeMode: ThemeMode,
    language: String,
    verificationRequest: VerificationRequest?,
    incomingRequests: List<FriendRequest>,
    discoverProfiles: List<PublicProfile>,
    onOpenAdminDashboard: () -> Unit,
    onSignOut: () -> Unit
) {
    var showVerifyDialog by remember { mutableStateOf(false) }
    var verifyReason by remember { mutableStateOf("") }
    var verifyPortfolio by remember { mutableStateOf("") }

    var notifyLikes by remember(privateUser) { mutableStateOf(privateUser?.notifyLikes ?: true) }
    var notifyComments by remember(privateUser) { mutableStateOf(privateUser?.notifyComments ?: true) }
    var notifyFollows by remember(privateUser) { mutableStateOf(privateUser?.notifyFollows ?: true) }
    var notifyMessages by remember(privateUser) { mutableStateOf(privateUser?.notifyMessages ?: true) }
    var lastSeen by remember(privateUser) { mutableStateOf(privateUser?.lastSeenEnabled ?: true) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Admin Access Banner
        if (viewModel.isAdmin) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Platform Admin Console",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Review reports, creator verifications, and platform metrics.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Button(
                        onClick = onOpenAdminDashboard,
                        modifier = Modifier.testTag("open_admin_dashboard_button")
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open")
                    }
                }
            }
        }

        // Incoming Friend Requests
        if (incomingRequests.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Incoming Friend Requests (${incomingRequests.size})", style = MaterialTheme.typography.titleSmall)
                    incomingRequests.forEach { req ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LinkupAvatar(imageData = req.fromAvatar, displayName = req.fromName, size = 36.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.fromName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("@${req.fromUsername}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.acceptFriendRequest(req, myProfile) }) {
                                Icon(Icons.Default.Check, contentDescription = "Accept request", tint = SuccessGreen)
                            }
                            IconButton(onClick = { viewModel.rejectOrCancelFriendRequest(req.id) }) {
                                Icon(Icons.Default.Close, contentDescription = "Decline request", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // Appearance & Language
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Language", style = MaterialTheme.typography.titleSmall)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("en" to "English", "es" to "Español", "fr" to "Français").forEach { (code, label) ->
                        FilterChip(
                            selected = language == code,
                            onClick = { viewModel.setLanguage(code) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        // Privacy & Notifications
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Privacy & Messaging", style = MaterialTheme.typography.titleSmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Private Account", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = myProfile.privateAccount,
                        onCheckedChange = { checked ->
                            viewModel.updateProfile(
                                myProfile.displayName,
                                myProfile.bio,
                                myProfile.category,
                                myProfile.accentColorHex,
                                checked,
                                myProfile.allowMessagesFrom,
                                null,
                                null
                            )
                        }
                    )
                }
                Text("Allow direct messages from:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AllowMessagesFrom.entries.forEach { policy ->
                        FilterChip(
                            selected = myProfile.allowMessagesFrom == policy.name,
                            onClick = {
                                viewModel.updateProfile(
                                    myProfile.displayName,
                                    myProfile.bio,
                                    myProfile.category,
                                    myProfile.accentColorHex,
                                    myProfile.privateAccount,
                                    policy.name,
                                    null,
                                    null
                                )
                            },
                            label = { Text(policy.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Notification Preferences", style = MaterialTheme.typography.titleSmall)
                }
                PreferenceSwitchRow("Likes", notifyLikes) {
                    notifyLikes = it
                    viewModel.updateNotificationPrefs(it, notifyComments, notifyFollows, notifyMessages, lastSeen)
                }
                PreferenceSwitchRow("Comments", notifyComments) {
                    notifyComments = it
                    viewModel.updateNotificationPrefs(notifyLikes, it, notifyFollows, notifyMessages, lastSeen)
                }
                PreferenceSwitchRow("New Followers & Friends", notifyFollows) {
                    notifyFollows = it
                    viewModel.updateNotificationPrefs(notifyLikes, notifyComments, it, notifyMessages, lastSeen)
                }
                PreferenceSwitchRow("Direct Messages", notifyMessages) {
                    notifyMessages = it
                    viewModel.updateNotificationPrefs(notifyLikes, notifyComments, notifyFollows, it, lastSeen)
                }
                PreferenceSwitchRow("Show Online / Last Seen", lastSeen) {
                    lastSeen = it
                    viewModel.updateNotificationPrefs(notifyLikes, notifyComments, notifyFollows, notifyMessages, it)
                }
            }
        }

        // Verification Badge Status
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = VerifiedBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Creator Verification", style = MaterialTheme.typography.titleSmall)
                }
                when {
                    myProfile.verified -> {
                        Text("Your LINKUP creator account is verified.", style = MaterialTheme.typography.bodySmall, color = SuccessGreen)
                    }
                    verificationRequest != null -> {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "Verification Request Status: ${verificationRequest.status}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = "Apply for an official verified badge to boost credibility on LINKUP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showVerifyDialog = true },
                            modifier = Modifier.testTag("request_verification_button")
                        ) {
                            Text("Request Verification")
                        }
                    }
                }
            }
        }

        // Blocked Users
        val blockedIds = privateUser?.blockedUserIds.orEmpty()
        if (blockedIds.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Blocked Accounts (${blockedIds.size})", style = MaterialTheme.typography.titleSmall)
                    blockedIds.forEach { blockedUid ->
                        val profile = discoverProfiles.firstOrNull { it.userId == blockedUid }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = profile?.let { "${it.displayName} (@${it.username})" } ?: blockedUid.take(16),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = { viewModel.unblockUser(blockedUid) }) {
                                Text("Unblock")
                            }
                        }
                    }
                }
            }
        }

        // Account Session & Sign Out
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Account Session", style = MaterialTheme.typography.titleSmall)
                if (privateUser != null && privateUser.email.isNotBlank()) {
                    Text("Signed in as ${privateUser.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Log Out")
                }
            }
        }
    }

    if (showVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showVerifyDialog = false },
            title = { Text("Request Creator Verification") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = verifyReason,
                        onValueChange = { verifyReason = it.take(500) },
                        label = { Text("Why should this account be verified?") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = verifyPortfolio,
                        onValueChange = { verifyPortfolio = it.take(500) },
                        label = { Text("Portfolio / YouTube / Website URL (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitVerificationRequest(myProfile, myProfile.category, verifyReason, verifyPortfolio)
                        showVerifyDialog = false
                        verifyReason = ""
                        verifyPortfolio = ""
                    },
                    enabled = verifyReason.trim().length >= 5
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PreferenceSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

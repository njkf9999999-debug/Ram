package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ChatAndCommunityRepository
import com.example.data.firebase.FeedAndContentRepository
import com.example.data.firebase.ProfileAndSocialRepository
import com.example.data.model.ChatMessage
import com.example.data.model.Comment
import com.example.data.model.CommunityGroup
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.GroupMember
import com.example.data.model.GroupPost
import com.example.data.model.NotificationItem
import com.example.data.model.Post
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.Report
import com.example.data.model.SavedCollection
import com.example.data.model.SavedItem
import com.example.data.model.SocialLink
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.VerificationRequest
import com.example.data.network.NetworkMonitor
import com.example.data.prefs.UserPreferences
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LinkupViewModel(
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val profileRepo: ProfileAndSocialRepository,
    private val feedRepo: FeedAndContentRepository,
    private val chatRepo: ChatAndCommunityRepository,
    private val prefs: UserPreferences,
    networkMonitor: NetworkMonitor
) : ViewModel() {

    val isAdmin: Boolean = profileRepo.isCurrentUserAdmin()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val themeMode: StateFlow<ThemeMode> = prefs.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.SYSTEM)

    val language: StateFlow<String> = prefs.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "en")

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val myProfileState: StateFlow<UiState<PublicProfile?>> = profileRepo.observePublicProfile(currentUserId)
        .toUiState("Failed to load profile")

    val privateUserState: StateFlow<UiState<PrivateUser?>> = profileRepo.observePrivateUser(currentUserId)
        .toUiState("Failed to load settings")

    val discoverProfilesState: StateFlow<UiState<List<PublicProfile>>> = profileRepo.observeDiscoverableProfiles()
        .toUiState("Failed to load creators")

    val mySocialLinksState: StateFlow<UiState<List<SocialLink>>> = profileRepo.observeSocialLinks(currentUserId)
        .toUiState("Failed to load Link Hub")

    val followingIds: StateFlow<Set<String>> = profileRepo.observeFollowingIds()
        .catch { handleFlowCatch(it, "followingIds"); emit(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val followerIds: StateFlow<Set<String>> = profileRepo.observeFollowerIds()
        .catch { handleFlowCatch(it, "followerIds"); emit(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val incomingRequests: StateFlow<List<FriendRequest>> = profileRepo.observeIncomingFriendRequests()
        .catch { handleFlowCatch(it, "incomingRequests"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val outgoingRequests: StateFlow<List<FriendRequest>> = profileRepo.observeOutgoingFriendRequests()
        .catch { handleFlowCatch(it, "outgoingRequests"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val friendships: StateFlow<List<Friendship>> = profileRepo.observeFriendships()
        .catch { handleFlowCatch(it, "friendships"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<NotificationItem>> = profileRepo.observeNotifications()
        .catch { handleFlowCatch(it, "notifications"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val feedPostsState: StateFlow<UiState<List<Post>>> = feedRepo.observePublicFeed(30L)
        .toUiState("Failed to load feed")

    val myPosts: StateFlow<List<Post>> = feedRepo.observeUserPosts(currentUserId)
        .catch { handleFlowCatch(it, "myPosts"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _extraPagedPosts = MutableStateFlow<List<Post>>(emptyList())
    val extraPagedPosts: StateFlow<List<Post>> = _extraPagedPosts.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _hasMorePosts = MutableStateFlow(true)
    val hasMorePosts: StateFlow<Boolean> = _hasMorePosts.asStateFlow()

    val activeStories: StateFlow<List<Story>> = feedRepo.observeActiveStories()
        .catch { handleFlowCatch(it, "stories"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val savedCollections: StateFlow<List<SavedCollection>> = feedRepo.observeCollections()
        .catch { handleFlowCatch(it, "collections"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val savedItems: StateFlow<List<SavedItem>> = feedRepo.observeSavedItems()
        .catch { handleFlowCatch(it, "savedItems"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversationsState: StateFlow<UiState<List<Conversation>>> = chatRepo.observeConversations()
        .toUiState("Failed to load conversations")

    val groupsState: StateFlow<UiState<List<CommunityGroup>>> = chatRepo.observeGroups()
        .toUiState("Failed to load communities")

    val myVerificationRequest: StateFlow<VerificationRequest?> = chatRepo.observeMyVerificationRequest()
        .catch { handleFlowCatch(it, "verificationReq"); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val adminReports: StateFlow<List<Report>> = if (isAdmin) {
        chatRepo.observeAllReports()
            .catch { handleFlowCatch(it, "adminReports"); emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    } else {
        MutableStateFlow(emptyList())
    }

    val adminVerificationRequests: StateFlow<List<VerificationRequest>> = if (isAdmin) {
        chatRepo.observeAllVerificationRequests()
            .catch { handleFlowCatch(it, "adminVerifications"); emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    } else {
        MutableStateFlow(emptyList())
    }

    // Active inspection targets
    private val _selectedProfileId = MutableStateFlow<String?>(null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedProfile: StateFlow<PublicProfile?> = _selectedProfileId
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) flowOf(null) else profileRepo.observePublicProfile(uid)
        }
        .catch { handleFlowCatch(it, "selectedProfile"); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedProfileLinks: StateFlow<List<SocialLink>> = _selectedProfileId
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) flowOf(emptyList()) else profileRepo.observeSocialLinks(uid)
        }
        .catch { handleFlowCatch(it, "selectedProfileLinks"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedProfilePosts: StateFlow<List<Post>> = _selectedProfileId
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) flowOf(emptyList()) else feedRepo.observeUserPosts(uid)
        }
        .catch { handleFlowCatch(it, "selectedProfilePosts"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList()) else chatRepo.observeMessages(convId)
        }
        .catch { handleFlowCatch(it, "activeMessages"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activePostIdForComments = MutableStateFlow<String?>(null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val activeComments: StateFlow<List<Comment>> = _activePostIdForComments
        .flatMapLatest { postId ->
            if (postId.isNullOrBlank()) flowOf(emptyList()) else feedRepo.observeComments(postId)
        }
        .catch { handleFlowCatch(it, "activeComments"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeGroupId = MutableStateFlow<String?>(null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val activeGroupMembers: StateFlow<List<GroupMember>> = _activeGroupId
        .flatMapLatest { groupId ->
            if (groupId.isNullOrBlank()) flowOf(emptyList()) else chatRepo.observeGroupMembers(groupId)
        }
        .catch { handleFlowCatch(it, "activeGroupMembers"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeGroupPosts: StateFlow<List<GroupPost>> = _activeGroupId
        .flatMapLatest { groupId ->
            if (groupId.isNullOrBlank()) flowOf(emptyList()) else chatRepo.observeGroupPosts(groupId)
        }
        .catch { handleFlowCatch(it, "activeGroupPosts"); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            profileRepo.ensurePrivateUser(currentUserEmail)
        }
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefs.setThemeMode(mode)
            profileRepo.updateUserPreferences(themeMode = mode.name)
        }
    }

    fun setLanguage(langCode: String) {
        viewModelScope.launch {
            prefs.setLanguage(langCode)
            profileRepo.updateUserPreferences(language = langCode)
        }
    }

    suspend fun createInitialProfile(
        username: String,
        displayName: String,
        bio: String,
        category: String,
        avatarData: String
    ): Result<Unit> = profileRepo.createProfile(username, displayName, bio, category, avatarData)

    fun updateProfile(
        displayName: String,
        bio: String,
        category: String,
        accentColorHex: String,
        privateAccount: Boolean,
        allowMessagesFrom: String,
        avatarData: String?,
        coverData: String?
    ) {
        viewModelScope.launch {
            profileRepo.updateProfile(
                displayName, bio, category, accentColorHex, privateAccount, allowMessagesFrom, avatarData, coverData
            ).onSuccess { showMessage("Profile updated") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to update profile") }
        }
    }

    fun updateNotificationPrefs(
        notifyLikes: Boolean,
        notifyComments: Boolean,
        notifyFollows: Boolean,
        notifyMessages: Boolean,
        lastSeenEnabled: Boolean
    ) {
        viewModelScope.launch {
            profileRepo.updateUserPreferences(
                notifyLikes = notifyLikes,
                notifyComments = notifyComments,
                notifyFollows = notifyFollows,
                notifyMessages = notifyMessages,
                lastSeenEnabled = lastSeenEnabled
            ).onSuccess { showMessage("Preferences saved") }
        }
    }

    fun loadMorePosts() {
        if (_isLoadingMore.value || !_hasMorePosts.value) return
        val currentList = (feedPostsState.value as? UiState.Success)?.data.orEmpty() + _extraPagedPosts.value
        val lastTimestamp = currentList.lastOrNull()?.createdAt ?: return
        _isLoadingMore.value = true
        viewModelScope.launch {
            feedRepo.fetchPublicPostsPage(pageSize = 15L, lastCreatedAt = lastTimestamp)
                .onSuccess { page ->
                    val existingIds = currentList.map { it.id }.toSet()
                    val fresh = page.filter { it.id !in existingIds }
                    _extraPagedPosts.value = _extraPagedPosts.value + fresh
                    if (page.size < 15) _hasMorePosts.value = false
                }
                .onFailure {
                    _hasMorePosts.value = false
                }
            _isLoadingMore.value = false
        }
    }

    suspend fun createPost(
        author: PublicProfile,
        postType: String,
        caption: String,
        mediaData: String = "",
        linkUrl: String = "",
        linkPlatform: String = "",
        linkTitle: String = "",
        linkDescription: String = "",
        linkThumbnail: String = "",
        linkChannelName: String = "",
        hashtags: List<String> = emptyList(),
        mentions: List<String> = emptyList(),
        visibility: String = "PUBLIC",
        pollQuestion: String = "",
        pollOptions: List<String> = emptyList()
    ): Result<String> {
        val result = feedRepo.createPost(
            author, postType, caption, mediaData, linkUrl, linkPlatform,
            linkTitle, linkDescription, linkThumbnail, linkChannelName,
            hashtags, mentions, visibility, pollQuestion, pollOptions
        )
        result.onSuccess { showMessage("Post published!") }
            .onFailure { showMessage(it.localizedMessage ?: "Failed to publish post") }
        return result
    }

    fun editPost(postId: String, caption: String, visibility: String) {
        viewModelScope.launch {
            feedRepo.updatePostCaption(postId, caption, visibility)
                .onSuccess { showMessage("Post updated") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to update post") }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            feedRepo.deletePost(postId)
                .onSuccess { showMessage("Post deleted") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to delete post") }
        }
    }

    fun toggleLike(post: Post, actor: PublicProfile) {
        viewModelScope.launch {
            feedRepo.toggleLikePost(post)
                .onSuccess { liked ->
                    if (liked && post.authorId != actor.userId) {
                        profileRepo.sendNotification(
                            recipientId = post.authorId,
                            actor = actor,
                            type = "LIKE",
                            targetId = post.id,
                            message = "${actor.displayName} liked your post"
                        )
                    }
                }
                .onFailure { showMessage(it.localizedMessage ?: "Action failed") }
        }
    }

    fun recordPostView(postId: String) {
        viewModelScope.launch { feedRepo.incrementPostView(postId) }
    }

    fun openComments(postId: String?) {
        _activePostIdForComments.value = postId
    }

    fun addComment(post: Post, actor: PublicProfile, text: String) {
        viewModelScope.launch {
            feedRepo.addComment(post, actor, text)
                .onSuccess {
                    if (post.authorId != actor.userId) {
                        profileRepo.sendNotification(
                            recipientId = post.authorId,
                            actor = actor,
                            type = "COMMENT",
                            targetId = post.id,
                            message = "${actor.displayName} commented: ${text.take(60)}"
                        )
                    }
                }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to comment") }
        }
    }

    fun votePoll(post: Post, optionIndex: Int) {
        viewModelScope.launch {
            feedRepo.votePoll(post, optionIndex)
                .onSuccess { showMessage("Vote recorded") }
                .onFailure { showMessage(it.localizedMessage ?: "Already voted or vote failed") }
        }
    }

    fun savePost(post: Post, collectionId: String = "default") {
        viewModelScope.launch {
            feedRepo.savePostToCollection(post, collectionId)
                .onSuccess { showMessage("Saved to collection") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to save") }
        }
    }

    fun createSavedCollection(name: String) {
        viewModelScope.launch {
            feedRepo.createCollection(name)
                .onSuccess { showMessage("Collection \"$name\" created") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to create collection") }
        }
    }

    fun removeSavedItem(saveId: String) {
        viewModelScope.launch {
            feedRepo.removeSavedItem(saveId)
                .onSuccess { showMessage("Removed from saved") }
        }
    }

    suspend fun createStory(
        author: PublicProfile,
        mediaData: String,
        mediaType: String,
        caption: String,
        visibility: String
    ): Result<Unit> {
        val res = feedRepo.createStory(author, mediaData, mediaType, caption, visibility)
        res.onSuccess { showMessage("Story posted (24h)") }
            .onFailure { showMessage(it.localizedMessage ?: "Failed to post story") }
        return res
    }

    fun viewStory(story: Story) {
        viewModelScope.launch { feedRepo.recordStoryView(story) }
    }

    fun reactToStory(story: Story, actor: PublicProfile) {
        viewModelScope.launch {
            feedRepo.reactToStory(story.id)
                .onSuccess {
                    if (story.authorId != actor.userId) {
                        profileRepo.sendNotification(
                            recipientId = story.authorId,
                            actor = actor,
                            type = "STORY_REACTION",
                            targetId = story.id,
                            message = "${actor.displayName} reacted to your story"
                        )
                    }
                    showMessage("Reacted to story")
                }
        }
    }

    // --- PROFILE & SOCIAL ---
    fun inspectProfile(userId: String?) {
        _selectedProfileId.value = userId
        if (!userId.isNullOrBlank() && userId != currentUserId) {
            viewModelScope.launch { profileRepo.recordProfileVisit(userId) }
        }
    }

    fun toggleFollow(target: PublicProfile, actor: PublicProfile) {
        val isFollowing = followingIds.value.contains(target.userId)
        viewModelScope.launch {
            profileRepo.toggleFollow(target, actor, isFollowing)
                .onSuccess { showMessage(if (isFollowing) "Unfollowed @${target.username}" else "Following @${target.username}") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to update follow") }
        }
    }

    fun sendFriendRequest(actor: PublicProfile, target: PublicProfile) {
        viewModelScope.launch {
            profileRepo.sendFriendRequest(actor, target)
                .onSuccess { showMessage("Friend request sent to @${target.username}") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to send request") }
        }
    }

    fun acceptFriendRequest(request: FriendRequest, actor: PublicProfile) {
        viewModelScope.launch {
            profileRepo.acceptFriendRequest(request, actor)
                .onSuccess { showMessage("You and @${request.fromUsername} are now friends") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to accept") }
        }
    }

    fun rejectOrCancelFriendRequest(requestId: String) {
        viewModelScope.launch {
            profileRepo.rejectOrCancelFriendRequest(requestId)
                .onSuccess { showMessage("Request removed") }
        }
    }

    fun removeFriend(friendUserId: String) {
        viewModelScope.launch {
            profileRepo.removeFriend(friendUserId)
                .onSuccess { showMessage("Friend removed") }
        }
    }

    fun blockUser(targetUid: String) {
        viewModelScope.launch {
            profileRepo.blockUser(targetUid)
                .onSuccess { showMessage("User blocked") }
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            profileRepo.unblockUser(targetUid)
                .onSuccess { showMessage("User unblocked") }
        }
    }

    fun muteUser(targetUid: String) {
        viewModelScope.launch {
            profileRepo.muteUser(targetUid)
                .onSuccess { showMessage("User muted") }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { profileRepo.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        val unread = notifications.value.filter { !it.read }
        if (unread.isEmpty()) return
        viewModelScope.launch {
            unread.forEach { profileRepo.markNotificationRead(it.id) }
        }
    }

    // --- LINK HUB ---
    fun addSocialLink(platform: String, title: String, url: String, orderIndex: Long) {
        viewModelScope.launch {
            profileRepo.addSocialLink(platform, title, url, orderIndex)
                .onSuccess { showMessage("Link added to Link Hub") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to add link") }
        }
    }

    fun updateSocialLink(linkId: String, platform: String, title: String, url: String, orderIndex: Long) {
        viewModelScope.launch {
            profileRepo.updateSocialLink(linkId, platform, title, url, orderIndex)
                .onSuccess { showMessage("Link updated") }
        }
    }

    fun swapSocialLinkOrder(first: SocialLink, second: SocialLink, firstNewIndex: Long, secondNewIndex: Long) {
        viewModelScope.launch {
            profileRepo.updateSocialLink(
                first.id, first.platform, first.title, first.url, firstNewIndex.coerceIn(0L, 200L)
            )
            profileRepo.updateSocialLink(
                second.id, second.platform, second.title, second.url, secondNewIndex.coerceIn(0L, 200L)
            )
        }
    }

    fun deleteSocialLink(linkId: String) {
        viewModelScope.launch {
            profileRepo.deleteSocialLink(linkId)
                .onSuccess { showMessage("Link removed") }
        }
    }

    fun recordLinkClick(ownerId: String, linkId: String) {
        viewModelScope.launch { profileRepo.recordLinkClick(ownerId, linkId) }
    }

    // --- CHAT ---
    fun openConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
        if (conversationId != null) {
            val conv = (conversationsState.value as? UiState.Success)?.data?.firstOrNull { it.id == conversationId }
            if (conv != null) {
                viewModelScope.launch { chatRepo.markConversationRead(conv) }
            }
        }
    }

    fun startDirectChat(me: PublicProfile, other: PublicProfile, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            chatRepo.getOrCreateDirectConversation(me, other)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    onOpened(convId)
                }
                .onFailure { showMessage(it.localizedMessage ?: "Unable to start chat") }
        }
    }

    fun createGroupChat(title: String, members: List<PublicProfile>, me: PublicProfile, groupId: String = "", onOpened: (String) -> Unit) {
        viewModelScope.launch {
            chatRepo.createGroupConversation(title, members, me, groupId)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    onOpened(convId)
                }
                .onFailure { showMessage(it.localizedMessage ?: "Unable to create group chat") }
        }
    }

    fun sendChatMessage(
        conversation: Conversation,
        sender: PublicProfile,
        text: String,
        mediaData: String = "",
        voiceDurationSec: Long = 0L,
        replyTo: ChatMessage? = null
    ) {
        viewModelScope.launch {
            chatRepo.sendMessage(conversation, sender, text, mediaData, voiceDurationSec, replyTo)
                .onFailure { showMessage(it.localizedMessage ?: "Message failed") }
        }
    }

    fun toggleMessageReaction(conversationId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch { chatRepo.toggleMessageReaction(conversationId, message, emoji) }
    }

    fun setTyping(conversation: Conversation, isTyping: Boolean) {
        viewModelScope.launch { chatRepo.setTypingStatus(conversation, isTyping) }
    }

    // --- COMMUNITIES / GROUPS ---
    fun openGroup(groupId: String?) {
        _activeGroupId.value = groupId
    }

    fun createGroup(owner: PublicProfile, name: String, description: String, category: String, privacy: String, coverData: String) {
        viewModelScope.launch {
            chatRepo.createGroup(owner, name, description, category, privacy, coverData)
                .onSuccess { showMessage("Community \"$name\" created") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to create community") }
        }
    }

    fun joinGroup(group: CommunityGroup, me: PublicProfile) {
        viewModelScope.launch {
            chatRepo.joinOrRequestGroup(group, me)
                .onSuccess {
                    showMessage(if (group.privacy == "PUBLIC") "Joined ${group.name}" else "Join request sent")
                }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to join") }
        }
    }

    fun approveGroupMember(groupId: String, userId: String) {
        viewModelScope.launch {
            chatRepo.approveGroupMember(groupId, userId)
                .onSuccess { showMessage("Member approved") }
        }
    }

    fun createGroupPost(groupId: String, author: PublicProfile, text: String, mediaData: String = "") {
        viewModelScope.launch {
            chatRepo.createGroupPost(groupId, author, text, mediaData)
                .onSuccess { showMessage("Posted to community") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to post") }
        }
    }

    // --- REPORTS, VERIFICATION & ADMIN ---
    fun submitReport(targetType: String, targetId: String, reason: String, details: String) {
        viewModelScope.launch {
            chatRepo.submitReport(targetType, targetId, reason, details)
                .onSuccess { showMessage("Report submitted to moderators") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to submit report") }
        }
    }

    fun submitVerificationRequest(profile: PublicProfile, category: String, reason: String, portfolioUrl: String) {
        viewModelScope.launch {
            chatRepo.submitVerificationRequest(profile, category, reason, portfolioUrl)
                .onSuccess { showMessage("Verification request submitted") }
                .onFailure { showMessage(it.localizedMessage ?: "Failed to submit request") }
        }
    }

    fun moderateReport(reportId: String, status: String) {
        viewModelScope.launch {
            chatRepo.updateReportStatus(reportId, status)
                .onSuccess { showMessage("Report marked $status") }
        }
    }

    fun moderateVerification(userId: String, status: String, verifiedBadge: Boolean) {
        viewModelScope.launch {
            chatRepo.moderateVerification(userId, status, verifiedBadge)
                .onSuccess { showMessage("Creator verification updated: $status") }
        }
    }

    private fun <T> Flow<T>.toUiState(defaultError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, defaultError, rootError)
                emit(UiState.Error(rootError.message ?: defaultError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private fun handleFlowCatch(error: Throwable, streamName: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Error in stream $streamName", firestoreError ?: error)
    }

    private companion object {
        const val TAG = "LinkupVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

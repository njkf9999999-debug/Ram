package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PostType {
    PHOTO, VIDEO, TEXT, LINK, POLL, REEL;
    companion object {
        fun from(raw: String?): PostType = entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class PostVisibility {
    PUBLIC, FOLLOWERS, FRIENDS, PRIVATE;
    companion object {
        fun from(raw: String?): PostVisibility = entries.firstOrNull { it.name == raw } ?: PUBLIC
    }
}

enum class LinkPlatform(val label: String) {
    YOUTUBE("YouTube"),
    INSTAGRAM("Instagram"),
    FACEBOOK("Facebook"),
    TELEGRAM("Telegram"),
    TIKTOK("TikTok"),
    X("X"),
    PINTEREST("Pinterest"),
    WEBSITE("Website"),
    OTHER("Link");

    companion object {
        fun from(raw: String?): LinkPlatform = entries.firstOrNull { it.name == raw } ?: WEBSITE
    }
}

enum class AllowMessagesFrom {
    EVERYONE, FOLLOWERS, FRIENDS;
    companion object {
        fun from(raw: String?): AllowMessagesFrom = entries.firstOrNull { it.name == raw } ?: EVERYONE
    }
}

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarData: String = "",
    val coverData: String = "",
    val category: String = "Creator",
    val accentColorHex: String = "#06B6D4",
    val verified: Boolean = false,
    val privateAccount: Boolean = false,
    val discoverable: Boolean = true,
    val allowMessagesFrom: String = "EVERYONE",
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val friendsCount: Long = 0L,
    val profileVisitsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val themeMode: String = "SYSTEM",
    val language: String = "en",
    val notifyLikes: Boolean = true,
    val notifyComments: Boolean = true,
    val notifyFollows: Boolean = true,
    val notifyMessages: Boolean = true,
    val lastSeenEnabled: Boolean = true,
    val online: Boolean = true,
    val blockedUserIds: List<String> = emptyList(),
    val mutedUserIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialLink(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = "WEBSITE",
    val title: String = "",
    val url: String = "",
    val orderIndex: Long = 0L,
    val clicksCount: Long = 0L,
    val discoverable: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatar: String = "",
    val authorVerified: Boolean = false,
    val postType: String = "TEXT",
    val caption: String = "",
    val mediaData: String = "",
    val linkUrl: String = "",
    val linkPlatform: String = "",
    val linkTitle: String = "",
    val linkDescription: String = "",
    val linkThumbnail: String = "",
    val linkChannelName: String = "",
    val linkChannelAvatar: String = "",
    val hashtags: List<String> = emptyList(),
    val mentions: List<String> = emptyList(),
    val visibility: String = "PUBLIC",
    val groupId: String = "",
    val pollQuestion: String = "",
    val pollOptions: List<String> = emptyList(),
    val pollVoteCounts: List<Long> = emptyList(),
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val viewsCount: Long = 0L,
    val savesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Comment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatar: String = "",
    val text: String = "",
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Follow(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followingId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUserId: String = "",
    val fromName: String = "",
    val fromUsername: String = "",
    val fromAvatar: String = "",
    val toUserId: String = "",
    val toName: String = "",
    val toUsername: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val userIds: List<String> = emptyList(),
    val userA: String = "",
    val userB: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val groupChat: Boolean = false,
    val title: String = "",
    val groupId: String = "",
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val memberNames: Map<String, String> = emptyMap(),
    val memberAvatars: Map<String, String> = emptyMap(),
    val unreadCounts: Map<String, Long> = emptyMap(),
    val typingUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val mediaData: String = "",
    val voiceDurationSec: Long = 0L,
    val replyToMessageId: String = "",
    val replyToText: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatar: String = "",
    val mediaData: String = "",
    val mediaType: String = "PHOTO",
    val caption: String = "",
    val visibility: String = "PUBLIC",
    val viewCount: Long = 0L,
    val viewerUids: List<String> = emptyList(),
    val reactionsCount: Long = 0L,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val coverData: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val category: String = "Creator",
    val privacy: String = "PUBLIC",
    val discoverable: Boolean = true,
    val membersCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupMember(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val role: String = "MEMBER",
    val status: String = "ACTIVE",
    @ServerTimestamp val joinedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupPost(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val text: String = "",
    val mediaData: String = "",
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedCollection(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val collectionId: String = "default",
    val itemType: String = "POST",
    val targetId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val thumbnail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorAvatar: String = "",
    val type: String = "LIKE",
    val targetId: String = "",
    val message: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Report(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "POST",
    val targetId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerificationRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val category: String = "",
    val reason: String = "",
    val portfolioUrl: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class LinkPreviewMetadata(
    val normalizedUrl: String,
    val platform: LinkPlatform,
    val title: String,
    val description: String,
    val thumbnailUrl: String,
    val channelName: String,
    val channelAvatar: String,
    val metadataFetched: Boolean
)

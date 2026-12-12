package com.example.data.firebase

import com.example.data.model.ChatMessage
import com.example.data.model.CommunityGroup
import com.example.data.model.Conversation
import com.example.data.model.GroupMember
import com.example.data.model.GroupPost
import com.example.data.model.PublicProfile
import com.example.data.model.Report
import com.example.data.model.VerificationRequest
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class AdminPlatformStats(
    val totalUsers: Int = 0,
    val totalPosts: Int = 0,
    val totalVideos: Int = 0,
    val totalLinks: Int = 0,
    val totalGroups: Int = 0,
    val pendingReports: Int = 0,
    val pendingVerifications: Int = 0
)

class ChatAndCommunityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- REAL-TIME CHAT ---
    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("conversations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "conversations", uid)
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectConversation(
        me: PublicProfile,
        other: PublicProfile
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val pair = listOf(uid, other.userId).sorted()
        val convId = "dm_${pair[0]}_${pair[1]}"
        return try {
            val ref = db.collection("conversations").document(convId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "memberUids" to pair,
                    "groupChat" to false,
                    "title" to "",
                    "lastMessage" to "Started a conversation",
                    "lastSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "memberNames" to mapOf(uid to me.displayName, other.userId to other.displayName),
                    "memberAvatars" to mapOf(uid to me.avatarData, other.userId to other.avatarData),
                    "unreadCounts" to mapOf(uid to 0L, other.userId to 0L),
                    "typingUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun createGroupConversation(
        title: String,
        memberProfiles: List<PublicProfile>,
        me: PublicProfile,
        groupId: String = ""
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val allMembers = (memberProfiles + me).distinctBy { it.userId }.take(50)
        if (allMembers.size < 2) {
            return Result.failure(IllegalArgumentException("Select at least one other member for group chat"))
        }
        return try {
            val docId = if (groupId.isNotBlank()) "grp_$groupId" else db.collection("conversations").document().id
            val ref = db.collection("conversations").document(docId)
            val existing = ref.get().await()
            if (existing.exists()) return Result.success(docId)

            val memberUids = allMembers.map { it.userId }
            val namesMap = allMembers.associate { it.userId to it.displayName }
            val avatarsMap = allMembers.associate { it.userId to it.avatarData }
            val unreadMap = allMembers.associate { it.userId to 0L }

            val payload = mutableMapOf<String, Any>(
                "memberUids" to memberUids,
                "groupChat" to true,
                "title" to title.trim().ifBlank { "Group Chat" }.take(100),
                "lastMessage" to "${me.displayName} created the group chat",
                "lastSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "memberNames" to namesMap,
                "memberAvatars" to avatarsMap,
                "unreadCounts" to unreadMap,
                "typingUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (groupId.isNotBlank()) payload["groupId"] = groupId
            ref.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(e)
        }
    }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "conversations/$conversationId/messages", uid)
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        conversation: Conversation,
        sender: PublicProfile,
        text: String,
        mediaData: String = "",
        voiceDurationSec: Long = 0L,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanText = text.trim().take(2000)
        if (cleanText.isBlank() && mediaData.isBlank() && voiceDurationSec <= 0L) {
            return Result.failure(IllegalArgumentException("Message cannot be empty"))
        }
        return try {
            val convRef = db.collection("conversations").document(conversation.id)
            val msgRef = convRef.collection("messages").document()
            val payload = mutableMapOf<String, Any>(
                "conversationId" to conversation.id,
                "memberUids" to conversation.memberUids,
                "senderId" to uid,
                "senderName" to sender.displayName.take(60),
                "text" to cleanText,
                "reactions" to emptyMap<String, String>(),
                "readBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (mediaData.isNotBlank()) payload["mediaData"] = mediaData
            if (voiceDurationSec > 0L) payload["voiceDurationSec"] = voiceDurationSec.coerceAtMost(600L)
            if (replyTo != null) {
                payload["replyToMessageId"] = replyTo.id
                payload["replyToText"] = replyTo.text.ifBlank { "[Media]" }.take(200)
            }

            val updatedUnread = conversation.unreadCounts.toMutableMap()
            conversation.memberUids.forEach { memberUid ->
                updatedUnread[memberUid] = if (memberUid == uid) 0L else (updatedUnread[memberUid] ?: 0L) + 1L
            }

            val summaryText = when {
                voiceDurationSec > 0L -> "Voice message (${voiceDurationSec}s)"
                mediaData.isNotBlank() && cleanText.isBlank() -> "Sent a photo"
                else -> cleanText
            }.take(500)

            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                convRef,
                mapOf(
                    "lastMessage" to summaryText,
                    "lastSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to updatedUnread,
                    "typingUids" to conversation.typingUids.filter { it != uid },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/${conversation.id}/messages")
            Result.failure(e)
        }
    }

    suspend fun toggleMessageReaction(conversationId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val updated = message.reactions.toMutableMap()
            if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
            db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)
                .update(mapOf("reactions" to updated))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversation: Conversation): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if ((conversation.unreadCounts[uid] ?: 0L) == 0L) return Result.success(Unit)
        return try {
            val updated = conversation.unreadCounts.toMutableMap()
            updated[uid] = 0L
            db.collection("conversations").document(conversation.id)
                .update(
                    mapOf(
                        "unreadCounts" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setTypingStatus(conversation: Conversation, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val current = conversation.typingUids.toMutableSet()
            if (isTyping) current.add(uid) else current.remove(uid)
            db.collection("conversations").document(conversation.id)
                .update(
                    mapOf(
                        "typingUids" to current.toList().take(20),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- COMMUNITIES & GROUPS ---
    fun observeGroups(): Flow<List<CommunityGroup>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("groups")
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CommunityGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.membersCount }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "groups", uid)
                    throw error
                }
        )
    }

    suspend fun createGroup(
        owner: PublicProfile,
        name: String,
        description: String,
        category: String,
        privacy: String,
        coverData: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = name.trim().take(80)
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Group name must be at least 2 characters"))
        return try {
            val groupRef = db.collection("groups").document()
            val memberRef = groupRef.collection("members").document(uid)
            val groupPayload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "description" to description.trim().take(500),
                "ownerId" to uid,
                "ownerName" to owner.displayName.take(60),
                "category" to category.ifBlank { "Creator" }.take(40),
                "privacy" to privacy,
                "discoverable" to true,
                "membersCount" to 1L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (coverData.isNotBlank()) groupPayload["coverData"] = coverData

            val memberPayload = mapOf(
                "groupId" to groupRef.id,
                "userId" to uid,
                "username" to owner.username.take(30),
                "displayName" to owner.displayName.take(60),
                "role" to "ADMIN",
                "status" to "ACTIVE",
                "joinedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(groupRef, groupPayload)
            batch.set(memberRef, memberPayload)
            batch.commit().await()
            Result.success(groupRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "groups")
            Result.failure(e)
        }
    }

    fun observeGroupMembers(groupId: String): Flow<List<GroupMember>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("groups").document(groupId).collection("members")
                .whereEqualTo("groupId", groupId)
                .snapshots()
                .map { snap -> snap.toObjects(GroupMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "groups/$groupId/members", uid)
                    throw error
                }
        )
    }

    suspend fun joinOrRequestGroup(group: CommunityGroup, me: PublicProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val status = if (group.privacy == "PUBLIC") "ACTIVE" else "PENDING"
        return try {
            val memberRef = db.collection("groups").document(group.id).collection("members").document(uid)
            val batch = db.batch()
            batch.set(
                memberRef,
                mapOf(
                    "groupId" to group.id,
                    "userId" to uid,
                    "username" to me.username.take(30),
                    "displayName" to me.displayName.take(60),
                    "role" to "MEMBER",
                    "status" to status,
                    "joinedAt" to FieldValue.serverTimestamp()
                )
            )
            if (status == "ACTIVE") {
                batch.update(
                    db.collection("groups").document(group.id),
                    mapOf("membersCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "groups/${group.id}/members/$uid")
            Result.failure(e)
        }
    }

    suspend fun approveGroupMember(groupId: String, userId: String): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("groups").document(groupId).collection("members").document(userId),
                mapOf("status" to "ACTIVE")
            )
            batch.update(
                db.collection("groups").document(groupId),
                mapOf("membersCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "groups/$groupId/members/$userId")
            Result.failure(e)
        }
    }

    fun observeGroupPosts(groupId: String): Flow<List<GroupPost>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("groups").document(groupId).collection("posts")
                .whereEqualTo("groupId", groupId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GroupPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "groups/$groupId/posts", uid)
                    throw error
                }
        )
    }

    suspend fun createGroupPost(groupId: String, author: PublicProfile, text: String, mediaData: String = ""): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanText = text.trim().take(2000)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Post text cannot be empty"))
        return try {
            val ref = db.collection("groups").document(groupId).collection("posts").document()
            val payload = mutableMapOf<String, Any>(
                "groupId" to groupId,
                "authorId" to uid,
                "authorName" to author.displayName.take(60),
                "authorUsername" to author.username.take(30),
                "text" to cleanText,
                "likesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (mediaData.isNotBlank()) payload["mediaData"] = mediaData
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "groups/$groupId/posts")
            Result.failure(e)
        }
    }

    // --- REPORTS, VERIFICATION & ADMIN ---
    suspend fun submitReport(targetType: String, targetId: String, reason: String, details: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val ref = db.collection("reports").document()
            val payload = mutableMapOf<String, Any>(
                "reporterId" to uid,
                "targetType" to targetType,
                "targetId" to targetId.take(128),
                "reason" to reason.trim().ifBlank { "Inappropriate content" }.take(100),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (details.isNotBlank()) payload["details"] = details.trim().take(500)
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    fun observeMyVerificationRequest(): Flow<VerificationRequest?> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("verification_requests").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(VerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.GET, "verification_requests/$uid", uid)
                    throw error
                }
        )
    }

    suspend fun submitVerificationRequest(
        profile: PublicProfile,
        category: String,
        reason: String,
        portfolioUrl: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanReason = reason.trim().take(500)
        if (cleanReason.length < 5) return Result.failure(IllegalArgumentException("Please provide at least 5 characters explaining your verification request"))
        return try {
            val ref = db.collection("verification_requests").document(uid)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "username" to profile.username.take(30),
                "displayName" to profile.displayName.take(60),
                "category" to category.ifBlank { profile.category }.take(40),
                "reason" to cleanReason,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (portfolioUrl.isNotBlank()) payload["portfolioUrl"] = portfolioUrl.trim().take(500)
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "verification_requests/$uid")
            Result.failure(e)
        }
    }

    fun observeAllReports(): Flow<List<Report>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Report::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "reports", uid)
                    throw error
                }
        )
    }

    fun observeAllVerificationRequests(): Flow<List<VerificationRequest>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("verification_requests")
                .snapshots()
                .map { snap ->
                    snap.toObjects(VerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "verification_requests", uid)
                    throw error
                }
        )
    }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("reports").document(reportId).update(
                mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
            Result.failure(e)
        }
    }

    suspend fun moderateVerification(userId: String, status: String, verifiedBadge: Boolean): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            val reqRef = db.collection("verification_requests").document(userId)
            val reqSnap = reqRef.get().await()
            if (reqSnap.exists()) {
                batch.update(reqRef, mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.update(
                db.collection("public_profiles").document(userId),
                mapOf("verified" to verifiedBadge, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "verification_requests/$userId")
            Result.failure(e)
        }
    }

    suspend fun fetchAdminStats(
        profilesCount: Int,
        postsCount: Int,
        videosCount: Int,
        linksCount: Int,
        groupsCount: Int,
        pendingReports: Int,
        pendingVerifications: Int
    ): AdminPlatformStats = AdminPlatformStats(
        totalUsers = profilesCount,
        totalPosts = postsCount,
        totalVideos = videosCount,
        totalLinks = linksCount,
        totalGroups = groupsCount,
        pendingReports = pendingReports,
        pendingVerifications = pendingVerifications
    )

    private fun logStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}

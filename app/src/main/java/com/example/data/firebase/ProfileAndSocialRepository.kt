package com.example.data.firebase

import com.example.data.model.Follow
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.NotificationItem
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.SocialLink
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ProfileAndSocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals("njkf9999999@gmail.com", ignoreCase = true)
    }

    fun observePublicProfile(userId: String): Flow<PublicProfile?> = flow {
        val uid = requireUserId()
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "public_profiles/$userId"
        emitAll(
            db.collection("public_profiles").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeDiscoverableProfiles(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"
        emitAll(
            db.collection("public_profiles")
                .whereEqualTo("discoverable", true)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.followersCount }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observePrivateUser(userId: String): Flow<PrivateUser?> = flow {
        val uid = requireUserId()
        if (uid != userId) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(PrivateUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensurePrivateUser(email: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to email.take(160),
                    "themeMode" to "SYSTEM",
                    "language" to "en",
                    "notifyLikes" to true,
                    "notifyComments" to true,
                    "notifyFollows" to true,
                    "notifyMessages" to true,
                    "lastSeenEnabled" to true,
                    "online" to true,
                    "blockedUserIds" to emptyList<String>(),
                    "mutedUserIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                ref.update(
                    mapOf(
                        "online" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun isUsernameAvailable(rawUsername: String): Result<Boolean> {
        val clean = rawUsername.trim().lowercase()
        if (!clean.matches(Regex("^[a-z0-9_]{3,30}$"))) {
            return Result.failure(IllegalArgumentException("Username must be 3-30 lowercase letters, numbers, or underscores."))
        }
        return try {
            requireUserId()
            val doc = db.collection("usernames").document(clean).get().await()
            val ownerId = doc.getString("userId")
            Result.success(!doc.exists() || ownerId == auth.currentUser?.uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "usernames/$clean")
            Result.failure(e)
        }
    }

    suspend fun createProfile(
        username: String,
        displayName: String,
        bio: String,
        category: String,
        avatarData: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanUsername = username.trim().lowercase()
        if (!cleanUsername.matches(Regex("^[a-z0-9_]{3,30}$"))) {
            return Result.failure(IllegalArgumentException("Username must be 3-30 lowercase letters, numbers, or _"))
        }
        val cleanName = displayName.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Display name is required"))
        }
        return try {
            val usernameRef = db.collection("usernames").document(cleanUsername)
            val existingUsername = usernameRef.get().await()
            if (existingUsername.exists() && existingUsername.getString("userId") != uid) {
                return Result.failure(IllegalStateException("Username @$cleanUsername is already taken"))
            }

            val profileRef = db.collection("public_profiles").document(uid)
            val batch = db.batch()
            if (!existingUsername.exists()) {
                batch.set(
                    usernameRef,
                    mapOf(
                        "userId" to uid,
                        "username" to cleanUsername,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "username" to cleanUsername,
                "displayName" to cleanName,
                "bio" to bio.trim().take(300),
                "category" to category.ifBlank { "Creator" }.take(40),
                "accentColorHex" to "#06B6D4",
                "verified" to false,
                "privateAccount" to false,
                "discoverable" to true,
                "allowMessagesFrom" to "EVERYONE",
                "followersCount" to 0L,
                "followingCount" to 0L,
                "friendsCount" to 0L,
                "profileVisitsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarData.isNotBlank()) payload["avatarData"] = avatarData
            batch.set(profileRef, payload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "public_profiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        category: String,
        accentColorHex: String,
        privateAccount: Boolean,
        allowMessagesFrom: String,
        avatarData: String?,
        coverData: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = displayName.trim().take(60)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Display name cannot be blank"))
        val path = "public_profiles/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "bio" to bio.trim().take(300),
                "category" to category.take(40),
                "accentColorHex" to accentColorHex.take(16),
                "privateAccount" to privateAccount,
                "allowMessagesFrom" to allowMessagesFrom,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!avatarData.isNullOrBlank()) updates["avatarData"] = avatarData
            if (!coverData.isNullOrBlank()) updates["coverData"] = coverData
            db.collection("public_profiles").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordProfileVisit(targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (uid == targetUserId || targetUserId.isBlank()) return Result.success(Unit)
        return try {
            db.collection("public_profiles").document(targetUserId)
                .update(mapOf("profileVisitsCount" to FieldValue.increment(1L)))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$targetUserId")
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        themeMode: String? = null,
        language: String? = null,
        notifyLikes: Boolean? = null,
        notifyComments: Boolean? = null,
        notifyFollows: Boolean? = null,
        notifyMessages: Boolean? = null,
        lastSeenEnabled: Boolean? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            themeMode?.let { updates["themeMode"] = it }
            language?.let { updates["language"] = it }
            notifyLikes?.let { updates["notifyLikes"] = it }
            notifyComments?.let { updates["notifyComments"] = it }
            notifyFollows?.let { updates["notifyFollows"] = it }
            notifyMessages?.let { updates["notifyMessages"] = it }
            lastSeenEnabled?.let { updates["lastSeenEnabled"] = it }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun blockUser(targetUid: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (targetUid == uid) return Result.failure(IllegalArgumentException("Cannot block yourself"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "blockedUserIds" to FieldValue.arrayUnion(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "blockedUserIds" to FieldValue.arrayRemove(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun muteUser(targetUid: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "mutedUserIds" to FieldValue.arrayUnion(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- CREATOR LINK HUB ---
    fun observeSocialLinks(targetUserId: String): Flow<List<SocialLink>> = flow {
        val uid = requireUserId()
        val path = "public_profiles/$targetUserId/social_links"
        emitAll(
            db.collection("public_profiles").document(targetUserId)
                .collection("social_links")
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.orderIndex }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addSocialLink(platform: String, title: String, url: String, orderIndex: Long): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanTitle = title.trim().take(80)
        val cleanUrl = url.trim().take(1000)
        if (cleanTitle.isBlank() || cleanUrl.length < 4) {
            return Result.failure(IllegalArgumentException("Title and valid URL are required"))
        }
        return try {
            val docRef = db.collection("public_profiles").document(uid).collection("social_links").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "platform" to platform,
                    "title" to cleanTitle,
                    "url" to cleanUrl,
                    "orderIndex" to orderIndex,
                    "clicksCount" to 0L,
                    "discoverable" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "public_profiles/$uid/social_links")
            Result.failure(e)
        }
    }

    suspend fun updateSocialLink(linkId: String, platform: String, title: String, url: String, orderIndex: Long): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("public_profiles").document(uid)
                .collection("social_links").document(linkId)
                .update(
                    mapOf(
                        "platform" to platform,
                        "title" to title.trim().take(80),
                        "url" to url.trim().take(1000),
                        "orderIndex" to orderIndex,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$uid/social_links/$linkId")
            Result.failure(e)
        }
    }

    suspend fun deleteSocialLink(linkId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("public_profiles").document(uid)
                .collection("social_links").document(linkId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "public_profiles/$uid/social_links/$linkId")
            Result.failure(e)
        }
    }

    suspend fun recordLinkClick(ownerId: String, linkId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("public_profiles").document(ownerId)
                .collection("social_links").document(linkId)
                .update(
                    mapOf(
                        "clicksCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$ownerId/social_links/$linkId")
            Result.failure(e)
        }
    }

    // --- FOLLOWS ---
    fun observeFollowingIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("follows")
                .whereEqualTo("followerId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Follow::class.java).map { it.followingId }.toSet() }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "follows", uid)
                    throw error
                }
        )
    }

    fun observeFollowerIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("follows")
                .whereEqualTo("followingId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Follow::class.java).map { it.followerId }.toSet() }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "follows", uid)
                    throw error
                }
        )
    }

    suspend fun toggleFollow(targetUser: PublicProfile, actor: PublicProfile, isCurrentlyFollowing: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (targetUser.userId == uid) return Result.failure(IllegalArgumentException("Cannot follow yourself"))
        val followId = "${uid}_${targetUser.userId}"
        return try {
            val followRef = db.collection("follows").document(followId)
            val targetRef = db.collection("public_profiles").document(targetUser.userId)
            val myRef = db.collection("public_profiles").document(uid)

            val batch = db.batch()
            if (isCurrentlyFollowing) {
                batch.delete(followRef)
                batch.update(targetRef, mapOf("followersCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp()))
                batch.update(myRef, mapOf("followingCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp()))
            } else {
                batch.set(
                    followRef,
                    mapOf(
                        "followerId" to uid,
                        "followingId" to targetUser.userId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(targetRef, mapOf("followersCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()))
                batch.update(myRef, mapOf("followingCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()

            if (!isCurrentlyFollowing) {
                sendNotification(
                    recipientId = targetUser.userId,
                    actor = actor,
                    type = "FOLLOW",
                    targetId = uid,
                    message = "${actor.displayName} started following you"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "follows/$followId")
            Result.failure(e)
        }
    }

    // --- FRIEND REQUESTS & FRIENDSHIPS ---
    fun observeIncomingFriendRequests(): Flow<List<FriendRequest>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("friend_requests")
                .whereEqualTo("toUserId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "PENDING" }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "friend_requests", uid)
                    throw error
                }
        )
    }

    fun observeOutgoingFriendRequests(): Flow<List<FriendRequest>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("friend_requests")
                .whereEqualTo("fromUserId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "PENDING" }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "friend_requests", uid)
                    throw error
                }
        )
    }

    fun observeFriendships(): Flow<List<Friendship>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("friendships")
                .whereArrayContains("userIds", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "friendships", uid)
                    throw error
                }
        )
    }

    suspend fun sendFriendRequest(actor: PublicProfile, target: PublicProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (target.userId == uid) return Result.failure(IllegalArgumentException("Cannot add yourself"))
        val reqId = "${uid}_${target.userId}"
        return try {
            val payload = mutableMapOf<String, Any>(
                "fromUserId" to uid,
                "fromName" to actor.displayName.take(60),
                "fromUsername" to actor.username.take(30),
                "toUserId" to target.userId,
                "toName" to target.displayName.take(60),
                "toUsername" to target.username.take(30),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (actor.avatarData.isNotBlank()) payload["fromAvatar"] = actor.avatarData
            db.collection("friend_requests").document(reqId).set(payload).await()
            sendNotification(
                recipientId = target.userId,
                actor = actor,
                type = "FRIEND_REQUEST",
                targetId = uid,
                message = "${actor.displayName} sent you a friend request"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "friend_requests/$reqId")
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(request: FriendRequest, actor: PublicProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val pair = listOf(request.fromUserId, request.toUserId).sorted()
        val friendshipId = "${pair[0]}_${pair[1]}"
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("friend_requests").document(request.id),
                mapOf("status" to "ACCEPTED", "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.set(
                db.collection("friendships").document(friendshipId),
                mapOf(
                    "userIds" to pair,
                    "userA" to pair[0],
                    "userB" to pair[1],
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("public_profiles").document(request.fromUserId),
                mapOf("friendsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf("friendsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            sendNotification(
                recipientId = request.fromUserId,
                actor = actor,
                type = "FRIEND_ACCEPTED",
                targetId = uid,
                message = "${actor.displayName} accepted your friend request"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "friendships/$friendshipId")
            Result.failure(e)
        }
    }

    suspend fun rejectOrCancelFriendRequest(requestId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("friend_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "friend_requests/$requestId")
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val pair = listOf(uid, friendUserId).sorted()
        val friendshipId = "${pair[0]}_${pair[1]}"
        return try {
            val batch = db.batch()
            batch.delete(db.collection("friendships").document(friendshipId))
            batch.update(
                db.collection("public_profiles").document(uid),
                mapOf("friendsCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("public_profiles").document(friendUserId),
                mapOf("friendsCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "friendships/$friendshipId")
            Result.failure(e)
        }
    }

    // --- NOTIFICATIONS ---
    fun observeNotifications(): Flow<List<NotificationItem>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snap -> snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
                .update(mapOf("read" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications/$notificationId")
            Result.failure(e)
        }
    }

    suspend fun sendNotification(
        recipientId: String,
        actor: PublicProfile,
        type: String,
        targetId: String,
        message: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (recipientId == uid || recipientId.isBlank()) return Result.success(Unit)
        return try {
            val ref = db.collection("users").document(recipientId).collection("notifications").document()
            val payload = mutableMapOf<String, Any>(
                "recipientId" to recipientId,
                "actorId" to uid,
                "actorName" to actor.displayName.take(60),
                "type" to type,
                "targetId" to targetId.take(128),
                "message" to message.take(300),
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (actor.avatarData.isNotBlank()) payload["actorAvatar"] = actor.avatarData
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$recipientId/notifications")
            Result.failure(e)
        }
    }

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

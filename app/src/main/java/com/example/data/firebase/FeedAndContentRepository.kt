package com.example.data.firebase

import com.example.data.model.Comment
import com.example.data.model.Post
import com.example.data.model.PublicProfile
import com.example.data.model.SavedCollection
import com.example.data.model.SavedItem
import com.example.data.model.Story
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import java.util.Date

class FeedAndContentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // Real-time initial feed page (aligned with allow list: visibility == PUBLIC)
    fun observePublicFeed(limitCount: Long = 25L): Flow<List<Post>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("posts")
                .whereEqualTo("visibility", "PUBLIC")
                .limit(limitCount)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "posts", uid)
                    throw error
                }
        )
    }

    suspend fun fetchPublicPostsPage(
        pageSize: Long = 15L,
        lastCreatedAt: Timestamp? = null
    ): Result<List<Post>> {
        return try {
            requireUserId()
            val snap = db.collection("posts")
                .whereEqualTo("visibility", "PUBLIC")
                .limit(pageSize * 3)
                .get()
                .await()
            val all = snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            val page = if (lastCreatedAt == null) {
                all.take(pageSize.toInt())
            } else {
                all.filter { (it.createdAt ?: Timestamp(0, 0)) < lastCreatedAt }.take(pageSize.toInt())
            }
            Result.success(page)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "posts")
            Result.failure(e)
        }
    }

    fun observeUserPosts(targetUserId: String): Flow<List<Post>> = flow {
        val uid = requireUserId()
        val baseQuery = if (uid == targetUserId) {
            db.collection("posts").whereEqualTo("authorId", targetUserId)
        } else {
            db.collection("posts").whereEqualTo("visibility", "PUBLIC")
        }
        emitAll(
            baseQuery
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.authorId == targetUserId }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "posts", uid)
                    throw error
                }
        )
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
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val docRef = db.collection("posts").document()
            val cleanHashtags = hashtags.map { it.trim().removePrefix("#").lowercase() }.filter { it.isNotBlank() }.take(15)
            val cleanMentions = mentions.map { it.trim().removePrefix("@").lowercase() }.filter { it.isNotBlank() }.take(15)
            val cleanOptions = pollOptions.map { it.trim() }.filter { it.isNotBlank() }.take(6)

            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to author.displayName.take(60),
                "authorUsername" to author.username.take(30),
                "authorVerified" to author.verified,
                "postType" to postType,
                "caption" to caption.trim().take(2000),
                "hashtags" to cleanHashtags,
                "mentions" to cleanMentions,
                "visibility" to visibility,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "viewsCount" to 0L,
                "savesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (author.avatarData.isNotBlank()) payload["authorAvatar"] = author.avatarData
            if (mediaData.isNotBlank()) payload["mediaData"] = mediaData
            if (linkUrl.isNotBlank()) payload["linkUrl"] = linkUrl.take(1000)
            if (linkPlatform.isNotBlank()) payload["linkPlatform"] = linkPlatform.take(30)
            if (linkTitle.isNotBlank()) payload["linkTitle"] = linkTitle.take(300)
            if (linkDescription.isNotBlank()) payload["linkDescription"] = linkDescription.take(800)
            if (linkThumbnail.isNotBlank()) payload["linkThumbnail"] = linkThumbnail
            if (linkChannelName.isNotBlank()) payload["linkChannelName"] = linkChannelName.take(150)
            if (postType == "POLL" && cleanOptions.size >= 2) {
                payload["pollQuestion"] = pollQuestion.trim().ifBlank { caption.trim() }.take(300)
                payload["pollOptions"] = cleanOptions
                payload["pollVoteCounts"] = List(cleanOptions.size) { 0L }
            }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts")
            Result.failure(e)
        }
    }

    suspend fun updatePostCaption(postId: String, caption: String, visibility: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("posts").document(postId).update(
                mapOf(
                    "caption" to caption.trim().take(2000),
                    "visibility" to visibility,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "posts/$postId")
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "posts/$postId")
            Result.failure(e)
        }
    }

    suspend fun isPostLikedByMe(postId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return try {
            db.collection("posts").document(postId).collection("likes").document(uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun toggleLikePost(post: Post): Result<Boolean> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val likeRef = db.collection("posts").document(post.id).collection("likes").document(uid)
        val postRef = db.collection("posts").document(post.id)
        return try {
            val exists = likeRef.get().await().exists()
            val batch = db.batch()
            if (exists) {
                batch.delete(likeRef)
                batch.update(postRef, mapOf("likesCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp()))
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "postId" to post.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(postRef, mapOf("likesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(!exists)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/${post.id}/likes/$uid")
            Result.failure(e)
        }
    }

    suspend fun incrementPostView(postId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("posts").document(postId)
                .update(mapOf("viewsCount" to FieldValue.increment(1L)))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- COMMENTS ---
    fun observeComments(postId: String): Flow<List<Comment>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .whereEqualTo("postId", postId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Comment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "posts/$postId/comments", uid)
                    throw error
                }
        )
    }

    suspend fun addComment(post: Post, actor: PublicProfile, text: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanText = text.trim().take(1000)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Comment cannot be empty"))
        return try {
            val commentRef = db.collection("posts").document(post.id).collection("comments").document()
            val postRef = db.collection("posts").document(post.id)
            val payload = mutableMapOf<String, Any>(
                "postId" to post.id,
                "authorId" to uid,
                "authorName" to actor.displayName.take(60),
                "authorUsername" to actor.username.take(30),
                "text" to cleanText,
                "likesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (actor.avatarData.isNotBlank()) payload["authorAvatar"] = actor.avatarData
            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(postRef, mapOf("commentsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp()))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts/${post.id}/comments")
            Result.failure(e)
        }
    }

    suspend fun toggleCommentLike(postId: String, commentId: String, increment: Boolean): Result<Unit> {
        return try {
            requireUserId()
            db.collection("posts").document(postId).collection("comments").document(commentId)
                .update(
                    mapOf(
                        "likesCount" to FieldValue.increment(if (increment) 1L else -1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "posts/$postId/comments/$commentId")
            Result.failure(e)
        }
    }

    // --- POLLS (Single Vote Enforcement) ---
    suspend fun getMyPollVote(postId: String): Int? {
        val uid = auth.currentUser?.uid ?: return null
        return try {
            val doc = db.collection("posts").document(postId).collection("poll_votes").document(uid).get().await()
            if (doc.exists()) doc.getLong("optionIndex")?.toInt() else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun votePoll(post: Post, optionIndex: Int): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (optionIndex !in post.pollOptions.indices) {
            return Result.failure(IllegalArgumentException("Invalid poll option"))
        }
        return try {
            val voteRef = db.collection("posts").document(post.id).collection("poll_votes").document(uid)
            val existingVote = voteRef.get().await()
            if (existingVote.exists()) {
                return Result.failure(IllegalStateException("You have already voted in this poll"))
            }
            val currentCounts = post.pollVoteCounts.toMutableList()
            while (currentCounts.size < post.pollOptions.size) currentCounts.add(0L)
            currentCounts[optionIndex] = currentCounts[optionIndex] + 1L

            val batch = db.batch()
            batch.set(
                voteRef,
                mapOf(
                    "userId" to uid,
                    "postId" to post.id,
                    "optionIndex" to optionIndex.toLong(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("posts").document(post.id),
                mapOf(
                    "pollVoteCounts" to currentCounts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/${post.id}/poll_votes/$uid")
            Result.failure(e)
        }
    }

    // --- 24-HOUR STORIES ---
    fun observeActiveStories(): Flow<List<Story>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("stories")
                .whereEqualTo("visibility", "PUBLIC")
                .limit(50)
                .snapshots()
                .map { snap ->
                    val now = Timestamp.now()
                    snap.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { story -> story.expiresAt == null || story.expiresAt > now }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "stories", uid)
                    throw error
                }
        )
    }

    suspend fun createStory(
        author: PublicProfile,
        mediaData: String,
        mediaType: String,
        caption: String,
        visibility: String = "PUBLIC"
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (mediaData.isBlank()) return Result.failure(IllegalArgumentException("Story media is required"))
        return try {
            val expires = Timestamp(Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000))
            val docRef = db.collection("stories").document()
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to author.displayName.take(60),
                "authorUsername" to author.username.take(30),
                "mediaData" to mediaData,
                "mediaType" to mediaType,
                "caption" to caption.trim().take(200),
                "visibility" to visibility,
                "viewCount" to 0L,
                "viewerUids" to emptyList<String>(),
                "reactionsCount" to 0L,
                "expiresAt" to expires,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (author.avatarData.isNotBlank()) payload["authorAvatar"] = author.avatarData
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "stories")
            Result.failure(e)
        }
    }

    suspend fun recordStoryView(story: Story): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (story.viewerUids.contains(uid)) return Result.success(Unit)
        return try {
            db.collection("stories").document(story.id).update(
                mapOf(
                    "viewCount" to FieldValue.increment(1L),
                    "viewerUids" to FieldValue.arrayUnion(uid)
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reactToStory(storyId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("stories").document(storyId).update(
                mapOf("reactionsCount" to FieldValue.increment(1L))
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "stories/$storyId")
            Result.failure(e)
        }
    }

    // --- SAVED COLLECTIONS & ITEMS ---
    fun observeCollections(): Flow<List<SavedCollection>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users").document(uid).collection("collections")
                .snapshots()
                .map { snap -> snap.toObjects(SavedCollection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "users/$uid/collections", uid)
                    throw error
                }
        )
    }

    suspend fun createCollection(name: String): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val clean = name.trim().take(60)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Collection name is required"))
        return try {
            val docRef = db.collection("users").document(uid).collection("collections").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to clean,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/collections")
            Result.failure(e)
        }
    }

    fun observeSavedItems(): Flow<List<SavedItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users").document(uid).collection("saved_posts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavedItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "users/$uid/saved_posts", uid)
                    throw error
                }
        )
    }

    suspend fun savePostToCollection(post: Post, collectionId: String = "default"): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val saveId = "post_${post.id}"
        return try {
            val ref = db.collection("users").document(uid).collection("saved_posts").document(saveId)
            val alreadySaved = ref.get().await().exists()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "collectionId" to collectionId,
                "itemType" to "POST",
                "targetId" to post.id,
                "title" to (post.linkTitle.ifBlank { post.caption.ifBlank { "${post.postType} by @${post.authorUsername}" } }).take(200),
                "subtitle" to "@${post.authorUsername}".take(300),
                "createdAt" to FieldValue.serverTimestamp()
            )
            val thumb = post.linkThumbnail.ifBlank { post.mediaData }
            if (thumb.isNotBlank() && thumb.length <= 190_000) payload["thumbnail"] = thumb
            val batch = db.batch()
            batch.set(ref, payload)
            if (!alreadySaved) {
                batch.update(
                    db.collection("posts").document(post.id),
                    mapOf("savesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/saved_posts/$saveId")
            Result.failure(e)
        }
    }

    suspend fun removeSavedItem(saveId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).collection("saved_posts").document(saveId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/saved_posts/$saveId")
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

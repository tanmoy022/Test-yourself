package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.QuestionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

data class CloudSyncState(
    val isSignedIn: Boolean = false,
    val uid: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val isSyncing: Boolean = false,
    val isOffline: Boolean = false,
    val pendingOutboxCount: Int = 0,
    val legacyRecordCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val lastError: String? = null,
    val cloudQuestionCount: Int = 0,
    val cloudAiApprovedCount: Int = 0,
    val cloudAuthenticPastCount: Int = 0,
    val cloudBookmarkCount: Int = 0,
    val cloudAttemptCount: Int = 0
)

/**
 * Real Firebase Firestore repository targeting the provisioned named database from
 * `R.string.firestore_database_id`. All reads and writes are strictly scoped under `/users/{uid}`.
 *
 * Pre-write `.get().await()` checks are deliberately avoided so offline/transient failures never
 * deadlock or read stale uncached state before writing.
 */
class FirestoreRepository(context: Context) {

    private val databaseId: String = context.getString(R.string.firestore_database_id)
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance(databaseId) }
    private val auth by lazy { Firebase.auth }

    private val _syncState = MutableStateFlow(CloudSyncState())
    val syncState: StateFlow<CloudSyncState> = _syncState.asStateFlow()

    fun currentUserId(): String? = auth.currentUser?.uid

    private fun requireExpectedUid(expectedUid: String): String {
        val current = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to sync with Firestore.")
        if (current != expectedUid) {
            throw IllegalStateException("Account switched mid-sync — refusing to write data to a different UID.")
        }
        return current
    }

    fun refreshAuthIdentity() {
        val user = auth.currentUser
        _syncState.update {
            it.copy(
                isSignedIn = user != null,
                uid = user?.uid,
                email = user?.email,
                displayName = user?.displayName
            )
        }
    }

    fun setSyncing(syncing: Boolean) {
        _syncState.update { it.copy(isSyncing = syncing) }
    }

    fun setOffline(offline: Boolean) {
        _syncState.update { it.copy(isOffline = offline) }
    }

    fun setPendingOutboxCount(count: Int) {
        _syncState.update { it.copy(pendingOutboxCount = count.coerceAtLeast(0)) }
    }

    fun setLegacyRecordCount(count: Int) {
        _syncState.update { it.copy(legacyRecordCount = count.coerceAtLeast(0)) }
    }

    fun reportError(message: String) {
        _syncState.update { it.copy(lastError = message) }
    }

    fun clearError() {
        _syncState.update { it.copy(lastError = null) }
    }

    fun clearSessionState() {
        _syncState.value = CloudSyncState()
    }

    private fun userDocRef(uid: String) = db.collection("users").document(uid)
    private fun questionsColRef(uid: String) = userDocRef(uid).collection("questions")
    private fun attemptsColRef(uid: String) = userDocRef(uid).collection("testAttempts")

    // -------------------- USER SETTINGS CRUD --------------------

    fun observeUserSettings(uid: String): Flow<Pair<UserProfileSettingsDoc?, Boolean>> =
        userDocRef(uid).snapshots()
            .map { snapshot ->
                val obj = snapshot.toObject(UserProfileSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                obj to snapshot.metadata.isFromCache
            }
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.GET, "users/$uid")
                _syncState.update { it.copy(lastError = "Settings sync error: ${err.localizedMessage}") }
            }

    suspend fun upsertUserSettings(
        ownerUid: String,
        themeMode: AppThemeMode,
        syncLauncherIcon: Boolean,
        lastBackupAt: Long
    ): Result<Unit> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        val docRef = userDocRef(uid)
        val path = "users/$uid"
        val doc = UserProfileSettingsDoc(
            userId = uid,
            displayName = (auth.currentUser?.displayName ?: "").take(100),
            themeMode = themeMode.storageKey,
            syncLauncherIcon = syncLauncherIcon,
            lastBackupAt = lastBackupAt.coerceAtLeast(0L)
        )
        return try {
            try {
                docRef.update(doc.toUpdateMap()).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    docRef.set(doc.toCreateMap(uid)).await()
                } else {
                    throw e
                }
            }
            markSynced()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Settings write failed") }
            Result.failure(e)
        }
    }

    // -------------------- QUESTION BANK & BOOKMARKS CRUD --------------------

    fun observeQuestions(uid: String): Flow<SnapshotBatch<CloudQuestionDoc>> =
        questionsColRef(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { querySnap ->
                val list = querySnap.documents.mapNotNull { doc ->
                    doc.toObject(CloudQuestionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                val fromCache = querySnap.metadata.isFromCache
                _syncState.update {
                    it.copy(
                        isSignedIn = true,
                        uid = uid,
                        cloudQuestionCount = list.size,
                        cloudAiApprovedCount = list.count { q ->
                            q.origin == QuestionOrigin.AI_GENERATED.name && q.reviewStatus == ReviewStatus.APPROVED.name
                        },
                        cloudAuthenticPastCount = list.count { q ->
                            q.origin == QuestionOrigin.AUTHENTIC_PAST.name && q.reviewStatus == ReviewStatus.APPROVED.name
                        },
                        cloudBookmarkCount = list.count { q -> q.bookmarked },
                        lastSyncedAt = if (!fromCache) System.currentTimeMillis() else it.lastSyncedAt,
                        lastError = if (!fromCache) null else it.lastError
                    )
                }
                SnapshotBatch(items = list, isFromCache = fromCache)
            }
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, "users/$uid/questions")
                _syncState.update { it.copy(lastError = "Question sync error: ${err.localizedMessage}") }
            }

    suspend fun upsertQuestion(ownerUid: String, entity: QuestionEntity): Result<String> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        val docModel = CloudQuestionDoc.fromRoom(entity, uid)
        val docId = docModel.contentHash
        val path = "users/$uid/questions/$docId"
        val docRef = questionsColRef(uid).document(docId)
        return try {
            try {
                docRef.update(docModel.toUpdateMap()).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    docRef.set(docModel.toCreateMap(uid)).await()
                } else {
                    throw e
                }
            }
            markSynced()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Question sync failed") }
            Result.failure(e)
        }
    }

    /**
     * Atomically replaces a question whose contentHash changed so the cloud copy can never
     * be deleted without the replacement document succeeding.
     */
    suspend fun replaceQuestionHashAtomic(
        ownerUid: String,
        oldHash: String,
        updatedEntity: QuestionEntity
    ): Result<String> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        val docModel = CloudQuestionDoc.fromRoom(updatedEntity, uid)
        val newHash = docModel.contentHash
        if (oldHash.isBlank() || oldHash == newHash) {
            return upsertQuestion(uid, updatedEntity)
        }
        val path = "users/$uid/questions/$newHash"
        return try {
            val batch = db.batch()
            batch.set(questionsColRef(uid).document(newHash), docModel.toCreateMap(uid))
            batch.delete(questionsColRef(uid).document(oldHash))
            batch.commit().await()
            markSynced()
            Result.success(newHash)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Atomic question update failed") }
            Result.failure(e)
        }
    }

    suspend fun updateQuestionBookmark(ownerUid: String, contentHash: String, bookmarked: Boolean): Result<Unit> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        if (contentHash.isBlank()) return Result.failure(IllegalArgumentException("Missing contentHash"))
        val path = "users/$uid/questions/$contentHash"
        return try {
            questionsColRef(uid).document(contentHash).update(
                mapOf(
                    "bookmarked" to bookmarked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            markSynced()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Bookmark sync failed") }
            Result.failure(e)
        }
    }

    suspend fun updateQuestionReviewStatus(ownerUid: String, contentHash: String, status: ReviewStatus): Result<Unit> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        if (contentHash.isBlank()) return Result.failure(IllegalArgumentException("Missing contentHash"))
        val path = "users/$uid/questions/$contentHash"
        return try {
            questionsColRef(uid).document(contentHash).update(
                mapOf(
                    "reviewStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            markSynced()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Review status sync failed") }
            Result.failure(e)
        }
    }

    suspend fun deleteQuestion(ownerUid: String, contentHash: String): Result<Unit> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        if (contentHash.isBlank()) return Result.failure(IllegalArgumentException("Missing contentHash"))
        val path = "users/$uid/questions/$contentHash"
        return try {
            questionsColRef(uid).document(contentHash).delete().await()
            markSynced()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Question delete failed") }
            Result.failure(e)
        }
    }

    // -------------------- MOCK TEST ATTEMPTS & RESULTS CRUD --------------------

    fun observeTestAttempts(uid: String): Flow<SnapshotBatch<CloudTestAttemptDoc>> =
        attemptsColRef(uid)
            .orderBy("submittedAtMs", Query.Direction.DESCENDING)
            .snapshots()
            .map { querySnap ->
                val list = querySnap.documents.mapNotNull { doc ->
                    doc.toObject(CloudTestAttemptDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                val fromCache = querySnap.metadata.isFromCache
                _syncState.update {
                    it.copy(
                        isSignedIn = true,
                        uid = uid,
                        cloudAttemptCount = list.size,
                        lastSyncedAt = if (!fromCache) System.currentTimeMillis() else it.lastSyncedAt,
                        lastError = if (!fromCache) null else it.lastError
                    )
                }
                SnapshotBatch(items = list, isFromCache = fromCache)
            }
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, "users/$uid/testAttempts")
                _syncState.update { it.copy(lastError = "Attempts sync error: ${err.localizedMessage}") }
            }

    suspend fun createTestAttempt(ownerUid: String, attempt: TestAttemptEntity): Result<String> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        val docModel = CloudTestAttemptDoc.fromRoom(attempt, uid)
        val docId = docModel.id
        val path = "users/$uid/testAttempts/$docId"
        return try {
            attemptsColRef(uid).document(docId).set(docModel.toCreateMap(uid)).await()
            markSynced()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Attempt sync failed") }
            Result.failure(e)
        }
    }

    suspend fun renameTestAttempt(ownerUid: String, docId: String, newTitle: String): Result<Unit> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/testAttempts/$docId"
        return try {
            attemptsColRef(uid).document(docId).update(
                mapOf(
                    "title" to newTitle.trim().ifBlank { "Mock Test" }.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            markSynced()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Attempt rename failed") }
            Result.failure(e)
        }
    }

    suspend fun deleteTestAttempt(ownerUid: String, docId: String): Result<Unit> {
        val uid = runCatching { requireExpectedUid(ownerUid) }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/testAttempts/$docId"
        return try {
            attemptsColRef(uid).document(docId).delete().await()
            markSynced()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            _syncState.update { it.copy(lastError = e.localizedMessage ?: "Attempt delete failed") }
            Result.failure(e)
        }
    }

    private fun markSynced() {
        _syncState.update {
            it.copy(
                lastSyncedAt = System.currentTimeMillis(),
                lastError = null
            )
        }
    }
}

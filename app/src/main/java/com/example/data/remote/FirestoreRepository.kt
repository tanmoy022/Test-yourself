package com.example.data.remote

import android.content.Context
import com.example.R
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await

const val SHARED_QUESTIONS_COLLECTION = "sharedQuestions"

data class SharedSyncState(
    val isSyncing: Boolean = false,
    val isOffline: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastError: String? = null,
    val lastSummary: String = "",
    val downloadedCount: Int = 0
)

/**
 * Read-only Firestore client targeting the provisioned named database from
 * `R.string.firestore_database_id`.
 *
 * - Reads ONLY from the public `/sharedQuestions` collection (no account or sign-in required).
 * - Never writes, uploads, or shares any personal user data (bookmarks, attempts, results, settings).
 */
class FirestoreRepository(context: Context) {

    private val databaseId: String = context.getString(R.string.firestore_database_id)
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance(databaseId) }

    private val _syncState = MutableStateFlow(SharedSyncState())
    val syncState: StateFlow<SharedSyncState> = _syncState.asStateFlow()

    fun hydratePersistedState(lastSyncedAt: Long, lastError: String?, lastSummary: String) {
        _syncState.update {
            it.copy(
                lastSyncedAt = lastSyncedAt,
                lastError = lastError,
                lastSummary = lastSummary
            )
        }
    }

    fun setOffline(offline: Boolean) {
        _syncState.update { it.copy(isOffline = offline) }
    }

    fun setSyncing(syncing: Boolean) {
        _syncState.update { it.copy(isSyncing = syncing) }
    }

    fun recordSuccess(timestamp: Long, downloadedCount: Int, summary: String) {
        _syncState.update {
            it.copy(
                isSyncing = false,
                lastSyncedAt = timestamp,
                lastError = null,
                downloadedCount = downloadedCount,
                lastSummary = summary
            )
        }
    }

    fun recordError(message: String) {
        _syncState.update {
            it.copy(
                isSyncing = false,
                lastError = message
            )
        }
    }

    /**
     * Fetches the latest centrally curated shared questions directly from the Firestore server
     * so stale cache entries never masquerade as a successful update.
     */
    suspend fun fetchSharedQuestions(): Result<List<SharedQuestionDoc>> {
        return try {
            val snap = db.collection(SHARED_QUESTIONS_COLLECTION)
                .get(Source.SERVER)
                .await()
            val items = snap.documents.mapNotNull { doc ->
                doc.toObject(SharedQuestionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.filter { it.isCompleteMcq() }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.LIST, SHARED_QUESTIONS_COLLECTION)
            val friendly = when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Shared Question Bank access denied by server rules. Check that sharedQuestions read rules are deployed."
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    "Shared Question Bank server is currently unreachable. Your downloaded questions remain available offline."
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Connection timed out while checking for question updates."
                else -> e.localizedMessage ?: "Unable to download shared questions (${e.code.name})."
            }
            Result.failure(IllegalStateException(friendly, e))
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, SHARED_QUESTIONS_COLLECTION)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to download shared questions.", e))
        }
    }
}

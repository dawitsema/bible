package com.example.data.cloud

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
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

private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
private val LOGICAL_DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

/**
 * Minimal Firestore repository that only reads and updates today's single AI quota counter
 * (`users/{uid}/ai_usage/{YYYY-MM-DD}`). Saved verses, highlights, reading progress, and
 * user profile fields are never sent to or stored in Firestore.
 */
class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireSignedInUid(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId && VALID_DOC_ID_REGEX.matches(uid)) {
            "Signed-in user changed; refusing cross-user Firestore operation."
        }
        return uid
    }

    private fun usageDoc(uid: String, logicalDate: String) =
        db.collection("users").document(uid).collection("ai_usage").document(logicalDate)

    fun observeTodayAiUsage(userId: String, logicalDate: String): Flow<CloudAiUsage?> = flow {
        val uid = requireSignedInUid(userId)
        val docId = logicalDate.trim()
        require(LOGICAL_DATE_REGEX.matches(docId)) { "Invalid logicalDate format" }
        val path = "users/$uid/ai_usage/$docId"
        emitAll(
            usageDoc(uid, docId).snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            CloudAiUsage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }
                }
                .catch { error ->
                    logStreamFailure(error, uid, OperationType.GET, path)
                    throw error
                },
        )
    }

    suspend fun upsertAiUsage(
        userId: String,
        logicalDate: String,
        messageCount: Int,
    ): Result<Unit> {
        val docId = logicalDate.trim()
        var docPath = "users/$userId/ai_usage/$docId"
        return try {
            val uid = requireSignedInUid(userId)
            require(LOGICAL_DATE_REGEX.matches(docId)) { "Invalid logicalDate format" }
            val docRef = usageDoc(uid, docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            val clampedCount = messageCount.coerceIn(0, CloudAiUsage.DAILY_LIMIT)
            val payload = CloudAiUsage.toWriteMap(clampedCount)
            if (existing.exists()) {
                val remoteCount = (existing.getLong("messageCount") ?: 0L)
                    .toInt()
                    .coerceIn(0, CloudAiUsage.DAILY_LIMIT)
                if (clampedCount > remoteCount) {
                    docRef.update(payload).await()
                }
            } else {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamFailure(
        error: Throwable,
        uid: String,
        operationType: OperationType,
        path: String,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}

package com.example.data.cloud

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

private val USER_PATH_UID_REGEX = Regex("users/[^/]+")

/**
 * Logs structured Firestore error context without any personal information (no email, name,
 * provider info, or raw UID).
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val isSignedIn = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
    val sanitizedPath = path?.replace(USER_PATH_UID_REGEX, "users/{uid}")

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.javaClass.simpleName)
        put("operationType", operationType.value)
        put("path", sanitizedPath)
        put("signedIn", isSignedIn)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Smallest possible Firestore document used solely to enforce the 15-message/day AI study limit.
 * Only `messageCount` and server `updatedAt` are stored; the date is the document ID itself.
 * No email, profile, saved verses, highlights, or reading history is ever uploaded.
 */
@Keep
@IgnoreExtraProperties
data class CloudAiUsage(
    @DocumentId val id: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    companion object {
        const val DAILY_LIMIT = 15

        fun toWriteMap(messageCount: Int): Map<String, Any> = mapOf(
            "messageCount" to messageCount.coerceIn(0, DAILY_LIMIT),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}

package com.example.data.remote

import android.util.Log
import org.json.JSONObject

enum class OperationType(val wireName: String) {
    LIST("list"),
    GET("get")
}

/**
 * Logs structured read-only Firestore errors for the shared Question Bank without
 * requiring or logging any user authentication context.
 */
fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String?
): Throwable {
    val payload = JSONObject().apply {
        put("error", error.message ?: error.javaClass.simpleName)
        put("operationType", operationType.wireName)
        put("path", path ?: JSONObject.NULL)
    }
    Log.e("FirestoreError", payload.toString(), error)
    return error
}

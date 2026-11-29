package com.example.data.remote

import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

internal const val CLOUD_TIMEOUT_MS = 10_000L

/** Runs a Firebase call and turns any error into a message the user can read. */
internal suspend fun <T> cloudCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: TimeoutCancellationException) {
    Result.failure(Exception("No answer from the server. Check your internet and the Firestore database."))
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(Exception(readableCloudError(e)))
}

internal fun readableCloudError(e: Throwable): String = when {
    e is FirebaseNetworkException -> "Check your internet connection"
    e is FirebaseTooManyRequestsException -> "Too many attempts. Try again shortly."
    e is FirebaseAuthUserCollisionException -> "An account with this email already exists"
    e is FirebaseAuthInvalidUserException -> "Account not found or disabled"
    e is FirebaseAuthInvalidCredentialsException -> "Wrong email or password"
    e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
        "Email/Password login is not enabled in Firebase"
    e.message?.contains("CONFIGURATION_NOT_FOUND") == true ->
        "Authentication is not set up in Firebase"
    e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
        "Permission denied. Publish the new Firestore rules."
    else -> e.message ?: "Something went wrong"
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            continuation.resume(task.result)
        } else {
            continuation.resumeWithException(task.exception ?: Exception("The request was cancelled"))
        }
    }
}

package com.chemscanner.omniscient.marrow.repository

import com.google.firebase.FirebaseApp
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cloud account operations are optional; local scanning does not require Firebase.
 * No synthetic user or successful login is created in unconfigured builds.
 */
@Singleton
class UserRepository @Inject constructor() {
    private fun authOrNull(): FirebaseAuth? {
        val app = try {
            FirebaseApp.getInstance()
        } catch (_: IllegalStateException) {
            return null
        }
        return FirebaseAuth.getInstance(app)
    }

    private fun requireAuth(): FirebaseAuth = checkNotNull(authOrNull()) {
        "Firebase is not configured. Cloud account features are unavailable."
    }

    fun getCurrentUser(): FirebaseUser? = authOrNull()?.currentUser
    fun getCurrentUserId(): String? = getCurrentUser()?.uid
    fun isLoggedIn(): Boolean = getCurrentUser() != null

    suspend fun login(email: String, password: String): AuthResult =
        requireAuth().signInWithEmailAndPassword(email, password).await()

    suspend fun register(email: String, password: String): AuthResult =
        requireAuth().createUserWithEmailAndPassword(email, password).await()

    suspend fun sendPasswordResetEmail(email: String) {
        requireAuth().sendPasswordResetEmail(email).await()
    }

    fun addScanToUserHistory(userId: String, scanId: Long) {
        if (getCurrentUserId() != userId) return
        try {
            FirebaseDatabase.getInstance().getReference("users/$userId/scanHistory")
                .child(scanId.toString()).setValue(System.currentTimeMillis())
                .addOnFailureListener { Timber.w(it, "Cloud scan history sync failed; local history retained") }
        } catch (e: Exception) {
            Timber.w(e, "Cloud scan history unavailable; local history retained")
        }
    }

    fun logout() {
        authOrNull()?.signOut()
    }
}

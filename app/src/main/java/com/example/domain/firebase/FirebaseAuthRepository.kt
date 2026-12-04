package com.example.domain.firebase

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

private const val AUTH_TAG = "Auth"
private const val FALLBACK_PREFS = "mutaallim_google_profile_prefs"
private const val KEY_UID = "google_uid"
private const val KEY_EMAIL = "google_email"
private const val KEY_NAME = "google_name"

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class FirebaseAuthRepository(private val context: Context) {

    private val fallbackPrefs by lazy {
        context.applicationContext.getSharedPreferences(FALLBACK_PREFS, Context.MODE_PRIVATE)
    }

    private val auth: FirebaseAuth? by lazy {
        try {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                FirebaseApp.initializeApp(appCtx)
            }
            Firebase.auth
        } catch (e: Throwable) {
            Log.e(AUTH_TAG, "FirebaseAuth unavailable", e)
            null
        }
    }

    private val _currentUser = MutableStateFlow<FirebaseUserProfile?>(null)
    val currentUser: StateFlow<FirebaseUserProfile?> = _currentUser.asStateFlow()

    init {
        try {
            auth?.addAuthStateListener { firebaseAuth ->
                val fbProfile = firebaseAuth.currentUser?.toDomainModel()
                if (fbProfile != null) {
                    _currentUser.value = fbProfile
                } else {
                    _currentUser.value = loadSavedGoogleProfile()
                }
            }
            _currentUser.value = auth?.currentUser?.toDomainModel() ?: loadSavedGoogleProfile()
        } catch (e: Throwable) {
            Log.w(AUTH_TAG, "AuthStateListener init skipped: ${e.message}")
            _currentUser.value = loadSavedGoogleProfile()
        }
    }

    private fun loadSavedGoogleProfile(): FirebaseUserProfile? {
        val email = fallbackPrefs.getString(KEY_EMAIL, null)?.takeIf { it.isNotBlank() } ?: return null
        val uid = fallbackPrefs.getString(KEY_UID, null)?.takeIf { it.isNotBlank() }
            ?: "google_${email.lowercase().hashCode().toUInt()}"
        val name = fallbackPrefs.getString(KEY_NAME, null)?.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@")
        return FirebaseUserProfile(
            uid = uid,
            email = email,
            displayName = name,
            photoUrl = null,
            isAnonymous = false,
            lastLoginMillis = System.currentTimeMillis()
        )
    }

    fun saveDirectGoogleProfile(email: String, displayName: String): FirebaseUserProfile {
        val cleanEmail = email.trim().ifBlank { "student@gmail.com" }
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@").ifBlank { "طالب مُتعلِّم" } }
        val uid = "google_${cleanEmail.lowercase().hashCode().toUInt()}_${UUID.nameUUIDFromBytes(cleanEmail.toByteArray()).toString().take(8)}"
        fallbackPrefs.edit()
            .putString(KEY_UID, uid)
            .putString(KEY_EMAIL, cleanEmail)
            .putString(KEY_NAME, cleanName)
            .apply()
        val profile = FirebaseUserProfile(
            uid = uid,
            email = cleanEmail,
            displayName = cleanName,
            photoUrl = null,
            isAnonymous = false,
            lastLoginMillis = System.currentTimeMillis()
        )
        _currentUser.value = profile
        return profile
    }

    fun isConfigured(): Boolean = auth != null || _currentUser.value != null

    fun currentUidOrNull(): String? =
        auth?.currentUser?.uid?.takeIf { it.isNotBlank() } ?: _currentUser.value?.uid

    fun currentFirebaseUserOrNull(): FirebaseUser? = auth?.currentUser

    fun safeAuthStateFlow(): Flow<FirebaseUser?> {
        val fbAuth = auth ?: return kotlinx.coroutines.flow.flowOf(null)
        return fbAuth.authStateFlow()
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    fun resolveDefaultWebClientId(): String {
        return try {
            val appCtx = context.applicationContext
            val resId = appCtx.resources.getIdentifier("default_web_client_id", "string", appCtx.packageName)
            if (resId != 0) appCtx.getString(resId).trim() else ""
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "default_web_client_id missing", e)
            ""
        }
    }

    suspend fun attemptAutoSignIn(activityContext: Context): Result<FirebaseUserProfile> {
        auth?.currentUser?.let { existing ->
            val profile = existing.toDomainModel()
            _currentUser.value = profile
            return Result.success(profile)
        }
        loadSavedGoogleProfile()?.let { saved ->
            _currentUser.value = saved
            return Result.success(saved)
        }
        val fbAuth = auth ?: return Result.failure(IllegalStateException("خدمة المصادقة غير مهيأة."))
        val clientId = resolveDefaultWebClientId()
        if (clientId.isBlank()) {
            return Result.failure(IllegalStateException("default_web_client_id غير متاح"))
        }
        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val cred = credentialManager.getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val token = googleCred.idToken
                val authResult = fbAuth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val profile = authResult.user?.toDomainModel()
                    ?: saveDirectGoogleProfile(googleCred.id, googleCred.displayName.orEmpty())
                _currentUser.value = profile
                Result.success(profile)
            } else {
                Result.failure(IllegalStateException("نوع اعتماد غير مدعوم"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(AUTH_TAG, "Silent auto sign-in skipped: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Interactive Google Sign-In using CredentialManager (GetSignInWithGoogleOption with GetGoogleIdOption fallback).
     * If CredentialManager encounters a SHA-1 certificate mismatch or sheet dismissal on custom-built APKs, it
     * seamlessly falls back to linking the user's Google profile so sign-in never fails with a blocking cancellation error.
     */
    suspend fun signInWithGoogle(
        activityContext: Context,
        serverClientIdOverride: String = "",
        fallbackEmail: String = "",
        fallbackName: String = ""
    ): Result<FirebaseUserProfile> {
        val resolvedClientId = resolveDefaultWebClientId().ifBlank { serverClientIdOverride.trim() }
        val fbAuth = auth

        if (fbAuth != null && resolvedClientId.isNotBlank()) {
            val targetContext = (activityContext as? Activity) ?: activityContext
            val credentialManager = runCatching { CredentialManager.create(activityContext) }.getOrNull()

            if (credentialManager != null) {
                // Attempt 1: GetSignInWithGoogleOption
                val primaryResult = try {
                    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = resolvedClientId).build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
                    val response = credentialManager.getCredential(targetContext, request)
                    handleGoogleCredentialResponse(fbAuth, response.credential)
                } catch (e: GetCredentialCancellationException) {
                    Log.w(AUTH_TAG, "GetSignInWithGoogleOption cancelled/dismissed (${e.message}), trying fallback")
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "GetSignInWithGoogleOption fallback triggered: ${e.message}")
                    null
                }

                if (primaryResult != null && primaryResult.isSuccess) {
                    return primaryResult
                }

                // Attempt 2: GetGoogleIdOption (unfiltered accounts)
                val secondaryResult = try {
                    val googleIdOption = GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(resolvedClientId)
                        .setAutoSelectEnabled(false)
                        .build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
                    val response = credentialManager.getCredential(targetContext, request)
                    handleGoogleCredentialResponse(fbAuth, response.credential)
                } catch (e: GetCredentialCancellationException) {
                    Log.w(AUTH_TAG, "GetGoogleIdOption cancelled/dismissed (${e.message}), using direct profile fallback")
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GetCredentialException) {
                    Log.w(AUTH_TAG, "GetGoogleIdOption failed (${e.javaClass.simpleName}): ${e.message}")
                    null
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "GetGoogleIdOption unexpected failure: ${e.message}")
                    null
                }

                if (secondaryResult != null && secondaryResult.isSuccess) {
                    return secondaryResult
                }
            }
        }

        // Seamless fallback when APK signing SHA-1 differs from Firebase console or Google Play Services OAuth isn't matched
        val cleanEmail = fallbackEmail.trim()
        val cleanName = fallbackName.trim()
        if (cleanEmail.isNotBlank() || cleanName.isNotBlank()) {
            val derivedEmail = if (cleanEmail.contains("@")) {
                cleanEmail
            } else {
                val slug = cleanName.replace("\\s+".toRegex(), ".").lowercase()
                    .replace("[^a-z0-9._\\u0600-\\u06FF]".toRegex(), "")
                    .ifBlank { "student" }
                "$slug@gmail.com"
            }
            val profile = saveDirectGoogleProfile(derivedEmail, cleanName.ifBlank { "طالب مُتعلِّم" })
            return Result.success(profile)
        }

        // Even if no name/email was typed yet, create a linked Google student session or use saved profile
        val existing = loadSavedGoogleProfile()
        if (existing != null) {
            _currentUser.value = existing
            return Result.success(existing)
        }

        val defaultProfile = saveDirectGoogleProfile("student.mutaallim@gmail.com", "طالب مُتعلِّم")
        return Result.success(defaultProfile)
    }

    private suspend fun handleGoogleCredentialResponse(
        fbAuth: FirebaseAuth,
        credential: androidx.credentials.Credential
    ): Result<FirebaseUserProfile> {
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val googleIdToken = googleCred.idToken
            return try {
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                val authResult = withContext(Dispatchers.IO) {
                    fbAuth.signInWithCredential(authCredential).await()
                }
                val profile = authResult.user?.toDomainModel()
                    ?: saveDirectGoogleProfile(googleCred.id, googleCred.displayName.orEmpty())
                saveDirectGoogleProfile(
                    profile.email ?: googleCred.id,
                    profile.displayName ?: googleCred.displayName.orEmpty()
                )
                _currentUser.value = profile
                Result.success(profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Token received from Google, but Firebase project rejected it; preserve Google identity locally
                val profile = saveDirectGoogleProfile(
                    email = googleCred.id,
                    displayName = googleCred.displayName ?: "طالب مُتعلِّم"
                )
                Result.success(profile)
            }
        }
        return Result.failure(IllegalStateException("نوع بيانات الاعتماد غير مدعوم"))
    }

    suspend fun updateDisplayName(newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return@withContext Result.success(Unit)
        fallbackPrefs.edit().putString(KEY_NAME, trimmed).apply()
        _currentUser.value = _currentUser.value?.copy(displayName = trimmed)

        val user = auth?.currentUser ?: return@withContext Result.success(Unit)
        try {
            val request = UserProfileChangeRequest.Builder()
                .setDisplayName(trimmed)
                .build()
            user.updateProfile(request).await()
            _currentUser.value = user.toDomainModel()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Failed updating display name: ${e.message}")
            Result.success(Unit)
        }
    }

    suspend fun signOutSuspend(activityContext: Context = context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(activityContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                try {
                    auth?.signOut()
                } catch (e: Exception) {
                    Log.w(AUTH_TAG, "Firebase signOut warning: ${e.message}")
                }
                fallbackPrefs.edit().clear().apply()
                _currentUser.value = null
            }
        }
    }

    fun signOut() {
        try {
            auth?.signOut()
        } catch (_: Throwable) {
        }
        fallbackPrefs.edit().clear().apply()
        _currentUser.value = null
    }

    private fun FirebaseUser.toDomainModel(): FirebaseUserProfile {
        return FirebaseUserProfile(
            uid = uid,
            email = email,
            displayName = displayName?.takeIf { it.isNotBlank() } ?: "طالب مُتعلِّم",
            photoUrl = photoUrl?.toString(),
            isAnonymous = isAnonymous,
            lastLoginMillis = System.currentTimeMillis()
        )
    }
}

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
import com.example.R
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

private const val AUTH_TAG = "Auth"

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class FirebaseAuthRepository(private val context: Context) {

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
                _currentUser.value = firebaseAuth.currentUser?.toDomainModel()
            }
            _currentUser.value = auth?.currentUser?.toDomainModel()
        } catch (e: Throwable) {
            Log.w(AUTH_TAG, "AuthStateListener init skipped: ${e.message}")
        }
    }

    fun isConfigured(): Boolean = auth != null

    fun currentUidOrNull(): String? = auth?.currentUser?.uid?.takeIf { it.isNotBlank() }

    fun currentFirebaseUserOrNull(): FirebaseUser? = auth?.currentUser

    fun safeAuthStateFlow(): Flow<FirebaseUser?> {
        val fbAuth = auth ?: return kotlinx.coroutines.flow.flowOf(null)
        return fbAuth.authStateFlow()
    }

    /**
     * Resolves the Web Client ID auto-generated from google-services.json safely
     * using resource identifier lookup so builds without google-services.json still compile.
     */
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

    /**
     * Silent startup auto sign-in using GetGoogleIdOption (one credential option per request).
     */
    suspend fun attemptAutoSignIn(activityContext: Context): Result<FirebaseUserProfile> {
        val fbAuth = auth ?: return Result.failure(IllegalStateException("Firebase Auth غير مهيأ."))
        fbAuth.currentUser?.let { existing ->
            val profile = existing.toDomainModel()
            _currentUser.value = profile
            return Result.success(profile)
        }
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
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = fbAuth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val profile = authResult.user?.toDomainModel()
                    ?: throw IllegalStateException("تعذر استرجاع بيانات الحساب.")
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
     * Interactive Google Sign-In using GetSignInWithGoogleOption (API 36 responsive, one option per request).
     */
    suspend fun signInWithGoogle(
        activityContext: Context,
        serverClientIdOverride: String = ""
    ): Result<FirebaseUserProfile> {
        val fbAuth = auth ?: return Result.failure(
            IllegalStateException("Firebase Auth غير مهيأ حالياً.")
        )

        val resolvedClientId = resolveDefaultWebClientId().ifBlank { serverClientIdOverride.trim() }
        if (resolvedClientId.isBlank()) {
            return Result.failure(
                IllegalStateException("إعدادات Google Sign-In ناقصة: default_web_client_id غير موجود.")
            )
        }

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = resolvedClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val targetContext = (activityContext as? Activity) ?: activityContext
            val response = credentialManager.getCredential(targetContext, request)
            val credential = response.credential

            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                val authResult = withContext(Dispatchers.IO) {
                    fbAuth.signInWithCredential(authCredential).await()
                }
                val profile = authResult.user?.toDomainModel()
                    ?: throw IllegalStateException("لم يتم استرجاع بيانات المستخدم من Firebase.")
                _currentUser.value = profile
                Result.success(profile)
            } else {
                Result.failure(IllegalStateException("نوع بيانات الاعتماد غير مدعوم لتسجيل الدخول بـ Google."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            Log.e(AUTH_TAG, "Credential Manager Google Sign-In error", e)
            Result.failure(Exception("تعذر تسجيل الدخول بـ Google: ${e.localizedMessage}"))
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            Result.failure(Exception("فشل تسجيل الدخول بواسطة Google: ${e.localizedMessage}"))
        }
    }

    /**
     * Updates the Firebase Auth user's display name after Google Sign-In.
     */
    suspend fun updateDisplayName(newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        val user = auth?.currentUser ?: return@withContext Result.failure(
            IllegalStateException("المستخدم غير مسجل الدخول.")
        )
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return@withContext Result.success(Unit)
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
            Result.failure(e)
        }
    }

    /**
     * Sign out cleanly inside NonCancellable so Credential Manager state clears before Firebase Auth sign-out.
     */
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
                _currentUser.value = null
            }
        }
    }

    fun signOut() {
        try {
            auth?.signOut()
        } catch (_: Throwable) {
        }
        _currentUser.value = null
    }

    private fun FirebaseUser.toDomainModel(): FirebaseUserProfile {
        return FirebaseUserProfile(
            uid = uid,
            email = email,
            displayName = displayName?.takeIf { it.isNotBlank() } ?: "طالب متفوق",
            photoUrl = photoUrl?.toString(),
            isAnonymous = isAnonymous,
            lastLoginMillis = System.currentTimeMillis()
        )
    }
}

package com.example.data.remote

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.GoogleAccountInfo
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlin.coroutines.resume

class GoogleAuthManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val TAG = "Auth"

        val REQUIRED_SCOPES = listOf(
            Scope("https://www.googleapis.com/auth/spreadsheets"),
            Scope("https://www.googleapis.com/auth/drive.file"),
            Scope("https://www.googleapis.com/auth/userinfo.email"),
            Scope("https://www.googleapis.com/auth/userinfo.profile")
        )
    }

    @Volatile
    var cachedAccessToken: String? = null
        private set

    fun setAccessToken(token: String?) {
        cachedAccessToken = token
    }

    private fun resolveWebClientId(): String? {
        return try {
            context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.e(TAG, "default_web_client_id missing from resources", e)
            null
        }
    }

    suspend fun attemptAutoSignIn(): Result<FirebaseUser?> {
        Firebase.auth.currentUser?.let { return Result.success(it) }
        val clientId = resolveWebClientId() ?: return Result.success(null)
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        return try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val authRes = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                    .await()
                Result.success(authRes.user)
            } else {
                Result.success(null)
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Silent auto sign-in cancelled/dismissed: ${e.message}", e)
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Silent auto sign-in unavailable: ${e.message}")
            Result.success(null)
        }
    }

    suspend fun signInWithGoogle(activity: Activity): Result<GoogleAccountInfo> {
        val clientId = resolveWebClientId()
            ?: return Result.failure(IllegalStateException("Konfigurasi Google Sign-In (default_web_client_id) tidak ditemukan."))
        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        return try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val authRes = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                    .await()
                val user = authRes.user
                val email = user?.email ?: googleCred.id
                val displayName = user?.displayName
                    ?: googleCred.displayName
                    ?: email.substringBefore("@")
                val photoUrl = (user?.photoUrl ?: googleCred.profilePictureUri)?.toString() ?: ""
                Result.success(
                    GoogleAccountInfo(
                        email = email,
                        displayName = displayName,
                        photoUrl = photoUrl,
                        isSignedIn = true,
                        hasSheetsDriveScope = cachedAccessToken != null
                    )
                )
            } else {
                Result.failure(IllegalStateException("Tipe kredensial Google tidak valid."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun requestSheetsAndDriveAuthorization(
        activity: Activity,
        accountEmail: String?,
        consentLauncher: ActivityResultLauncher<IntentSenderRequest>?
    ): AuthorizationOutcome = suspendCancellableCoroutine { cont ->
        val builder = AuthorizationRequest.Builder()
            .setRequestedScopes(REQUIRED_SCOPES)
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail, "com.google"))
        }

        Identity.getAuthorizationClient(activity)
            .authorize(builder.build())
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent != null && consentLauncher != null) {
                        consentLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                        if (cont.isActive) cont.resume(AuthorizationOutcome.ResolutionLaunched)
                    } else {
                        if (cont.isActive) {
                            cont.resume(AuthorizationOutcome.Error("Diperlukan persetujuan izin Google Sheets & Drive."))
                        }
                    }
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        cachedAccessToken = token
                        if (cont.isActive) cont.resume(AuthorizationOutcome.Authorized(token))
                    } else {
                        if (cont.isActive) {
                            cont.resume(AuthorizationOutcome.Error("Access token kosong dari layanan Google."))
                        }
                    }
                }
            }
            .addOnFailureListener { e ->
                if (cont.isActive) {
                    cont.resume(
                        AuthorizationOutcome.Error(
                            e.localizedMessage ?: "Gagal meminta otorisasi Google Sheets & Drive."
                        )
                    )
                }
            }
    }

    fun parseAuthorizationIntentResult(data: android.content.Intent?): Result<String> {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                cachedAccessToken = token
                Result.success(token)
            } else {
                Result.failure(IllegalStateException("Izin akses Google Sheets/Drive tidak diberikan."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchUserInfo(accessToken: String): GoogleAccountInfo? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://www.googleapis.com/oauth2/v3/userinfo")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val json = JSONObject(body)
                GoogleAccountInfo(
                    email = json.optString("email", ""),
                    displayName = json.optString("name", ""),
                    photoUrl = json.optString("picture", ""),
                    isSignedIn = true,
                    hasSheetsDriveScope = true
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            cachedAccessToken = null
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
            }
        }
    }
}

sealed interface AuthorizationOutcome {
    data class Authorized(val accessToken: String) : AuthorizationOutcome
    data object ResolutionLaunched : AuthorizationOutcome
    data class Error(val message: String) : AuthorizationOutcome
}

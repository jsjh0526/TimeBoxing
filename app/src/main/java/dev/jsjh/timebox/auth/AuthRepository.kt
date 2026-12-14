package dev.jsjh.timebox.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dev.jsjh.timebox.R
import dev.jsjh.timebox.data.remote.SyncScheduler
import dev.jsjh.timebox.diagnostics.StartupTrace
import dev.jsjh.timebox.diagnostics.traceStep
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val GOOGLE_WEB_CLIENT_ID = "933064419635-kvv46puq64ec0jgc3usidd0a5jekn1jc.apps.googleusercontent.com"

sealed class AuthState {
    data object SignedOut : AuthState()
    data object Guest   : AuthState()
    data object Loading : AuthState()
    data class LoggedIn(
        val userId: String,
        val email: String,
        val displayName: String?,
        val avatarUrl: String?
    ) : AuthState()
    data class Error(val message: String) : AuthState()
}

object AuthRepository {
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    // Used by TimeBoxingApp to decide whether to show the guest migration dialog.
    var hadGuestSessionBeforeLogin: Boolean = false
        private set

    suspend fun restoreSession(context: Context, startupTrace: StartupTrace? = null) {
        try {
            startupTrace.traceStep("auth.initialize") { supabase.auth.awaitInitialization() }
            val hasSession = startupTrace.traceStep("auth.load_session") {
                supabase.auth.currentSessionOrNull() != null || supabase.auth.loadFromStorage()
            }

            if (!hasSession) {
                ActiveUserStore.clear(context)
                _authState.value = AuthState.SignedOut
                startupTrace?.event("auth.result state=signed_out")
                return
            }

            val user = startupTrace.traceStep("auth.resolve_user") {
                supabase.auth.currentUserOrNull()
                    ?: runCatching {
                        startupTrace.traceStep("auth.retrieve_user") {
                            supabase.auth.retrieveUserForCurrentSession(updateSession = true)
                        }
                    }.getOrNull()
            }

            val nextState = user?.toAuthState()
            if (nextState != null) {
                ActiveUserStore.saveLoggedIn(context, nextState.userId)
                _authState.value = nextState
                startupTrace?.event("auth.result state=logged_in")
            } else {
                ActiveUserStore.clear(context)
                _authState.value = AuthState.SignedOut
                startupTrace?.event("auth.result state=signed_out")
            }
        } catch (error: Exception) {
            startupTrace?.event("auth.restore_fallback errorType=${error.javaClass.simpleName}")
            ActiveUserStore.clear(context)
            _authState.value = AuthState.SignedOut
        }
    }

    fun continueAsGuest(context: Context) {
        hadGuestSessionBeforeLogin = false
        ActiveUserStore.saveGuest(context)
        _authState.value = AuthState.Guest
    }

    suspend fun signInWithGoogle(context: Context, entry: String = "startup") {
        // Remember guest state before launching the account picker.
        hadGuestSessionBeforeLogin = _authState.value is AuthState.Guest
        try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(GOOGLE_WEB_CLIENT_ID)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(context = context, request = request)
            val credential = GoogleIdTokenCredential.createFrom(result.credential.data)

            supabase.auth.signInWith(IDToken) {
                provider = Google
                idToken = credential.idToken
            }

            supabase.auth.currentSessionOrNull()?.let { session ->
                supabase.auth.sessionManager.saveSession(session)
            }

            val user = supabase.auth.currentUserOrNull()
                ?: supabase.auth.retrieveUserForCurrentSession(updateSession = true)
            val nextState = user.toAuthState()
            ActiveUserStore.saveLoggedIn(context, nextState.userId)
            _authState.value = nextState
        } catch (e: Exception) {
            val message = e.message.orEmpty()
            if (hadGuestSessionBeforeLogin) {
                _authState.value = AuthState.Guest
                return
            }
            if (message.contains("cancel", ignoreCase = true)) {
                hadGuestSessionBeforeLogin = false
                _authState.value = AuthState.SignedOut
                return
            }
            hadGuestSessionBeforeLogin = false
            _authState.value = AuthState.Error(message.ifBlank { context.getString(R.string.auth_login_failed) })
        }
    }

    suspend fun signOut(context: Context) {
        val userId = ActiveUserStore.readUserId(context)
        SyncScheduler.cancel(context, userId)
        try {
            supabase.auth.signOut()
        } catch (_: Exception) {
            supabase.auth.sessionManager.deleteSession()
        } finally {
            hadGuestSessionBeforeLogin = false
            ActiveUserStore.clear(context)
            _authState.value = AuthState.SignedOut
        }
    }
}

private fun UserInfo.toAuthState(): AuthState.LoggedIn =
    AuthState.LoggedIn(
        userId      = id,
        email       = email.orEmpty(),
        displayName = userMetadata?.get("full_name")?.toString()?.trim('"'),
        avatarUrl   = userMetadata?.get("avatar_url")?.toString()?.trim('"')
    )

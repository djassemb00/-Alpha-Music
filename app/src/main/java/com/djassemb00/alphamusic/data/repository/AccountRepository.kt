package com.djassemb00.alphamusic.data.repository

import android.content.Context
import com.djassemb00.alphamusic.data.remote.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * R39 — account session for the Supabase backend.
 *
 * Persists tokens in SharedPreferences (auto-refreshing lazily before any
 * call) and exposes the signed-in identity as a flow the UI can observe.
 * Signed out = null session; every method is safe to call offline (they
 * fail with a message instead of throwing).
 */
class AccountRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<SupabaseClient.Session?> = _session.asStateFlow()

    val isSignedIn: Boolean get() = _session.value != null

    // ------------------------------------------------------------- auth

    suspend fun signUp(email: String, password: String): String? =
        when (val result = SupabaseClient.signUp(email.trim(), password)) {
            is SupabaseClient.AuthResult.Success -> {
                store(result.session)
                null
            }
            is SupabaseClient.AuthResult.Failure -> result.message
        }

    suspend fun signIn(email: String, password: String): String? =
        when (val result = SupabaseClient.signIn(email.trim(), password)) {
            is SupabaseClient.AuthResult.Success -> {
                store(result.session)
                null
            }
            is SupabaseClient.AuthResult.Failure -> result.message
        }

    suspend fun signOut() {
        val current = _session.value ?: return
        withContext(Dispatchers.IO) {
            SupabaseClient.signOut(current.tokens.accessToken)
        }
        prefs.edit().clear().apply()
        _session.value = null
    }

    /**
     * A valid access token for REST calls — refreshes silently when the
     * current one expires within [marginMs]. Null when signed out or the
     * refresh fails (caller should surface "sign in again").
     */
    suspend fun accessToken(marginMs: Long = 60_000L): String? {
        val current = _session.value ?: return null
        if (current.tokens.expiresAtMs - marginMs > System.currentTimeMillis()) {
            return current.tokens.accessToken
        }
        val fresh = SupabaseClient.refresh(current.tokens) ?: return null
        store(current.copy(tokens = fresh))
        return fresh.accessToken
    }

    // -------------------------------------------------------- persistence

    private fun store(session: SupabaseClient.Session) {
        prefs.edit()
            .putString(KEY_ACCESS, session.tokens.accessToken)
            .putString(KEY_REFRESH, session.tokens.refreshToken)
            .putLong(KEY_EXPIRES, session.tokens.expiresAtMs)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .apply()
        _session.value = session
    }

    private fun loadSession(): SupabaseClient.Session? {
        val access = prefs.getString(KEY_ACCESS, null) ?: return null
        val refresh = prefs.getString(KEY_REFRESH, null) ?: return null
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, null) ?: ""
        return SupabaseClient.Session(
            userId = userId,
            email = email,
            tokens = SupabaseClient.Tokens(
                accessToken = access,
                refreshToken = refresh,
                expiresAtMs = prefs.getLong(KEY_EXPIRES, 0L),
            ),
        )
    }

    companion object {
        private const val PREFS = "account"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_EXPIRES = "expires_at"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
    }
}

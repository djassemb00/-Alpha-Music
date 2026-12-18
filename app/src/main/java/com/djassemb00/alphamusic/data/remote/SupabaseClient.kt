package com.djassemb00.alphamusic.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * R39 — dependency-free Supabase client (GoTrue auth + PostgREST).
 *
 * Talks plain HTTP with the publishable key, so the app needs no SDK:
 *  - auth: `/auth/v1/signup`, `/auth/v1/token?grant_type=…`, `/auth/v1/logout`
 *  - data: `/rest/v1/…` with `apikey` + `Authorization: Bearer <jwt>`.
 *
 * The publishable key is designed to be public; all data protection is
 * enforced server-side by the row-level security policies.
 */
object SupabaseClient {

    const val PROJECT_REF = "blkbwekxbrbyntasnfpa"
    const val BASE_URL = "https://$PROJECT_REF.supabase.co"
    const val PUBLISHABLE_KEY = "sb_publishable_1xC3SHbDvAJlJr9wl9towA_ZP93gJnz"

    /** OAuth tokens with absolute expiry (epoch ms). */
    data class Tokens(
        val accessToken: String,
        val refreshToken: String,
        val expiresAtMs: Long,
    )

    data class Session(
        val userId: String,
        val email: String,
        val tokens: Tokens,
    )

    /** Auth outcome: session on success, error message (localised by caller) on failure. */
    sealed interface AuthResult {
        data class Success(val session: Session) : AuthResult
        data class Failure(val message: String) : AuthResult
    }

    // ------------------------------------------------------------- auth

    suspend fun signUp(email: String, password: String): AuthResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("email", email)
                .put("password", password)
                .put("data", JSONObject().put("display_name", email.substringBefore('@')))
            postJson("/auth/v1/signup", body, authHeaders())?.let { parseSession(it) }
                ?: AuthResult.Failure("Sign-up failed")
        }

    suspend fun signIn(email: String, password: String): AuthResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("email", email)
                .put("password", password)
            postJson("/auth/v1/token?grant_type=password", body, authHeaders())?.let { parseSession(it) }
                ?: AuthResult.Failure("Invalid email or password")
        }

    suspend fun refresh(tokens: Tokens): Tokens? = withContext(Dispatchers.IO) {
        val body = JSONObject().put("refresh_token", tokens.refreshToken)
        val json = postJson("/auth/v1/token?grant_type=refresh_token", body, authHeaders())
            ?: return@withContext null
        val obj = try {
            JSONObject(json)
        } catch (_: Exception) {
            return@withContext null
        }
        tokensFrom(obj)
    }

    suspend fun signOut(accessToken: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val connection = URL(BASE_URL + "/auth/v1/logout").openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.setRequestProperty("Content-Type", "application/json")
            try {
                connection.outputStream.use { it.write(ByteArray(0)) }
                connection.responseCode in 200..299
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    // --------------------------------------------------------- postgrest

    /** GET a PostgREST path (e.g. `/rest/v1/shared_playlists?select=*`). */
    suspend fun restGet(path: String, accessToken: String): String? =
        withContext(Dispatchers.IO) {
            try {
                val connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer $accessToken")
                connection.setRequestProperty("Accept", "application/json")
                try {
                    if (connection.responseCode !in 200..299) return@withContext null
                    connection.inputStream.bufferedReader().readText()
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
                null
            }
        }

    /**
     * POST/PATCH a PostgREST path. [method] is "POST" (insert) or "PATCH"
     * (update); returns the raw body (POST returns inserted rows when
     * `Prefer: return=representation`).
     */
    suspend fun restWrite(
        path: String,
        json: String,
        accessToken: String,
        method: String = "POST",
    ): String? = withContext(Dispatchers.IO) {
        lastRestError = null
        try {
            val connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.doOutput = true
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Prefer", "return=representation")
            try {
                connection.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code !in 200..299) {
                    lastRestError = (try {
                        connection.errorStream?.bufferedReader()?.use { it.readText() }
                    } catch (_: Exception) {
                        null
                    } ?: "HTTP $code").take(240)
                    return@withContext null
                }
                connection.inputStream.bufferedReader().readText()
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            lastRestError = e.message
            null
        }
    }

    /** DELETE a PostgREST path with filters (e.g. `?id=eq.<uuid>`). */
    suspend fun restDelete(path: String, accessToken: String): Boolean =
        withContext(Dispatchers.IO) {
            lastRestError = null
            try {
                val connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
                connection.requestMethod = "DELETE"
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer $accessToken")
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        lastRestError = (try {
                            connection.errorStream?.bufferedReader()?.use { it.readText() }
                        } catch (_: Exception) {
                            null
                        } ?: "HTTP $code").take(240)
                        false
                    } else {
                        true
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
                false
            }
        }

    // ----------------------------------------------------------- private

    /** Last REST failure (R41 fix): shown to the user when a write fails. */
    @Volatile
    var lastRestError: String? = null

    private fun authHeaders(): Map<String, String> = mapOf(
        "apikey" to PUBLISHABLE_KEY,
        "Content-Type" to "application/json",
    )

    /** JSON POST; null on network/HTTP error. */
    private fun postJson(path: String, body: JSONObject, headers: Map<String, String>): String? {
        return try {
            val connection = URL(BASE_URL + path).openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            try {
                connection.outputStream.use {
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                if (code !in 200..299) {
                    val err = connection.errorStream?.bufferedReader()?.readText()
                    return serverError(err, code)
                }
                connection.inputStream.bufferedReader().readText()
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Turns a GoTrue error body into a readable message. */
    internal fun serverError(raw: String?, code: Int): String? {
        if (raw.isNullOrBlank()) return "HTTP $code"
        return try {
            val json = JSONObject(raw)
            json.optString("error_description")
                .ifBlank { json.optString("msg") }
                .ifBlank { json.optString("error") }
                .ifBlank { "HTTP $code" }
        } catch (_: Exception) {
            "HTTP $code"
        }
    }

    internal fun parseSession(json: String): AuthResult {
        return try {
            val obj = JSONObject(json)
            val tokens = tokensFrom(obj)
                ?: return AuthResult.Failure("No session in response")
            val user = obj.optJSONObject("user") ?: JSONObject()
            val id = user.optString("id").ifBlank {
                obj.optString("id")
            }
            val email = user.optString("email").ifBlank { obj.optString("email") }
            if (id.isBlank()) {
                AuthResult.Failure("No user in response")
            } else {
                AuthResult.Success(Session(userId = id, email = email, tokens = tokens))
            }
        } catch (e: Exception) {
            AuthResult.Failure(e.message ?: "Sign-in failed")
        }
    }

    internal fun tokensFrom(json: JSONObject): Tokens? {
        // Signup responses nest the session under "session".
        val src = if (json.has("access_token")) json else json.optJSONObject("session")
            ?: return null
        val access = src.optString("access_token")
        val refresh = src.optString("refresh_token")
        if (access.isBlank()) return null
        val expiresIn = src.optLong("expires_in", 3600L)
        return Tokens(
            accessToken = access,
            refreshToken = refresh,
            expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
        )
    }
}

package com.djassemb00.alphamusic

import com.djassemb00.alphamusic.data.remote.SupabaseClient
import com.djassemb00.alphamusic.data.remote.SupabaseClient.AuthResult
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guards for the Supabase auth contract (R39, extended R43):
 * these payloads mirror real GoTrue responses so a parsing change can
 * never silently break sign-in, sign-up, or token refresh again — the
 * exact class of bug that shipped once (`tokensFrom` fed a raw String).
 */
class SupabaseAuthParseTest {

    // ------------------------------------------------------------ parseSession

    @Test
    fun `sign-in response yields session with user and tokens`() {
        val json = """
            {"access_token":"at-1","refresh_token":"rt-1","expires_in":3600,
             "user":{"id":"user-9","email":"me@example.com"}}
        """.trimIndent()
        val result = SupabaseClient.parseSession(json)
        assertTrue(result is AuthResult.Success)
        val session = (result as AuthResult.Success).session
        assertEquals("user-9", session.userId)
        assertEquals("me@example.com", session.email)
        assertEquals("at-1", session.tokens.accessToken)
        assertEquals("rt-1", session.tokens.refreshToken)
    }

    @Test
    fun `sign-up response nests tokens under session and falls back to top-level user`() {
        val json = """
            {"session":{"access_token":"at-2","refresh_token":"rt-2","expires_in":3600},
             "id":"user-4","email":"new@example.com"}
        """.trimIndent()
        val result = SupabaseClient.parseSession(json)
        assertTrue(result is AuthResult.Success)
        val session = (result as AuthResult.Success).session
        assertEquals("user-4", session.userId)
        assertEquals("new@example.com", session.email)
        assertEquals("at-2", session.tokens.accessToken)
    }

    @Test
    fun `missing tokens is a failure, not a crash`() {
        val result = SupabaseClient.parseSession("""{"id":"u","email":"e"}""")
        assertTrue(result is AuthResult.Failure)
    }

    @Test
    fun `missing user id is a failure`() {
        val result =
            SupabaseClient.parseSession("""{"access_token":"at","refresh_token":"rt"}""")
        assertTrue(result is AuthResult.Failure)
    }

    @Test
    fun `garbage body is a failure, not a crash`() {
        val result = SupabaseClient.parseSession("<html>502 Bad Gateway</html>")
        assertTrue(result is AuthResult.Failure)
        assertTrue((result as AuthResult.Failure).message.isNotBlank())
    }

    @Test
    fun `empty body is a failure, not a crash`() {
        val result = SupabaseClient.parseSession("")
        assertTrue(result is AuthResult.Failure)
    }

    // ------------------------------------------------------------- tokensFrom

    @Test
    fun `tokensFrom reads flat token object with default expiry`() {
        val tokens = SupabaseClient.tokensFrom(
            JSONObject("""{"access_token":"a","refresh_token":"r"}""")
        )
        assertNotNull(tokens)
        val before = System.currentTimeMillis()
        val expectedMin = before + 3_600_000L - 5_000L
        val expectedMax = before + 3_600_000L + 5_000L
        assertTrue(tokens!!.expiresAtMs in expectedMin..expectedMax)
    }

    @Test
    fun `tokensFrom honours explicit expires_in`() {
        val tokens = SupabaseClient.tokensFrom(
            JSONObject("""{"access_token":"a","refresh_token":"r","expires_in":120}""")
        )
        assertNotNull(tokens)
        val expectedMin = System.currentTimeMillis() + 120_000L - 5_000L
        assertTrue(tokens!!.expiresAtMs >= expectedMin)
    }

    @Test
    fun `tokensFrom returns null when access token missing`() {
        assertNull(SupabaseClient.tokensFrom(JSONObject("""{"refresh_token":"r"}""")))
    }

    @Test
    fun `tokensFrom returns null when neither nesting matches`() {
        assertNull(SupabaseClient.tokensFrom(JSONObject("""{"foo":1}""")))
    }

    // ------------------------------------------------------------ serverError

    @Test
    fun `serverError extracts error_description`() {
        val msg = SupabaseClient.serverError(
            """{"error_description":"Invalid login credentials"}""", 400
        )
        assertEquals("Invalid login credentials", msg)
    }

    @Test
    fun `serverError falls back to msg then error keys`() {
        assertEquals("already registered", SupabaseClient.serverError("""{"msg":"already registered"}""", 400))
        assertEquals("rate limited", SupabaseClient.serverError("""{"error":"rate limited"}""", 429))
    }

    @Test
    fun `serverError degrades to HTTP code for non-json or blank bodies`() {
        assertEquals("HTTP 500", SupabaseClient.serverError(null, 500))
        assertEquals("HTTP 500", SupabaseClient.serverError("", 500))
        assertEquals("HTTP 401", SupabaseClient.serverError("<html>nope</html>", 401))
    }
}

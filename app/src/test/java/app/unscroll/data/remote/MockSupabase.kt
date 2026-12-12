package app.unscroll.data.remote

import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.SessionManager
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import java.util.concurrent.CopyOnWriteArrayList

/** A fake Supabase project behind a Ktor [MockEngine]: records requests and answers sign-up and `profiles` calls. */
class MockSupabase(
    /** Shared between providers to simulate a session that survives an app restart. */
    val sessionManager: SessionManager = MemorySessionManager(),
    private val signUpHandler: (MockRequestHandleScope.() -> HttpResponseData)? = null,
    private val restHandler: (MockRequestHandleScope.(HttpRequestData) -> HttpResponseData)? = null
) {
    data class Recorded(
        val method: HttpMethod,
        val path: String,
        val query: String,
        val prefer: String?,
        val body: String
    )

    val requests = CopyOnWriteArrayList<Recorded>()

    val signUps: Int get() = requests.count { it.method == HttpMethod.Post && it.path == "/auth/v1/signup" }

    fun restCalls(): List<Recorded> = requests.filter { it.path.startsWith("/rest/v1/") }

    val engine =
        MockEngine { request ->
            val body = (request.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
            requests +=
                Recorded(
                    request.method,
                    request.url.encodedPath,
                    request.url.encodedQuery,
                    request.headers["Prefer"],
                    body
                )
            when {
                request.url.encodedPath == "/auth/v1/signup" -> signUpHandler?.invoke(this) ?: json(SESSION_JSON)
                restHandler != null -> restHandler.invoke(this, request)
                request.method == HttpMethod.Get -> json("[]")
                else -> respond("", HttpStatusCode.Created)
            }
        }

    fun provider(): SupabaseProvider = SupabaseProvider(
        url = "https://test.supabase.co",
        anonKey = "test-anon-key",
        httpEngine = engine,
        configureAuth = {
            sessionManager = this@MockSupabase.sessionManager
            codeVerifierCache = MemoryCodeVerifierCache()
            enableLifecycleCallbacks = false // needs Android's ProcessLifecycleOwner
            alwaysAutoRefresh = false
        }
    )

    companion object {
        const val USER_ID = "11111111-2222-4333-8444-555555555555"

        val SESSION_JSON =
            """
            {"access_token":"token","token_type":"bearer","expires_in":3600,"refresh_token":"refresh",
             "user":{"id":"$USER_ID","aud":"authenticated","role":"authenticated","is_anonymous":true}}
            """.trimIndent()

        fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
    }
}

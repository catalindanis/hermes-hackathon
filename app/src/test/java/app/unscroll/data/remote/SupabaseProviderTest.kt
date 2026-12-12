package app.unscroll.data.remote

import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.auth
import io.ktor.client.plugins.websocket.WebSocketCapability
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseProviderTest {
    @Test
    fun `the session stays loaded when the app goes to the background`() {
        val provider = SupabaseProvider(
            url = "https://test.supabase.co",
            anonKey = "test-anon-key",
            configureAuth = {
                sessionManager = MemorySessionManager()
                codeVerifierCache = MemoryCodeVerifierCache()
            }
        )

        assertFalse(provider.client!!.auth.config.enableLifecycleCallbacks)
    }

    @Test
    fun `the engine can open the WebSocket that Realtime needs`() {
        defaultHttpEngine().use { engine ->
            assertTrue(WebSocketCapability in engine.supportedCapabilities)
        }
    }
}

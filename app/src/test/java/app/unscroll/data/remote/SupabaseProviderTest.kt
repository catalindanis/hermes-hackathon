package app.unscroll.data.remote

import io.ktor.client.plugins.websocket.WebSocketCapability
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseProviderTest {
    @Test
    fun `the engine can open the WebSocket that Realtime needs`() {
        defaultHttpEngine().use { engine ->
            assertTrue(WebSocketCapability in engine.supportedCapabilities)
        }
    }
}

package app.unscroll.data.remote

import app.unscroll.data.remote.MockSupabase.Companion.json
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

class AppConfigRepositoryTest {
    private fun repository(provider: SupabaseProvider) = AppConfigRepository(provider, AuthRepository(provider))

    @Test
    fun fetchReadsEveryRowAfterSigningIn() = runTest {
        val backend = MockSupabase(restHandler = {
            json("""[{"key":"group.maxMembers","value":8},{"key":"openPause.seconds","value":[2,6]}]""")
        })

        val values = repository(backend.provider()).fetch().getOrThrow()

        assertEquals(
            mapOf("group.maxMembers" to JsonPrimitive(8), "openPause.seconds" to Json.parseToJsonElement("[2,6]")),
            values
        )
        assertEquals(1, backend.signUps)
        assertEquals("/rest/v1/app_config", backend.restCalls().single().path)
    }

    @Test
    fun fetchFailsOfflineWithoutSupabase() = runTest {
        val error = repository(SupabaseProvider(url = "", anonKey = "")).fetch().exceptionOrNull()

        assertEquals(RemoteError.Kind.OFFLINE, (error as RemoteError).kind)
    }

    @Test
    fun aServerErrorIsAFailure() = runTest {
        val backend = MockSupabase(restHandler = { respondError(HttpStatusCode.InternalServerError) })

        val error = repository(backend.provider()).fetch().exceptionOrNull()

        assertEquals(RemoteError.Kind.SERVER, (error as RemoteError).kind)
    }
}

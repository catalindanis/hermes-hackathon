package app.unscroll.data.remote

import app.unscroll.data.remote.MockSupabase.Companion.json
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

class ProfileRepositoryTest {
    private fun repository(backend: MockSupabase): ProfileRepository {
        val provider = backend.provider()
        return ProfileRepository(provider, AuthRepository(provider))
    }

    /** Postgrest may send one row as an object or a one-element array. */
    private fun row(body: String): JsonObject = when (val json: JsonElement = Json.parseToJsonElement(body)) {
        is JsonArray -> json.single() as JsonObject
        else -> json as JsonObject
    }

    @Test
    fun setDisplayNameSignsInAndUpsertsTheOwnRow() = runTest {
        val backend = MockSupabase()

        val result = repository(backend).setDisplayName("  Ana  ")

        assertEquals(Result.success(Unit), result)
        assertEquals(1, backend.signUps)
        val call = backend.restCalls().single()
        assertEquals(HttpMethod.Post, call.method)
        assertEquals("/rest/v1/profiles", call.path)
        assertTrue(call.prefer.orEmpty().contains("resolution=merge-duplicates"), "prefer=${call.prefer}")
        assertEquals(
            JsonObject(mapOf("id" to JsonPrimitive(MockSupabase.USER_ID), "display_name" to JsonPrimitive("Ana"))),
            row(call.body)
        )
    }

    @Test
    fun displayNameReadsTheOwnRowBack() = runTest {
        val backend =
            MockSupabase(restHandler = { request ->
                if (request.method == HttpMethod.Get) {
                    json(
                        """[{"id":"${MockSupabase.USER_ID}","display_name":"Ana","created_at":"2026-12-12T10:00:00Z"}]"""
                    )
                } else {
                    respond("", HttpStatusCode.Created)
                }
            })
        val repository = repository(backend)

        repository.setDisplayName("Ana").getOrThrow()
        assertEquals(Result.success("Ana"), repository.displayName())

        val read = backend.restCalls().last()
        assertEquals(HttpMethod.Get, read.method)
        assertTrue(read.query.contains("id=eq.${MockSupabase.USER_ID}"), "query=${read.query}")
    }

    @Test
    fun displayNameIsNullWithoutARow() = runTest {
        assertEquals(Result.success(null), repository(MockSupabase()).displayName())
    }

    @Test
    fun ensureProfileInsertsOnlyTheIdAndKeepsAnExistingName() = runTest {
        val backend = MockSupabase()

        assertEquals(Result.success(Unit), repository(backend).ensureProfile())

        val call = backend.restCalls().single()
        assertEquals("/rest/v1/profiles", call.path)
        assertTrue(call.prefer.orEmpty().contains("resolution=ignore-duplicates"), "prefer=${call.prefer}")
        assertEquals(JsonObject(mapOf("id" to JsonPrimitive(MockSupabase.USER_ID))), row(call.body))
    }

    @Test
    fun invalidNamesFailWithoutARequest() = runTest {
        val backend = MockSupabase()
        val repository = repository(backend)

        for (name in listOf("", "   ", "x".repeat(ProfileRepository.MAX_NAME_LENGTH + 1))) {
            val error = repository.setDisplayName(name).exceptionOrNull() as RemoteError
            assertEquals(RemoteError.Kind.INVALID_INPUT, error.kind)
            assertEquals(listOf<Any>(ProfileRepository.MAX_NAME_LENGTH), error.messageArgs)
        }
        assertTrue(backend.requests.isEmpty())
        // Emoji count as one character each, like Postgres char_length.
        assertEquals(Result.success(Unit), repository.setDisplayName("🌿".repeat(ProfileRepository.MAX_NAME_LENGTH)))
        assertEquals(Result.success(Unit), repository.setDisplayName("x".repeat(ProfileRepository.MAX_NAME_LENGTH)))
    }

    @Test
    fun aServerErrorIsMappedToServer() = runTest {
        val backend =
            MockSupabase(restHandler = {
                json(
                    """{"code":"XX000","message":"boom","details":null,"hint":null}""",
                    HttpStatusCode.InternalServerError
                )
            })

        val error = repository(backend).setDisplayName("Ana").exceptionOrNull() as RemoteError

        assertEquals(RemoteError.Kind.SERVER, error.kind)
    }

    @Test
    fun offlineRepositoriesFailWithoutCrashing() = runTest {
        val provider = SupabaseProvider(url = "", anonKey = "")
        val repository = ProfileRepository(provider, AuthRepository(provider))

        for (result in listOf(repository.ensureProfile(), repository.setDisplayName("Ana"), repository.displayName())) {
            assertEquals(RemoteError.Kind.OFFLINE, (result.exceptionOrNull() as RemoteError).kind)
        }
    }
}

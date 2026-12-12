package app.unscroll.data.remote

import app.unscroll.data.remote.MockSupabase.Companion.json
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The answer PostgREST gives when a SQL function raises `raise exception '<code>' using errcode = 'P0001'`. */
fun MockRequestHandleScope.rpcError(code: String): HttpResponseData =
    json("""{"code":"P0001","details":null,"hint":null,"message":"$code"}""", HttpStatusCode.BadRequest)

/** A request body as a JSON object. Postgrest may send one row as an object or as a one-element array. */
fun MockSupabase.Recorded.bodyJson(): JsonObject = when (val parsed: JsonElement = Json.parseToJsonElement(body)) {
    is JsonArray -> parsed.single() as JsonObject
    else -> parsed as JsonObject
}

/** The recorded requests whose path ends with [path], for example `/rpc/join_group`. */
fun MockSupabase.callsTo(path: String): List<MockSupabase.Recorded> = restCalls().filter { it.path.endsWith(path) }

typealias RestHandler = MockRequestHandleScope.(HttpRequestData) -> HttpResponseData

/** A repository's provider and auth over one fake backend. */
class Remote(handler: RestHandler? = null) {
    val backend = MockSupabase(restHandler = handler)
    val provider = backend.provider()
    val auth = AuthRepository(provider)
}

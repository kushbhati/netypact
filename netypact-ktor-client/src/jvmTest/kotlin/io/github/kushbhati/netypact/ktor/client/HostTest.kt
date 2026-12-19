package io.github.kushbhati.netypact.ktor.client

import io.github.kushbhati.netypact.api.Callable
import io.github.kushbhati.netypact.api.Endpoint
import io.github.kushbhati.netypact.api.HttpVerb
import io.github.kushbhati.netypact.api.OutboundValues
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.reflect.typeOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HostTest {

    // Written the way the processor writes it, so the module needs no KSP.
    private fun interface GetNote {
        suspend fun get(id: Long): String
    }

    private val getNote = Callable(
        Endpoint(HttpVerb.GET, "/notes/{id}", resultType = typeOf<String>()),
    ) { send -> GetNote { id -> send(OutboundValues(path = mapOf("id" to id.toString()))) as String } }

    @Test
    fun `sends every call bound through it to its base URL`() = runBlocking {
        val sent = mutableListOf<String>()
        val client = HttpClient(
            MockEngine { request ->
                sent += "${request.url} ${request.headers[HttpHeaders.Accept]}"
                respond("note")
            },
        )

        val notes = client.host("https://api.example.com/v1", format = ContentType.Text.Plain)

        assertEquals("note", notes.bind(getNote).get(7))
        assertEquals(listOf("https://api.example.com/v1/notes/7 text/plain"), sent)
    }

    @Test
    fun `throws what refused makes of a non-2xx answer`() = runBlocking {
        val client = HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) })

        val notes = client.host("https://api.example.com") { IllegalStateException("refused ${it.status.value}") }

        val thrown = assertFailsWith<IllegalStateException> { notes.bind(getNote).get(7) }
        assertEquals("refused 404", thrown.message)
    }
}

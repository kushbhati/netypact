package io.github.kushbhati.netypact.ktor.server

import io.github.kushbhati.netypact.api.Endpoint
import io.github.kushbhati.netypact.api.HttpVerb
import io.github.kushbhati.netypact.api.Routable
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.reflect.typeOf
import kotlin.test.Test
import kotlin.test.assertEquals

class ContractsTest {

    // Written the way the processor writes them, so the module needs no KSP.
    private fun interface GetNote {
        suspend fun get(id: Long): String
    }

    private fun interface RemoveNote {
        suspend fun remove(id: Long)
    }

    private val getNote = Routable<GetNote>(
        Endpoint(HttpVerb.GET, "/notes/{id}", resultType = typeOf<String>()),
    ) { api, values -> api.get(values.value("id") { it.toLong() }) }

    private val removeNote = Routable<RemoveNote>(
        Endpoint(HttpVerb.DELETE, "/notes/{id}", success = 204),
    ) { api, values -> api.remove(values.value("id") { it.toLong() }) }

    @Test
    fun `serves every operation mounted in the block`() = testApplication {
        val removed = mutableListOf<Long>()

        application {
            routing {
                contracts {
                    mount(getNote, GetNote { id -> "note $id" })
                    mount(removeNote, RemoveNote { id -> removed += id })
                }
            }
        }

        val got = client.get("/notes/7")
        assertEquals(HttpStatusCode.OK, got.status)
        assertEquals("note 7", got.bodyAsText())

        assertEquals(HttpStatusCode.NoContent, client.delete("/notes/9").status)
        assertEquals(listOf(9L), removed)
    }
}

package io.github.kushbhati.netypact.ksp

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.configureKsp
import com.tschuchort.compiletesting.kspSourcesDir
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCompilerApi::class)
class OperationProcessorTest {

    @Test
    fun `binds every kind of member into one operation`() {
        val compiled = compile(
            """
            enum class Sort { NEWEST, OLDEST }

            @Serializable
            data class Note(val text: String)

            @ApiContract(HttpVerb.POST, "/boards/{board}/notes", success = 201)
            fun interface AddNote {
                suspend fun add(
                    @PathParam board: Uuid,
                    @QueryParam("order") sort: Sort?,
                    @RequestHeader("X-Trace") trace: String,
                    @RequestBody note: Note,
                ): Note
            }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)

        val generated = compiled.generated("AddNoteOperation.kt")
        assertContains(generated, "verb = HttpVerb.POST")
        assertContains(generated, "path = \"/boards/{board}/notes\"")
        assertContains(generated, "success = 201")
        assertContains(generated, "public val AddNoteRoutable: Routable<AddNote>")
        assertContains(generated, "public val AddNoteCallable: Callable<AddNote>")
        assertContains(generated, "values.value(\"board\") { Uuid.parse(it) }")
        assertContains(generated, "values.valueOrNull(\"order\") { sample.Sort.valueOf(it) }")
    }

    @Test
    fun `sends enums by name so valueOf reads them back`() {
        val compiled = compile(
            """
            enum class Sort { NEWEST; override fun toString() = "newest-first" }

            @ApiContract(HttpVerb.GET, "/notes")
            fun interface ListNotes {
                suspend fun list(@QueryParam sort: Sort): List<String>
            }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertContains(compiled.generated("ListNotesOperation.kt"), "\"sort\" to (sort).name")
    }

    @Test
    fun `joins @ApiPath prefixes onto the operation path`() {
        val compiled = compile(
            """
            @ApiPath("/v1")
            interface V1

            @ApiPath("/orgs/{org}")
            interface Orgs : V1

            @ApiContract(HttpVerb.DELETE, "/members/{member}")
            fun interface RemoveMember : Orgs {
                suspend fun remove(@PathParam org: String, @PathParam member: Long)
            }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertContains(compiled.generated("RemoveMemberOperation.kt"), "path = \"/v1/orgs/{org}/members/{member}\"")
    }

    @Test
    fun `reads only its own annotations, not ones sharing their names`() {
        val foreign = SourceFile.kotlin(
            "Foreign.kt",
            """
            package javax.ws.rs

            annotation class PathParam(val value: String)
            """.trimIndent(),
        )

        val compiled = compile(
            """
            @ApiContract(HttpVerb.GET, "/notes/{id}")
            fun interface GetNote {
                suspend fun get(@javax.ws.rs.PathParam("id") id: String): String
            }
            """,
            extra = listOf(foreign),
        )

        compiled.assertRejected("GetNote.id is not marked @PathParam, @QueryParam, @RequestHeader or @RequestBody")
    }

    @Test
    fun `rejects an @ApiContract that is not an interface`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes")
        abstract class ListNotes {
            abstract suspend fun list(): String
        }
        """,
    ).assertRejected("ListNotes is marked @ApiContract but is not an interface")

    @Test
    fun `rejects an @ApiContract that is not a fun interface`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes")
        interface ListNotes {
            suspend fun list(): String
        }
        """,
    ).assertRejected("ListNotes is marked @ApiContract but is not a fun interface")

    @Test
    fun `rejects an operation that is not suspend`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes")
        fun interface ListNotes {
            fun list(): String
        }
        """,
    ).assertRejected("ListNotes.list is not suspend")

    @Test
    fun `rejects an operation with more than one call`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes")
        fun interface ListNotes {
            suspend fun list(): String
            suspend fun count(): Int
        }
        """,
    ).assertRejected("ListNotes declares 2 abstract functions")

    @Test
    fun `rejects a path that does not start with a slash`() = compile(
        """
        @ApiContract(HttpVerb.GET, "notes")
        fun interface ListNotes {
            suspend fun list(): String
        }
        """,
    ).assertRejected("ListNotes is mounted on 'notes', which does not start with '/'")

    @Test
    fun `rejects a placeholder no member claims`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes/{id}")
        fun interface GetNote {
            suspend fun get(): String
        }
        """,
    ).assertRejected("Path '/notes/{id}' has {id}, which GetNote declares no @PathParam member for")

    @Test
    fun `rejects a path member with no placeholder`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes")
        fun interface GetNote {
            suspend fun get(@PathParam id: String): String
        }
        """,
    ).assertRejected("GetNote marks 'id' @PathParam, but '/notes' has no such placeholder")

    @Test
    fun `rejects more than one body`() = compile(
        """
        @ApiContract(HttpVerb.POST, "/notes")
        fun interface AddNote {
            suspend fun add(@RequestBody first: String, @RequestBody second: String): String
        }
        """,
    ).assertRejected("AddNote marks more than one member @RequestBody")

    @Test
    fun `rejects a member type a URL cannot carry`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes")
        fun interface ListNotes {
            suspend fun list(@QueryParam tags: List<String>): String
        }
        """,
    ).assertRejected("ListNotes.tags cannot be carried in a URL or header")

    @Test
    fun `rejects a member with two marks`() = compile(
        """
        @ApiContract(HttpVerb.GET, "/notes/{id}")
        fun interface GetNote {
            suspend fun get(@PathParam @QueryParam id: String): String
        }
        """,
    ).assertRejected("GetNote.id carries more than one mark")

    @Test
    fun `rejects an operation under two @ApiPath interfaces`() = compile(
        """
        @ApiPath("/a")
        interface A

        @ApiPath("/b")
        interface B

        @ApiContract(HttpVerb.GET, "/notes")
        fun interface ListNotes : A, B {
            suspend fun list(): String
        }
        """,
    ).assertRejected("ListNotes is under more than one @ApiPath")

    private class Compiled(
        val result: JvmCompilationResult,
        private val compilation: KotlinCompilation,
    ) {
        fun generated(file: String): String =
            compilation.kspSourcesDir.walkTopDown().single { it.name == file }.readText()

        fun assertRejected(message: String) {
            assertEquals(ExitCode.COMPILATION_ERROR, result.exitCode, result.messages)
            assertTrue(message in result.messages, "Expected \"$message\" in:\n${result.messages}")
        }
    }

    private fun compile(body: String, extra: List<SourceFile> = emptyList()): Compiled {
        val source = SourceFile.kotlin(
            "Sample.kt",
            """
            |package sample
            |
            |import io.github.kushbhati.netypact.api.*
            |import kotlinx.serialization.Serializable
            |import kotlin.uuid.Uuid
            |
            |${body.trimIndent()}
            """.trimMargin(),
        )

        val compilation = KotlinCompilation().apply {
            sources = listOf(source) + extra
            inheritClassPath = true
            jvmTarget = "21"
            messageOutputStream = java.io.OutputStream.nullOutputStream()
            configureKsp {
                symbolProcessorProviders += OperationProcessorProvider()
            }
        }

        return Compiled(compilation.compile(), compilation)
    }
}

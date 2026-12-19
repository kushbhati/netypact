package io.github.kushbhati.netypact.ksp

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.KotlinCompilation.ExitCode
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.configureKsp
import com.tschuchort.compiletesting.kspSourcesDir
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCompilerApi::class)
class MappingProcessorTest {

    @Test
    fun `mounts top-level mappings with mountDefault`() {
        val compiled = compile(
            """
            import sample.app.mountDefault

            @ApiMapping
            val addNote = AddNote { text -> "added ${'$'}text" }

            suspend fun everyNote() = listOf("first")

            @ApiMapping
            val listNotes: ListNotes = ListNotes(::everyNote)

            fun mounted() = serving { it.mountDefault() }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertEquals(listOf("POST /notes: added hi", "GET /notes: [first]"), compiled.mounted())

        val default = compiled.generated("NetypactDefaultMount.kt")
        assertContains(default, "package sample.app")
        assertContains(default, "public fun io.github.kushbhati.netypact.api.Mounter.mountDefault() {")
        assertContains(default, "mount(sample.AddNoteRoutable, sample.server.addNote)")
    }

    @Test
    fun `mounts an object's mappings with mount`() {
        val compiled = compile(
            """
            import io.github.kushbhati.netypact.mount.mount

            @ApiMapper
            object NoteRoutes {
                @ApiMapping
                val add = AddNote { text -> "added ${'$'}text" }

                @ApiMapping
                val remove = RemoveNote { id -> }

                val notMapped = ListNotes { listOf("never") }
            }

            fun mounted() = serving { it.mount(NoteRoutes) }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertEquals(listOf("POST /notes: added hi", "DELETE /notes/{id}: kotlin.Unit"), compiled.mounted())

        val mapper = compiled.generated("SampleServerNoteRoutesMapping.kt")
        assertContains(mapper, "package io.github.kushbhati.netypact.mount")
        assertContains(
            mapper,
            "public fun io.github.kushbhati.netypact.api.Mounter.mount(mapper: sample.server.NoteRoutes) {",
        )
        assertContains(mapper, "mount(sample.AddNoteRoutable, mapper.add)")
    }

    @Test
    fun `mounts a class's mappings through the instance passed in`() {
        val compiled = compile(
            """
            import io.github.kushbhati.netypact.mount.mount

            @ApiMapper
            class NoteRoutes(private val prefix: String) {
                @ApiMapping
                val add = AddNote { text -> "${'$'}prefix ${'$'}text" }
            }

            fun mounted() = serving { it.mount(NoteRoutes("noted")) }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertEquals(listOf("POST /notes: noted hi"), compiled.mounted())
    }

    @Test
    fun `mounts every contract a mapping's type implements`() {
        val compiled = compile(
            """
            import sample.app.mountDefault

            object Notes : AddNote, ListNotes {
                override suspend fun add(text: String) = "added ${'$'}text"
                override suspend fun list() = listOf("first")
            }

            @ApiMapping
            val notes = Notes

            fun mounted() = serving { it.mountDefault() }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertEquals(listOf("POST /notes: added hi", "GET /notes: [first]"), compiled.mounted())
    }

    @Test
    fun `mounts contracts from a dependency`() {
        val library = KotlinCompilation().apply {
            sources = listOf(contracts())
            inheritClassPath = true
            jvmTarget = "21"
            messageOutputStream = java.io.OutputStream.nullOutputStream()
            configureKsp { symbolProcessorProviders += OperationProcessorProvider() }
        }.compile()
        assertEquals(ExitCode.OK, library.exitCode, library.messages)

        val compiled = compile(
            """
            import sample.app.mountDefault

            @ApiMapping
            val listNotes = ListNotes { listOf("from a jar") }

            fun mounted() = serving { it.mountDefault() }
            """,
            library = library.outputDirectory,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertEquals(listOf("GET /notes: [from a jar]"), compiled.mounted())
    }

    @Test
    fun `needs no package option when every mapping is in a mapper`() {
        val compiled = compile(
            """
            import io.github.kushbhati.netypact.mount.mount

            @ApiMapper
            object NoteRoutes {
                @ApiMapping
                val list = ListNotes { listOf("first") }
            }

            fun mounted() = serving { it.mount(NoteRoutes) }
            """,
            options = emptyMap(),
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertEquals(listOf("GET /notes: [first]"), compiled.mounted())
        assertTrue(compiled.files().none { it.name == "NetypactDefaultMount.kt" })
    }

    @Test
    fun `keeps the mounting of an internal mapper internal`() {
        val compiled = compile(
            """
            import io.github.kushbhati.netypact.mount.mount

            @ApiMapper
            internal object NoteRoutes {
                @ApiMapping
                val list = ListNotes { listOf("first") }
            }

            fun mounted() = serving { it.mount(NoteRoutes) }
            """,
        )

        assertEquals(ExitCode.OK, compiled.result.exitCode, compiled.result.messages)
        assertContains(compiled.generated("SampleServerNoteRoutesMapping.kt"), "internal fun ")
    }

    @Test
    fun `rejects a mapping whose type is not a contract`() = compile(
        """
        @ApiMapping
        val notes = listOf("first")
        """,
    ).assertRejected("notes is a kotlin.collections.List<kotlin.String>, which is not an @ApiContract")

    @Test
    fun `rejects a nullable mapping`() = compile(
        """
        @ApiMapping
        val notes: ListNotes? = null
        """,
    ).assertRejected("notes is nullable; a mapping must hold an implementation")

    @Test
    fun `rejects a var`() = compile(
        """
        @ApiMapping
        var notes = ListNotes { listOf("first") }
        """,
    ).assertRejected("notes is a var; a mapping is mounted once, so make it a val")

    @Test
    fun `rejects a private mapping`() = compile(
        """
        @ApiMapping
        private val notes = ListNotes { listOf("first") }
        """,
    ).assertRejected("notes is not visible to the generated code that mounts it")

    @Test
    fun `rejects an extension property`() = compile(
        """
        @ApiMapping
        val String.notes get() = ListNotes { listOf(this) }
        """,
    ).assertRejected("notes is an extension; a mapping cannot say what to read it on")

    @Test
    fun `rejects a mapping in a container that is not a mapper`() = compile(
        """
        object NoteRoutes {
            @ApiMapping
            val list = ListNotes { listOf("first") }
        }
        """,
    ).assertRejected(
        "NoteRoutes.list is marked @ApiMapping inside NoteRoutes, which is not @ApiMapper; " +
            "mark NoteRoutes @ApiMapper, or move list to the top level",
    )

    @Test
    fun `rejects a mapper that is not a class or object`() = compile(
        """
        @ApiMapper
        interface NoteRoutes {
            @ApiMapping
            val list: ListNotes
        }
        """,
    ).assertRejected("NoteRoutes is marked @ApiMapper but is not a class or object")

    @Test
    fun `rejects a generic mapper`() = compile(
        """
        @ApiMapper
        class NoteRoutes<T> {
            @ApiMapping
            val list = ListNotes { listOf("first") }
        }
        """,
    ).assertRejected("NoteRoutes is generic; a mapper cannot say which NoteRoutes to mount")

    @Test
    fun `rejects a private mapper`() = compile(
        """
        @ApiMapper
        private object NoteRoutes {
            @ApiMapping
            val list = ListNotes { listOf("first") }
        }
        """,
    ).assertRejected("NoteRoutes is not visible to the generated code that mounts it")

    @Test
    fun `rejects a mapper that holds no mapping`() = compile(
        """
        @ApiMapper
        object NoteRoutes {
            val list = ListNotes { listOf("first") }
        }
        """,
    ).assertRejected("NoteRoutes is marked @ApiMapper but holds no @ApiMapping property")

    @Test
    fun `rejects a contract mapped twice`() = compile(
        """
        @ApiMapping
        val first = ListNotes { listOf("first") }

        @ApiMapper
        object NoteRoutes {
            @ApiMapping
            val again = ListNotes { listOf("again") }
        }
        """,
    ).assertRejected("sample.ListNotes is mapped more than once; a server serves each contract at one place")

    @Test
    fun `rejects top-level mappings without a package for mountDefault`() = compile(
        """
        @ApiMapping
        val notes = ListNotes { listOf("first") }
        """,
        options = emptyMap(),
    ).assertRejected("Top-level @ApiMapping needs the KSP option netypact.mountPackage")

    /** The contracts every test maps, in a package of their own. */
    private fun contracts() = SourceFile.kotlin(
        "Contracts.kt",
        """
        package sample

        import io.github.kushbhati.netypact.api.*

        @ApiContract(HttpVerb.POST, "/notes")
        fun interface AddNote {
            suspend fun add(@RequestBody text: String): String
        }

        @ApiContract(HttpVerb.GET, "/notes")
        fun interface ListNotes {
            suspend fun list(): List<String>
        }

        @ApiContract(HttpVerb.DELETE, "/notes/{id}")
        fun interface RemoveNote {
            suspend fun remove(@PathParam id: Long)
        }
        """.trimIndent(),
    )

    /**
     * The server, in a package apart from the contracts as it would be in a
     * module apart from them. Leading `import` lines of [body] join the file's
     * own, so a test imports the generated functions it calls. `serving` runs a block against a [Mounter] that serves everything
     * mounted on it once, with the body `hi` and every path value `7`, and
     * keeps what each answered.
     */
    private fun server(body: String): SourceFile {
        val lines = body.trimIndent().lines()
        val imports = lines.takeWhile { it.startsWith("import ") || it.isBlank() }

        return SourceFile.kotlin(
            "Server.kt",
            """
            |package sample.server
            |
            |import io.github.kushbhati.netypact.api.*
            |import sample.*
            |import kotlin.coroutines.Continuation
            |import kotlin.coroutines.EmptyCoroutineContext
            |import kotlin.coroutines.startCoroutine
            |${imports.joinToString("\n")}
            |
            |fun serving(block: (Mounter) -> Unit): List<String> {
            |    val answers = mutableListOf<String>()
            |    block(
            |        object : Mounter {
            |            override fun <A> mount(routable: Routable<A>, api: A) {
            |                val answer = now { routable.serve(api, { "7" }, { null }, "hi") }
            |                answers += "${'$'}{routable.endpoint.verb} ${'$'}{routable.endpoint.path}: ${'$'}answer"
            |            }
            |        },
            |    )
            |    return answers
            |}
            |
            |// Nothing the tests serve suspends, so the block finishes before this returns.
            |fun <T> now(block: suspend () -> T): T {
            |    var result: Result<T>? = null
            |    block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
            |    return result!!.getOrThrow()
            |}
            |
            |${lines.drop(imports.size).joinToString("\n")}
            """.trimMargin(),
        )
    }

    private class Compiled(
        val result: JvmCompilationResult,
        private val compilation: KotlinCompilation,
    ) {
        fun mounted(): Any? =
            result.classLoader.loadClass("sample.server.ServerKt").getMethod("mounted").invoke(null)

        fun files(): List<File> = compilation.kspSourcesDir.walkTopDown().filter { it.isFile }.toList()

        fun generated(file: String): String = files().single { it.name == file }.readText()

        fun assertRejected(message: String) {
            assertEquals(ExitCode.COMPILATION_ERROR, result.exitCode, result.messages)
            assertTrue(message in result.messages, "Expected \"$message\" in:\n${result.messages}")
        }
    }

    /**
     * Compiles [body] as the server. The contracts compile with it, unless
     * [library] holds them already compiled, as a dependency would.
     */
    private fun compile(
        body: String,
        options: Map<String, String> = mapOf(MOUNT_PACKAGE_OPTION to "sample.app"),
        library: File? = null,
    ): Compiled {
        val compilation = KotlinCompilation().apply {
            sources = listOfNotNull(contracts().takeIf { library == null }, server(body))
            inheritClassPath = true
            library?.let { classpaths = classpaths + it }
            jvmTarget = "21"
            messageOutputStream = java.io.OutputStream.nullOutputStream()
            configureKsp {
                symbolProcessorProviders += OperationProcessorProvider()
                symbolProcessorProviders += MappingProcessorProvider()
                processorOptions.putAll(options)
            }
        }

        return Compiled(compilation.compile(), compilation)
    }
}

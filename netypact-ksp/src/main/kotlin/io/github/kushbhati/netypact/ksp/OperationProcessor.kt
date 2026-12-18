package io.github.kushbhati.netypact.ksp

import com.google.devtools.ksp.getDeclaredFunctions
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.JvmPlatformInfo
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSValueParameter
import com.google.devtools.ksp.symbol.Modifier

class OperationProcessorProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        OperationProcessor(
            environment.codeGenerator,
            environment.logger,
            jvm = environment.platforms.any { it is JvmPlatformInfo },
        )
}

class OperationProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val jvm: Boolean = true,
) : SymbolProcessor {

    override fun process(resolver: Resolver): List<KSAnnotated> {
        resolver.getSymbolsWithAnnotation(CONTRACT)
            .filterIsInstance<KSClassDeclaration>()
            .forEach { operation -> write(operation) }

        return emptyList()
    }

    private fun write(operation: KSClassDeclaration) {
        val name = operation.symbolName()
        val rendered = operationOf(operation) ?: return

        codeGenerator.createNewFile(
            Dependencies(aggregating = false, *rendered.sources.toTypedArray()),
            operation.packageName.asString(),
            "${name}Operation",
        ).writer().use { out ->
            out.write("package ${operation.packageName.asString()}\n\n")
            IMPORTS.forEach { out.write("import $it\n") }
            out.write("\n")
            out.write(rendered.source)
        }

        val packageName = operation.packageName.asString()

        codeGenerator.createNewFile(
            Dependencies(aggregating = false, *rendered.sources.toTypedArray()),
            MOUNT_PACKAGE,
            mountFileName(packageName, name),
        ).writer().use { out ->
            out.write(mounter(packageName, name, operation.nestedName(), jvm))
        }
    }

    private fun operationOf(operation: KSClassDeclaration): Rendered? {
        val name = operation.nestedName()
        val api = operation.annotations.firstOrNull { it.netypactName() == "ApiContract" } ?: return null

        if (operation.classKind != ClassKind.INTERFACE) {
            return error(operation, "$name is marked @ApiContract but is not an interface")
        }

        // The generated Callable implements the operation as a lambda, which
        // only a fun interface can be built from.
        if (Modifier.FUN !in operation.modifiers) {
            return error(operation, "$name is marked @ApiContract but is not a fun interface")
        }

        val verb = api.enumArgument("verb") ?: return error(operation, "$name has no verb")
        val declaredPath = api.argument<String>("path").orEmpty()
        val success = api.argument<Int>("success") ?: 200
        val empty = api.argument<Int>("empty") ?: 204

        val scopes = scopes(operation) ?: return null
        val path = scopes.joinToString("") { it.apiPath().orEmpty() } + declaredPath

        if (!path.startsWith("/")) {
            return error(operation, "$name is mounted on '$path', which does not start with '/'")
        }

        val abstract = operation.getDeclaredFunctions().filter { it.isAbstract }.toList()
        val function = abstract.singleOrNull() ?: return error(
            operation,
            "$name declares ${abstract.size} abstract functions; an operation is one call, so it declares one",
        )

        if (Modifier.SUSPEND !in function.modifiers) {
            return error(operation, "$name.${function.simpleName.asString()} is not suspend")
        }

        val members = function.parameters.mapNotNull { member(operation, it) }
        if (members.size != function.parameters.size) return null

        if (!claimsEveryPlaceholder(operation, name, path, members)) return null

        if (members.filterIsInstance<Member.Body>().size > 1) {
            return error(operation, "$name marks more than one member @RequestBody")
        }

        val unsupported = members.filter { member ->
            when (member) {
                is Member.Body -> false
                is Member.Path -> member.parser == null
                is Member.Query -> member.parser == null
                is Member.Header -> member.parser == null
            }
        }
        unsupported.forEach {
            report(operation, "$name.${it.parameter} cannot be carried in a URL or header; use String, Int, Long, Boolean, Double, Uuid or an enum")
        }
        if (unsupported.isNotEmpty()) return null

        val result = function.returnType?.resolve()
            ?: return error(operation, "$name does not say what it answers with")

        return Rendered(
            source = render(
                name = operation.symbolName(),
                type = name,
                function = function.simpleName.asString(),
                verb = verb,
                path = path,
                members = members,
                carried = result.makeNotNullable().source().takeIf { it != UNIT },
                optional = result.isMarkedNullable,
                success = success,
                empty = empty,
            ),
            sources = sourcesOf(operation, scopes),
        )
    }

    private fun scopes(operation: KSClassDeclaration): List<KSClassDeclaration>? {
        val direct = operation.superTypes
            .mapNotNull { it.resolve().declaration as? KSClassDeclaration }
            .filter { it.apiPath() != null }
            .toList()

        return when (direct.size) {
            0 -> emptyList()
            1 -> scopes(direct.single())?.plus(direct.single())
            else -> error(
                operation,
                "${operation.nestedName()} is under more than one @ApiPath " +
                    "(${direct.joinToString { it.simpleName.asString() }}); they have no order",
            )
        }
    }

    private fun claimsEveryPlaceholder(
        operation: KSClassDeclaration,
        name: String,
        path: String,
        members: List<Member>,
    ): Boolean {
        val placeholders = PLACEHOLDER.findAll(path).map { it.groupValues[1] }.toList()
        val claimed = members.filterIsInstance<Member.Path>().map { it.name }

        (placeholders - claimed.toSet()).forEach {
            report(operation, "Path '$path' has {$it}, which $name declares no @PathParam member for")
        }
        (claimed - placeholders.toSet()).forEach {
            report(operation, "$name marks '$it' @PathParam, but '$path' has no such placeholder")
        }

        return placeholders.toSet() == claimed.toSet()
    }

    private fun member(operation: KSClassDeclaration, parameter: KSValueParameter): Member? {
        val name = parameter.name!!.asString()
        val type = parameter.type.resolve()
        val declared = type.declaration.qualifiedName?.asString().orEmpty()
        val source = type.source()
        val enum = (type.declaration as? KSClassDeclaration)?.classKind == ClassKind.ENUM_CLASS
        val parser = parserOf(declared, enum)

        val read = parameter.annotations.mapNotNull {
            when (it.netypactName()) {
                "PathParam" -> Member.Path(name, source, it.named(name), declared, parser, enum)
                "QueryParam" -> Member.Query(name, source, it.named(name), declared, parser, enum, type.isMarkedNullable)
                "RequestHeader" -> Member.Header(name, source, it.named(name), declared, parser, enum, type.isMarkedNullable)
                "RequestBody" -> Member.Body(name, source)
                else -> null
            }
        }.toList()

        return when (read.size) {
            1 -> read.single()
            0 -> error(
                operation,
                "${operation.nestedName()}.$name is not marked @PathParam, @QueryParam, " +
                    "@RequestHeader or @RequestBody",
            )
            else -> error(operation, "${operation.nestedName()}.$name carries more than one mark")
        }
    }

    private fun sourcesOf(
        operation: KSClassDeclaration,
        scopes: List<KSClassDeclaration>,
    ): List<KSFile> = buildList {
        operation.containingFile?.let(::add)
        scopes.forEach { scope -> scope.containingFile?.let(::add) }
    }.distinct()

    /**
     * This annotation's simple name when it is one of Netypact's own, and null
     * otherwise — so a JAX-RS `@PathParam` or a Swagger `@Api` on the same
     * declaration is never read as ours.
     */
    private fun KSAnnotation.netypactName(): String? {
        val short = shortName.asString()
        if (short !in OWN) return null
        val qualified = annotationType.resolve().declaration.qualifiedName?.asString()
        return short.takeIf { qualified == "$PACKAGE.$short" }
    }

    private fun KSAnnotation.named(fallback: String): String =
        argument<String>("name").orEmpty().ifEmpty { fallback }

    private fun KSClassDeclaration.symbolName(): String = nestedName().replace(".", "")

    private fun KSClassDeclaration.nestedName(): String =
        generateSequence(this) { it.parentDeclaration as? KSClassDeclaration }
            .toList()
            .asReversed()
            .joinToString(".") { it.simpleName.asString() }

    private fun KSClassDeclaration.apiPath(): String? = annotations
        .firstOrNull { it.netypactName() == "ApiPath" }
        ?.argument<String>("path")

    private fun <T> error(at: KSClassDeclaration, message: String): T? {
        report(at, message)
        return null
    }

    private fun report(at: KSClassDeclaration, message: String) = logger.error(message, at)

    private data class Rendered(val source: String, val sources: List<KSFile>)

    private companion object {
        const val PACKAGE = "io.github.kushbhati.netypact.api"

        const val CONTRACT = "$PACKAGE.ApiContract"

        const val UNIT = "kotlin.Unit"

        val PLACEHOLDER = Regex("""\{([^}]+)}""")

        val OWN = setOf("ApiContract", "ApiPath", "PathParam", "QueryParam", "RequestHeader", "RequestBody")

        val IMPORTS = listOf(
            "io.github.kushbhati.netypact.api.Callable",
            "io.github.kushbhati.netypact.api.Endpoint",
            "io.github.kushbhati.netypact.api.HttpVerb",
            "io.github.kushbhati.netypact.api.OutboundValues",
            "io.github.kushbhati.netypact.api.Routable",
            "kotlin.reflect.typeOf",
            "kotlin.uuid.Uuid",
        )
    }
}

package io.github.kushbhati.netypact.ksp

import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.Variance

internal inline fun <reified T> KSAnnotation.argument(name: String): T? =
    arguments.firstOrNull { it.name?.asString() == name }?.value as? T

internal fun KSAnnotation.enumArgument(name: String): String? =
    when (val value = arguments.firstOrNull { it.name?.asString() == name }?.value) {
        is KSType -> value.declaration.simpleName.asString()
        else -> value?.toString()?.substringAfterLast('.')
    }

/** This declaration's name inside its package, such as `Boards.ListBoards`. */
internal fun KSClassDeclaration.nestedName(): String =
    generateSequence(this) { it.parentDeclaration as? KSClassDeclaration }
        .toList()
        .asReversed()
        .joinToString(".") { it.simpleName.asString() }

/** [nestedName] without its dots, the stem of every generated symbol: `BoardsListBoards`. */
internal fun KSClassDeclaration.symbolName(): String = nestedName().replace(".", "")

internal fun KSType.source(): String {
    val name = declaration.qualifiedName?.asString() ?: declaration.simpleName.asString()

    val parameters = arguments.takeIf { it.isNotEmpty() }?.joinToString(", ", "<", ">") { argument ->
        when (argument.variance) {
            Variance.STAR -> "*"
            else -> argument.type?.resolve()?.source() ?: "*"
        }
    }.orEmpty()

    return "$name$parameters${if (isMarkedNullable) "?" else ""}"
}

internal sealed interface Member {

    val parameter: String

    val source: String

    data class Path(
        override val parameter: String,
        override val source: String,
        val name: String,
        val type: String,
        val parser: String?,
        val enum: Boolean,
    ) : Member

    data class Query(
        override val parameter: String,
        override val source: String,
        val name: String,
        val type: String,
        val parser: String?,
        val enum: Boolean,
        val optional: Boolean,
    ) : Member

    data class Header(
        override val parameter: String,
        override val source: String,
        val name: String,
        val type: String,
        val parser: String?,
        val enum: Boolean,
        val optional: Boolean,
    ) : Member

    data class Body(override val parameter: String, override val source: String) : Member
}

internal fun parserOf(type: String, enum: Boolean): String? = when {
    type == "kotlin.String" -> ""
    type == "kotlin.Int" -> " { it.toInt() }"
    type == "kotlin.Long" -> " { it.toLong() }"
    type == "kotlin.Boolean" -> " { it.toBooleanStrict() }"
    type == "kotlin.Double" -> " { it.toDouble() }"
    type == "kotlin.uuid.Uuid" -> " { Uuid.parse(it) }"
    enum -> " { $type.valueOf(it) }"
    else -> null
}

// Enums travel by `name`, the same spelling `valueOf` reads back on the other
// end; `toString()` can be overridden and would break the round trip.
private fun textOf(type: String, enum: Boolean, expression: String): String = when {
    type == "kotlin.String" -> expression
    enum -> "($expression).name"
    else -> "($expression).toString()"
}

internal fun render(
    name: String,
    type: String,
    function: String,
    verb: String,
    path: String,
    members: List<Member>,
    carried: String?,
    optional: Boolean,
    success: Int,
    empty: Int,
): String {
    val body = members.filterIsInstance<Member.Body>().singleOrNull()

    return """
        |${endpoint(name, verb, path, body, carried, optional, success, empty)}
        |
        |${routable(name, type, function, members)}
        |
        |${callable(name, type, members, carried, optional)}
        |
    """.trimMargin()
}

private fun endpoint(
    name: String,
    verb: String,
    path: String,
    body: Member.Body?,
    carried: String?,
    optional: Boolean,
    success: Int,
    empty: Int,
): String = """
    |internal val ${name}Endpoint: Endpoint = Endpoint(
    |    verb = HttpVerb.$verb,
    |    path = "$path",
    |    bodyType = ${body?.let { "typeOf<${it.source}>()" } ?: "null"},
    |    resultType = ${carried?.let { "typeOf<$it>()" } ?: "null"},
    |    success = $success,
    |    empty = ${if (optional) "$empty" else "null"},
    |)
""".trimMargin()

private fun routable(name: String, type: String, function: String, members: List<Member>): String {
    val arguments = members.joinToString("\n") { member ->
        val value = when (member) {
            is Member.Body -> "values.body as ${member.source}"
            is Member.Path -> """values.value("${member.name}")${member.parser}"""
            is Member.Query -> read(member.parser, member.optional, "value", member.name)
            is Member.Header -> read(member.parser, member.optional, "header", member.name)
        }
        "        ${member.parameter} = $value,"
    }

    return """
        |public val ${name}Routable: Routable<$type> = Routable(${name}Endpoint) { api, values ->
        |    api.$function(
        |$arguments
        |    )
        |}
    """.trimMargin()
}

/**
 * The `mountRoute` overloads for one contract, written into [MOUNT_PACKAGE] so
 * that one import reaches every contract's overloads, whichever module or
 * package declares the contract.
 *
 * [packageName] is the contract's package, [name] its generated symbol name and
 * [type] its name nested inside that package.
 */
internal fun mounter(packageName: String, name: String, type: String, jvm: Boolean): String {
    // Written out in full rather than imported, so no name in the contract's
    // package can collide with one here.
    val contract = "$packageName.$type"
    val routable = "$packageName.${name}Routable"

    // Two overloads. The plain one serves `mountRoute(impl)`, chosen by the
    // type of the argument. The generic one serves `mountRoute<AddNote> { ... }`:
    // `T` only picks the overload, dropping every one whose bound AddNote does
    // not meet, and the parameter stays the contract rather than `T` because
    // Kotlin converts a lambda to a fun interface only where the parameter is
    // declared as that interface.
    //
    // On the JVM both erase to the same method, so the generic one is renamed
    // there. Other platforms tell them apart without help, and reject @JvmName
    // in code generated for one of their targets alone.
    val rename = if (jvm) "@kotlin.jvm.JvmName(\"mountRoute$name\")\n" else ""

    return """
        |package $MOUNT_PACKAGE
        |
        |public fun $MOUNTER.mountRoute(api: $contract): Unit = mount($routable, api)
        |
        |${rename}public fun <T : $contract> $MOUNTER.mountRoute(api: $contract): Unit = mount($routable, api)
        |
    """.trimMargin()
}

/**
 * The generated file holding [mounter]'s or [caller]'s output, named after the contract's
 * full name. Every module writes into the same package, and on the JVM each
 * file becomes a class, so two files with one name would hide each other.
 */
internal fun mountFileName(packageName: String, name: String, suffix: String = "Mount"): String =
    packageName.split('.').filter { it.isNotEmpty() }
        .joinToString("") { segment -> segment.replaceFirstChar { it.uppercaseChar() } } + name + suffix

/**
 * The `bindCall` overload for one contract, written into [CALL_PACKAGE] for the
 * same reason [mounter] writes into [MOUNT_PACKAGE].
 *
 * `T` only picks the overload, as in [mounter]'s generic one. It is also the
 * type of the unused parameter, because Kotlin treats overloads whose only
 * difference is a type parameter's bound as one function declared twice: the
 * parameter makes the signatures differ, on the JVM by erasure and elsewhere
 * by the bound itself.
 */
internal fun caller(packageName: String, name: String, type: String): String {
    val contract = "$packageName.$type"
    val callable = "$packageName.${name}Callable"

    return """
        |package $CALL_PACKAGE
        |
        |public fun <T : $contract> $HOST.bindCall(unused: T? = null): $contract = bind($callable)
        |
    """.trimMargin()
}

internal const val MOUNT_PACKAGE = "io.github.kushbhati.netypact.mount"

internal const val MOUNTER = "io.github.kushbhati.netypact.api.Mounter"

internal const val CALL_PACKAGE = "io.github.kushbhati.netypact.call"

internal const val HOST = "io.github.kushbhati.netypact.api.Host"

private fun callable(
    name: String,
    type: String,
    members: List<Member>,
    carried: String?,
    optional: Boolean,
): String {
    val parameters = members.joinToString(", ") { it.parameter }
        .takeIf { it.isNotEmpty() }?.let { "$it ->" }.orEmpty()

    val arguments = buildList {
        writes(members.filterIsInstance<Member.Path>().map { it.toWrite() })?.let { add("            path = $it,") }
        writes(members.filterIsInstance<Member.Query>().map { it.toWrite() })?.let { add("            query = $it,") }
        writes(members.filterIsInstance<Member.Header>().map { it.toWrite() })?.let { add("            headers = $it,") }
        members.filterIsInstance<Member.Body>().singleOrNull()?.let { add("            body = ${it.parameter},") }
    }.joinToString("\n")

    val outbound = if (arguments.isEmpty()) "OutboundValues()" else "OutboundValues(\n$arguments\n        )"

    val cast = carried?.let { " as $it${if (optional) "?" else ""}" }.orEmpty()

    val suppress = if (carried?.contains('<') == true) "@Suppress(\"UNCHECKED_CAST\")\n" else ""

    return """
        |${suppress}public val ${name}Callable: Callable<$type> = Callable(${name}Endpoint) { send ->
        |    $type { $parameters
        |        send($outbound)$cast
        |    }
        |}
    """.trimMargin()
}

private fun read(
    parser: String?,
    optional: Boolean,
    source: String,
    name: String,
): String =
    if (optional) """values.${source}OrNull("$name")$parser""" else """values.$source("$name")$parser"""

private data class Write(val name: String, val type: String, val enum: Boolean, val optional: Boolean, val value: String)

private fun Member.Path.toWrite() = Write(name, type, enum, optional = false, value = parameter)

private fun Member.Query.toWrite() = Write(name, type, enum, optional, parameter)

private fun Member.Header.toWrite() = Write(name, type, enum, optional, parameter)

private fun writes(entries: List<Write>): String? = when {
    entries.isEmpty() -> null

    entries.none { it.optional } -> entries.joinToString(", ", "mapOf(", ")") { entry ->
        """"${entry.name}" to ${textOf(entry.type, entry.enum, entry.value)}"""
    }

    else -> entries.joinToString(
        separator = "\n",
        prefix = "buildMap {\n",
        postfix = "\n            }",
    ) { entry ->
        if (entry.optional) {
            """                ${entry.value}?.let { put("${entry.name}", ${textOf(entry.type, entry.enum, "it")}) }"""
        } else {
            """                put("${entry.name}", ${textOf(entry.type, entry.enum, entry.value)})"""
        }
    }
}

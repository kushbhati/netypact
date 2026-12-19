package io.github.kushbhati.netypact.ksp

/**
 * `mount(mapper)` for one `@ApiMapper`: every mapping it holds. It goes
 * into [MOUNT_PACKAGE] beside the `mountRoute` overloads, so the same import
 * reaches both. An object is passed by name, a class as an instance.
 */
internal fun renderMapper(holder: Holder, held: List<Mapping>): String = buildString {
    // Public unless that would expose an internal mapper in its signature.
    val visibility = if (holder.internal) "internal" else "public"

    append("package $MOUNT_PACKAGE\n\n")
    append("$visibility fun $MOUNTER.mount(mapper: ${holder.type}) {\n")
    held.forEach { append("    mount(${it.routable}, ${it.api("mapper")})\n") }
    append("}\n")
}

/**
 * The [holder]'s file, named after its full name for the reason
 * [mountFileName] gives, and with its own suffix so a mapper never takes
 * the name of a contract's file.
 */
internal fun holderFileName(holder: Holder): String =
    mountFileName(holder.packageName, holder.symbol, suffix = "Mapping")

/**
 * `mountDefault()` for the module's top-level mappings. It takes nothing: each
 * mapping is read by its package.
 */
internal fun renderDefault(target: String, top: List<Mapping>): String = buildString {
    append("package $target\n\n")
    append("public fun $MOUNTER.mountDefault() {\n")
    top.forEach { append("    mount(${it.routable}, ${it.api("")})\n") }
    append("}\n")
}

internal const val DEFAULT_FILE = "NetypactDefaultMount"

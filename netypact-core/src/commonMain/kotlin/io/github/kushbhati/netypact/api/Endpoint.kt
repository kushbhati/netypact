package io.github.kushbhati.netypact.api

import kotlin.reflect.KType

/**
 * One operation on the wire: where it lives, how it is called, what it carries
 * and what it answers with.
 *
 * Generated from the `@ApiContract` interface that declares the operation, and the
 * single declaration of a path: the route a service mounts and the URL a
 * client builds come from this same value, so the two ends cannot drift apart
 * the way two matching string literals in two repositories can.
 *
 * [path] is a template in Ktor's spelling, with parameters as `{name}`. Use
 * [segments] to bind it for an outbound call; the raw template is what the
 * server mounts on.
 *
 * [success] is part of the contract rather than the service's choice: whether
 * a create answers 201 or 200 is something a client is written against.
 * [empty] is the status for an operation that may answer with nothing, and is
 * null for one that always carries a body.
 */
data class Endpoint(
    val verb: HttpVerb,
    val path: String,
    val bodyType: KType? = null,
    val resultType: KType? = null,
    val success: Int = 200,
    val empty: Int? = null,
) {
    /**
     * [path] with its parameters bound, split for an HTTP client to encode.
     *
     * Segments come back raw — the caller percent-encodes, which every HTTP
     * client already does correctly for a path segment and this module has no
     * dependency to do well.
     */
    fun segments(values: Map<String, String> = emptyMap()): List<String> {
        val bound = mutableSetOf<String>()

        val segments = path.split('/').filter { it.isNotEmpty() }.map { segment ->
            if (!segment.startsWith("{") || !segment.endsWith("}")) return@map segment

            val name = segment.substring(1, segment.length - 1)
            bound += name
            values[name] ?: throw IllegalArgumentException(
                "No value supplied for path parameter '$name' of '$path'",
            )
        }

        // An unknown name is a caller that thinks this path takes a parameter
        // it does not — silently dropping it would send a request to the wrong
        // place.
        val unknown = values.keys - bound
        require(unknown.isEmpty()) { "Path '$path' has no parameter(s) ${unknown.joinToString()}" }

        return segments
    }
}

package io.github.kushbhati.netypact.api

class Routable<A>(
    val endpoint: Endpoint,
    private val call: suspend (A, InboundValues) -> Any?,
) {
    suspend fun serve(
        api: A,
        value: (String) -> String?,
        header: (String) -> String?,
        body: Any?,
    ): Any? = call(api, InboundValues(endpoint.path, value, header, body))
}

/**
 * A value the request had to carry and did not, or carried in a shape the
 * endpoint does not declare.
 *
 * Lives here rather than with the server's other surface failures because the
 * generated code raises it, and the generated code is common: the same
 * rejection has to be expressible on every platform the contracts compile for.
 */
class MalformedValueException(val name: String, message: String) : RuntimeException(message)

inline fun <T> readingValue(name: String, read: () -> T): T =
    try {
        read()
    } catch (cause: IllegalArgumentException) {
        throw MalformedValueException(name, "Value of '$name' is not the shape the endpoint declares")
    }

class InboundValues internal constructor(
    private val path: String,
    private val values: (String) -> String?,
    private val headers: (String) -> String?,
    val body: Any?,
) {
    fun value(name: String): String = values(name) ?: missing(name)

    fun valueOrNull(name: String): String? = values(name)

    fun header(name: String): String = headers(name) ?: missing(name)

    fun headerOrNull(name: String): String? = headers(name)

    inline fun <T> value(name: String, read: (String) -> T): T =
        readingValue(name) { read(value(name)) }

    inline fun <T> valueOrNull(name: String, read: (String) -> T): T? =
        valueOrNull(name)?.let { raw -> readingValue(name) { read(raw) } }

    inline fun <T> header(name: String, read: (String) -> T): T =
        readingValue(name) { read(header(name)) }

    inline fun <T> headerOrNull(name: String, read: (String) -> T): T? =
        headerOrNull(name)?.let { raw -> readingValue(name) { read(raw) } }

    fun missing(name: String): Nothing =
        throw MalformedValueException(name, "Request to '$path' carries no '$name'")
}

package io.github.kushbhati.netypact.ktor.client

import io.github.kushbhati.netypact.api.Callable
import io.github.kushbhati.netypact.api.Host
import io.github.kushbhati.netypact.api.HttpVerb
import io.github.kushbhati.netypact.dto.ErrorResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.accept
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.util.reflect.TypeInfo
import kotlin.reflect.KClass
import kotlin.reflect.KType

/**
 * A non-2xx answer, with the [ErrorResponse] the server sent if it sent one.
 *
 * [error] is null when the body was not an [ErrorResponse] at all — a proxy
 * page, a rate limiter, a gateway 404 for a path no server claims.
 */
class CallRefusedException(
    val status: Int,
    val error: ErrorResponse?,
) : RuntimeException(error?.message ?: "Request failed with status $status")

/**
 * Binds [callable] to this client, returning the API it declares with every
 * call sent to [baseUrl].
 *
 * [format], when given, is sent as `Accept` and, for calls with a body, as
 * `Content-Type`; leave it null when the client's own configuration already
 * decides the wire format. [refused] turns a non-2xx response into what is
 * thrown, and defaults to [CallRefusedException].
 */
fun <A> HttpClient.bindCall(
    callable: Callable<A>,
    baseUrl: String,
    format: ContentType? = null,
    refused: suspend (HttpResponse) -> Throwable = ::callRefused,
): A {
    val endpoint = callable.endpoint

    return callable.make { outbound ->
        val response = request {
            method = endpoint.verb.toKtorMethod()
            url {
                takeFrom(baseUrl)
                appendPathSegments(endpoint.segments(outbound.path))
                outbound.query.forEach { (name, value) -> parameters.append(name, value) }
            }
            format?.let { accept(it) }
            outbound.headers.forEach { (name, value) -> header(name, value) }
            endpoint.bodyType?.let { type ->
                format?.let { contentType(it) }
                setBody(outbound.body, type.toTypeInfo())
            }
        }

        if (!response.status.isSuccess()) throw refused(response)

        when (response.status.value) {
            endpoint.empty -> null
            else -> endpoint.resultType?.let { response.body<Any>(it.toTypeInfo()) }
        }
    }
}

/**
 * This client as a [Host] at [baseUrl], so an operation is bound by naming its
 * contract rather than its generated `Callable`:
 *
 * ```
 * val notes = client.host("https://api.example.com")
 * val addNote = notes.bindCall<AddNote>()
 * ```
 *
 * [format] and [refused] apply to every call bound through it, as they do to
 * [bindCall].
 */
fun HttpClient.host(
    baseUrl: String,
    format: ContentType? = null,
    refused: suspend (HttpResponse) -> Throwable = ::callRefused,
): Host {
    val client = this

    return object : Host {
        override fun <A> bind(callable: Callable<A>): A = client.bindCall(callable, baseUrl, format, refused)
    }
}

private suspend fun callRefused(response: HttpResponse): Throwable =
    CallRefusedException(response.status.value, response.errorResponseOrNull())

/**
 * This response's body as an [ErrorResponse], or null when it is not one.
 *
 * A body that is not an [ErrorResponse] is expected rather than exceptional,
 * so the decode failure is swallowed.
 */
suspend fun HttpResponse.errorResponseOrNull(): ErrorResponse? =
    runCatching { body<ErrorResponse>() }.getOrNull()

private fun HttpVerb.toKtorMethod(): HttpMethod = when (this) {
    HttpVerb.GET -> HttpMethod.Get
    HttpVerb.POST -> HttpMethod.Post
    HttpVerb.PUT -> HttpMethod.Put
    HttpVerb.PATCH -> HttpMethod.Patch
    HttpVerb.DELETE -> HttpMethod.Delete
}

private fun KType.toTypeInfo(): TypeInfo = TypeInfo(classifier as KClass<*>, kotlinType = this)

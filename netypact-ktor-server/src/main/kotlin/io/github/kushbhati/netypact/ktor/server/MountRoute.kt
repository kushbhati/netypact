package io.github.kushbhati.netypact.ktor.server

import io.github.kushbhati.netypact.api.HttpVerb
import io.github.kushbhati.netypact.api.Routable
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import io.ktor.util.reflect.TypeInfo
import kotlin.reflect.KClass
import kotlin.reflect.KType

fun <A> Route.mountRoute(routable: Routable<A>, api: A): Route {
    val endpoint = routable.endpoint

    return route(endpoint.path, endpoint.verb.toKtorMethod()) {
        handle {
            val body = endpoint.bodyType?.let { call.receive<Any>(it.toTypeInfo()) }

            val result = routable.serve(
                api,
                { name -> call.parameters[name] },
                { name -> call.request.headers[name] },
                body,
            )

            val answerType = endpoint.resultType

            when {
                answerType == null || result is Unit ->
                    call.respond(HttpStatusCode.fromValue(endpoint.success))

                result == null ->
                    call.respond(HttpStatusCode.fromValue(endpoint.empty ?: endpoint.success))

                else ->
                    call.respond(HttpStatusCode.fromValue(endpoint.success), result, answerType.toTypeInfo())
            }
        }
    }
}

private fun KType.toTypeInfo(): TypeInfo = TypeInfo(classifier as KClass<*>, this)

private fun HttpVerb.toKtorMethod(): HttpMethod = when (this) {
    HttpVerb.GET -> HttpMethod.Get
    HttpVerb.POST -> HttpMethod.Post
    HttpVerb.PUT -> HttpMethod.Put
    HttpVerb.PATCH -> HttpMethod.Patch
    HttpVerb.DELETE -> HttpMethod.Delete
}

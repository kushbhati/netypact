package io.github.kushbhati.netypact.ktor.server

import io.github.kushbhati.netypact.api.Mounter
import io.github.kushbhati.netypact.api.Routable
import io.ktor.server.routing.Route

/**
 * Mounts operations on this route by naming the contracts they implement.
 *
 * ```
 * routing {
 *     contracts {
 *         mountRoute<AddNote> { board, trace, note -> notes.add(board, note) }
 *         mountRoute<RemoveNote>(notes)
 *     }
 * }
 * ```
 *
 * Each `mountRoute<Contract>` is generated with its contract and mounts the
 * same route [mountRoute] would for the contract's `Routable`.
 */
fun Route.contracts(block: Mounter.() -> Unit) {
    val route = this

    object : Mounter {
        override fun <A> mount(routable: Routable<A>, api: A) {
            route.mountRoute(routable, api)
        }
    }.block()
}

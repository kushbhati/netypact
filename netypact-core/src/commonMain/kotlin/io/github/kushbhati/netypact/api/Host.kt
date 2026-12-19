package io.github.kushbhati.netypact.api

/**
 * A server that operations are called on: an HTTP client set to one base URL,
 * or a test double.
 *
 * Generated code extends it with one `bindCall<Contract>()` overload per
 * `@ApiContract`, so a caller names the contract it calls rather than the
 * generated `Callable` that carries it.
 */
interface Host {
    fun <A> bind(callable: Callable<A>): A
}

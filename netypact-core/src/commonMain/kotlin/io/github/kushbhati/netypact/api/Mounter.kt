package io.github.kushbhati.netypact.api

/**
 * Something that serves operations: a server's routing, or a test double.
 *
 * Generated code extends it with one `mountRoute<Contract>(api)` overload per
 * `@ApiContract`, so a service names the contract it implements rather than
 * the generated `Routable` that carries it. The type argument picks the
 * overload, which is how one object implementing several contracts is mounted
 * once for each.
 */
interface Mounter {
    fun <A> mount(routable: Routable<A>, api: A)
}

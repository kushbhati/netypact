package io.github.kushbhati.netypact.api

class Callable<A>(
    val endpoint: Endpoint,
    val make: (suspend (OutboundValues) -> Any?) -> A,
)

data class OutboundValues(
    val path: Map<String, String> = emptyMap(),
    val query: Map<String, String> = emptyMap(),
    val headers: Map<String, String> = emptyMap(),
    val body: Any? = null,
)

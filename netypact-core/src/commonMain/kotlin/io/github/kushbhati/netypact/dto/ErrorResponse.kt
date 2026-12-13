package io.github.kushbhati.netypact.dto

import kotlinx.serialization.Serializable

/**
 * The body returned by every non-2xx response from a Netypact server.
 *
 * [code] is deliberately a `String` and not an enum: kotlinx.serialization
 * fails on unknown enum values, which would make adding a new error code a
 * breaking change for already-shipped clients. Clients resolve it through
 * `ErrorCode.fromWire` and handle `null` as an unrecognised code.
 */
@Serializable
data class ErrorResponse(
    val code: String,
    val message: String,
    /** Per-field or per-rule detail. Populated for validation failures. */
    val details: List<String>? = null,
    /** Present on 5xx responses, to correlate the response with server logs. */
    val correlationId: String? = null,
)

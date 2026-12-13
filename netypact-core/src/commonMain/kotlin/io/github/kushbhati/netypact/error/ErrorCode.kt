package io.github.kushbhati.netypact.error

import io.github.kushbhati.netypact.dto.ErrorResponse

/**
 * A stable, machine-readable identifier for an error response.
 *
 * Clients branch on these rather than on [ErrorResponse.message], which is
 * free text and may change at any time.
 *
 * Codes are never serialized as enums — see [ErrorResponse.code] for why.
 * Each service contributes its own enum implementing this interface; the
 * generic, transport-level codes live in [CommonErrorCode].
 */
interface ErrorCode {
    /** The exact string that appears in [ErrorResponse.code]. */
    val wire: String
}

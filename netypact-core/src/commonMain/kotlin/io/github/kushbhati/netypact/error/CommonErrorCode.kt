package io.github.kushbhati.netypact.error

/**
 * Transport-level error codes any Netypact server can return, independent
 * of its domain.
 */
enum class CommonErrorCode(override val wire: String) : ErrorCode {
    /** The request body was well-formed but failed validation. */
    VALIDATION_FAILED("VALIDATION_FAILED"),

    /** The request body could not be parsed into the expected shape. */
    MALFORMED_REQUEST("MALFORMED_REQUEST"),

    /**
     * A path, query or header value was absent or not the shape the endpoint
     * declares.
     */
    INVALID_PARAMETER("INVALID_PARAMETER"),

    /**
     * A body field was well-formed JSON but not a value this service can read
     * — an unknown enum member, an unparseable uuid or timestamp.
     */
    INVALID_REQUEST_FIELD("INVALID_REQUEST_FIELD"),

    /** The endpoint needs a caller and the token named none. */
    UNAUTHENTICATED("UNAUTHENTICATED"),

    /** The caller is known and is not allowed here. */
    FORBIDDEN("FORBIDDEN"),

    UNSUPPORTED_MEDIA_TYPE("UNSUPPORTED_MEDIA_TYPE"),

    /** An unexpected failure. Carries no detail beyond a correlation id. */
    INTERNAL_ERROR("INTERNAL_ERROR"),
    ;

    companion object {
        private val byWire = entries.associateBy { it.wire }

        /** Returns the code for [wire], or `null` if this build doesn't know it. */
        fun fromWire(wire: String): CommonErrorCode? = byWire[wire]
    }
}

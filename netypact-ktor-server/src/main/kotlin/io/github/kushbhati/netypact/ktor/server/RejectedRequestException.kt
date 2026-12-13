package io.github.kushbhati.netypact.ktor.server

/**
 * A request refused before it reached the API implementation.
 *
 * These let an implementation stay total: it returns the response type or
 * throws one of these, and never reaches for a status code itself. Each is
 * mapped to the same [io.github.kushbhati.netypact.dto.ErrorResponse] shape by
 * [configureRejections].
 */
sealed class RejectedRequestException(message: String) : RuntimeException(message)

/**
 * A body field was well-formed and still unreadable: a value the contract
 * carries as a `String` because it cannot name the type it really is.
 */
class InvalidRequestFieldException(val field: String) :
    RejectedRequestException("Invalid value for field '$field'")

/** The endpoint needs a caller and the request named none. */
class UnauthenticatedException(message: String = "No authenticated caller") :
    RejectedRequestException(message)

/** The caller is known, and is not allowed here. */
class ForbiddenException(message: String = "Forbidden") : RejectedRequestException(message)

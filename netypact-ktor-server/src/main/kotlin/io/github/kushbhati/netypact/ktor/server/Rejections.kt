package io.github.kushbhati.netypact.ktor.server

import io.github.kushbhati.netypact.api.MalformedValueException
import io.github.kushbhati.netypact.dto.ErrorResponse
import io.github.kushbhati.netypact.error.CommonErrorCode
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.plugins.statuspages.StatusPagesConfig
import io.ktor.server.response.respond
import kotlinx.serialization.MissingFieldException

/**
 * Maps every failure decided before the API implementation runs to an
 * [ErrorResponse]: unreadable bodies, unsupported formats, values the generated
 * code could not parse, and [RejectedRequestException]s.
 *
 * Call from inside `install(StatusPages)`, before the server's own domain
 * mapping. [onRejected] sees each rejection with a short reason, for logging.
 */
fun StatusPagesConfig.configureRejections(onRejected: (String, Throwable) -> Unit = { _, _ -> }) {
    // Ktor wraps a body it could not read twice — a `BadRequestException`
    // over the converter's own failure — so the reason is in the chain rather
    // than at the top, and without this it lands in a catch-all as a 500.
    exception<BadRequestException> { call, cause ->
        onRejected("Request body could not be read", cause)

        val missing = generateSequence(cause as Throwable) { it.cause }
            .filterIsInstance<MissingFieldException>()
            .firstOrNull()

        call.respond(
            HttpStatusCode.BadRequest,
            when (missing) {
                null -> ErrorResponse(
                    code = CommonErrorCode.MALFORMED_REQUEST.wire,
                    message = CommonErrorCode.MALFORMED_REQUEST.wire,
                )

                else -> ErrorResponse(
                    code = CommonErrorCode.VALIDATION_FAILED.wire,
                    message = missing.missingFields.joinToString(", ") { "$it must be supplied" },
                )
            },
        )
    }

    exception<ContentTransformationException> { call, cause ->
        onRejected("Request body is in a format this server does not read", cause)

        call.respond(
            HttpStatusCode.UnsupportedMediaType,
            ErrorResponse(
                code = CommonErrorCode.UNSUPPORTED_MEDIA_TYPE.wire,
                message = CommonErrorCode.UNSUPPORTED_MEDIA_TYPE.wire,
            ),
        )
    }

    exception<MalformedValueException> { call, cause ->
        onRejected("Request rejected before the implementation", cause)

        call.respond(
            HttpStatusCode.BadRequest,
            ErrorResponse(
                code = CommonErrorCode.INVALID_PARAMETER.wire,
                message = cause.message ?: CommonErrorCode.INVALID_PARAMETER.wire,
            ),
        )
    }

    exception<RejectedRequestException> { call, cause ->
        onRejected("Request rejected before the implementation", cause)

        val (status, code) = when (cause) {
            is InvalidRequestFieldException ->
                HttpStatusCode.BadRequest to CommonErrorCode.INVALID_REQUEST_FIELD

            is UnauthenticatedException ->
                HttpStatusCode.Unauthorized to CommonErrorCode.UNAUTHENTICATED

            is ForbiddenException ->
                HttpStatusCode.Forbidden to CommonErrorCode.FORBIDDEN
        }

        call.respond(
            status,
            ErrorResponse(code = code.wire, message = cause.message ?: code.wire),
        )
    }
}

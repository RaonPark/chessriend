package org.raonpark.chessriend.shared.exception

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.server.ServerWebInputException

private val log = KotlinLogging.logger {}

@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(NotFoundException::class)
    fun handleNotFound(ex: NotFoundException): ResponseEntity<ErrorResponse> {
        log.debug { "Resource not found: ${ex.message}" }
        return buildResponse(HttpStatus.NOT_FOUND, ex)
    }

    @ExceptionHandler(UnauthorizedException::class)
    fun handleUnauthorized(ex: UnauthorizedException): ResponseEntity<ErrorResponse> {
        log.debug { "Unauthorized: ${ex.message}" }
        return buildResponse(HttpStatus.UNAUTHORIZED, ex)
    }

    @ExceptionHandler(ConflictException::class)
    fun handleConflict(ex: ConflictException): ResponseEntity<ErrorResponse> {
        log.warn { "Conflict: ${ex.message}" }
        return buildResponse(HttpStatus.CONFLICT, ex)
    }

    @ExceptionHandler(ExternalApiRateLimitException::class)
    fun handleRateLimit(ex: ExternalApiRateLimitException): ResponseEntity<ErrorResponse> {
        log.warn { "External API rate limit: ${ex.message}" }
        return buildResponse(HttpStatus.TOO_MANY_REQUESTS, ex)
    }

    @ExceptionHandler(TooManyRequestsException::class)
    fun handleTooManyRequests(ex: TooManyRequestsException): ResponseEntity<ErrorResponse> {
        log.info { "Request throttled: ${ex.message}" }
        val response = buildResponse(HttpStatus.TOO_MANY_REQUESTS, ex)
        return ResponseEntity.status(response.statusCode)
            .header(HttpHeaders.RETRY_AFTER, ex.retryAfterSeconds.toString())
            .body(response.body)
    }

    @ExceptionHandler(ExternalApiUserNotFoundException::class)
    fun handleExternalUserNotFound(ex: ExternalApiUserNotFoundException): ResponseEntity<ErrorResponse> {
        log.debug { "External user not found: ${ex.message}" }
        return buildResponse(HttpStatus.NOT_FOUND, ex)
    }

    @ExceptionHandler(ExternalApiException::class)
    fun handleExternalApi(ex: ExternalApiException): ResponseEntity<ErrorResponse> {
        log.error(ex.cause) { "External API error: ${ex.message}" }
        return buildResponse(HttpStatus.BAD_GATEWAY, ex)
    }

    @ExceptionHandler(UnsupportedGameSourceException::class)
    fun handleUnsupportedSource(ex: UnsupportedGameSourceException): ResponseEntity<ErrorResponse> {
        log.debug { "Unsupported game source: ${ex.message}" }
        return buildResponse(HttpStatus.BAD_REQUEST, ex)
    }

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleBadRequest(ex: IllegalArgumentException): ResponseEntity<ErrorResponse> {
        log.debug { "Bad request: ${ex.message}" }
        return buildResponse(HttpStatus.BAD_REQUEST, ex)
    }

    /** 본문이 비었거나, JSON 이 아니거나, 필수 값이 빠짐. 원인 메시지에는 보낸 값이 섞일 수 있어 남기지 않는다 */
    @ExceptionHandler(ServerWebInputException::class)
    fun handleMalformedRequest(ex: ServerWebInputException): ResponseEntity<ErrorResponse> {
        log.debug { "Malformed request: ${ex.reason}" }
        return buildResponse(HttpStatus.BAD_REQUEST, ex, "Request is malformed")
    }

    @ExceptionHandler(GoneException::class)
    fun handleGone(ex: GoneException): ResponseEntity<ErrorResponse> {
        log.debug { "Gone: ${ex.message}" }
        return buildResponse(HttpStatus.GONE, ex)
    }

    @ExceptionHandler(MailDeliveryException::class)
    fun handleMailDelivery(ex: MailDeliveryException): ResponseEntity<ErrorResponse> {
        log.error(ex.cause) { "Mail delivery failed: ${ex.message}" }
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, ex, "Mail delivery failed")
    }

    @ExceptionHandler(EngineTimeoutException::class)
    fun handleEngineTimeout(ex: EngineTimeoutException): ResponseEntity<ErrorResponse> {
        log.warn { "Engine timeout: ${ex.message}" }
        return buildResponse(HttpStatus.GATEWAY_TIMEOUT, ex)
    }

    @ExceptionHandler(EngineException::class)
    fun handleEngineUnavailable(ex: EngineException): ResponseEntity<ErrorResponse> {
        log.error(ex.cause) { "Engine error: ${ex.message}" }
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, ex)
    }

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ResponseEntity<ErrorResponse> {
        log.error(ex) { "Unexpected error" }
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, ex, "Internal server error")
    }

    private fun buildResponse(
        status: HttpStatus,
        ex: Exception,
        messageOverride: String? = null,
    ): ResponseEntity<ErrorResponse> {
        return ResponseEntity.status(status).body(
            ErrorResponse(
                status = status.value(),
                error = status.reasonPhrase,
                message = messageOverride ?: ex.message ?: "Unknown error",
            )
        )
    }
}

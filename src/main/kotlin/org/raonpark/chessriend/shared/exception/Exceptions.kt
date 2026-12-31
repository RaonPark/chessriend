package org.raonpark.chessriend.shared.exception

/**
 * 리소스를 찾을 수 없을 때 (HTTP 404)
 */
open class NotFoundException(message: String) : RuntimeException(message)

class GameNotFoundException(gameId: Long) :
    NotFoundException("Game not found: $gameId")

class GameAnalysisNotFoundException(gameId: Long) :
    NotFoundException("Game analysis not found for game: $gameId")

/**
 * 도메인 불변식 위반 (HTTP 409)
 */
open class ConflictException(message: String) : RuntimeException(message)

class FolderNotFoundException(folderId: Long) :
    NotFoundException("Folder not found: $folderId")

class DuplicateFolderNameException(name: String) :
    ConflictException("Folder name already exists: $name")

/**
 * 외부 API 일반 오류 (HTTP 502)
 */
open class ExternalApiException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

/**
 * 외부 API Rate Limit 초과 (HTTP 429)
 */
class ExternalApiRateLimitException(
    source: String,
    val retryAfterSeconds: Long? = null,
) : ExternalApiException(
    buildString {
        append("$source API rate limit exceeded")
        if (retryAfterSeconds != null) append(". Retry after ${retryAfterSeconds}s")
    }
)

/**
 * 우리 서버가 요청을 잠시 막을 때 (HTTP 429 + `Retry-After` 헤더).
 * 외부 API가 준 429([ExternalApiRateLimitException])와 달리, 다시 시도할 수 있을 때까지의 초를 항상 안다.
 */
open class TooManyRequestsException(message: String, val retryAfterSeconds: Long) :
    RuntimeException(message)

/**
 * 같은 플랫폼·닉네임 가져오기가 성공한 지 쿨다운 시간이 지나지 않음 (HTTP 429)
 */
class ImportCooldownException(source: String, username: String, retryAfterSeconds: Long) :
    TooManyRequestsException(
        "Game import for $source:$username is cooling down. Retry after ${retryAfterSeconds}s",
        retryAfterSeconds,
    )

/**
 * 게임 분석 한도(동시 분석 수)를 넘음 (HTTP 429). [reason] 은 넘은 한도의 이름
 */
class AnalysisLimitExceededException(reason: String, retryAfterSeconds: Long) :
    TooManyRequestsException(
        "Game analysis limit exceeded: $reason. Retry after ${retryAfterSeconds}s",
        retryAfterSeconds,
    )

/**
 * 외부 API 서킷 브레이커가 열려 호출이 차단됨 (HTTP 502)
 */
class ExternalApiCircuitOpenException(source: String) :
    ExternalApiException("$source API circuit breaker is open")

/**
 * 동일 대상 게임 가져오기가 이미 진행 중 (HTTP 409)
 */
class ImportAlreadyInProgressException(source: String, username: String) :
    ConflictException("Game import already in progress for $source:$username")

/**
 * 외부 API에서 사용자를 찾을 수 없음 (HTTP 404)
 */
class ExternalApiUserNotFoundException(source: String, username: String) :
    ExternalApiException("User '$username' not found on $source")

/**
 * 지원하지 않는 게임 소스 (HTTP 400)
 */
class UnsupportedGameSourceException(source: String) :
    RuntimeException("Unsupported game source: $source")

/**
 * 체스 엔진(Stockfish) 일반 오류
 */
open class EngineException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

/**
 * 엔진을 사용할 수 없음 — 미설치/프로세스 사망 등 (HTTP 503)
 */
class EngineUnavailableException(message: String, cause: Throwable? = null) :
    EngineException(message, cause)

/**
 * 엔진 풀이 포화되어 대기 시간/대기열 한도를 초과 (HTTP 503)
 */
class EngineBusyException(message: String) :
    EngineException(message)

/**
 * 포지션 분석이 제한 시간을 초과 (HTTP 504)
 */
class EngineTimeoutException(message: String) :
    EngineException(message)

class PuzzleNotFoundException(puzzleId: Long) :
    NotFoundException("Puzzle not found: $puzzleId")

class PatchNoteNotFoundException(version: String) :
    NotFoundException("Patch note not found: $version")

/**
 * 로그인하지 않았거나 로그인이 끝남 (HTTP 401)
 */
open class UnauthorizedException(message: String) : RuntimeException(message)

/**
 * 외부 로그인은 성공했지만 우리 쪽에서 받지 않음 (HTTP 401). 콜백에서는 로그인 페이지로 돌려보낸다
 */
open class SocialLoginRejectedException(reason: String) :
    UnauthorizedException("Social login rejected: $reason")

/**
 * 그 이메일의 계정이 이미 있지만 외부 계정을 자동으로 이을 수 없음. 이메일과 비밀번호로 로그인해야 한다
 */
class EmailLoginRequiredException :
    SocialLoginRejectedException("email belongs to an account with a password")

/**
 * 이메일 또는 비밀번호가 맞지 않음 (HTTP 401). 가입된 이메일인지 알 수 없게 둘을 구분하지 않는다
 */
class InvalidCredentialsException :
    UnauthorizedException("Email or password does not match")

/**
 * 로그인한 사용자가 다시 넣은 비밀번호가 맞지 않음 (HTTP 400).
 * 401 로 답하면 프론트가 로그인이 끝난 줄 알고 재발급한 뒤 한 번 더 보내 틀린 횟수가 두 번 오른다
 */
class PasswordMismatchException :
    IllegalArgumentException("Password does not match")

/**
 * 같은 이메일·네트워크에서 비밀번호를 너무 많이 틀림 (HTTP 429)
 */
class LoginBlockedException(retryAfterSeconds: Long) :
    TooManyRequestsException("Too many failed logins. Retry after ${retryAfterSeconds}s", retryAfterSeconds)

/**
 * 인증 메일을 너무 자주 요청함 (HTTP 429)
 */
class MailRequestLimitException(retryAfterSeconds: Long) :
    TooManyRequestsException("Too many mail requests. Retry after ${retryAfterSeconds}s", retryAfterSeconds)

/**
 * 가입 인증 코드를 하루 동안 너무 많이 틀림 (HTTP 429)
 */
class SignupCodeLimitException(retryAfterSeconds: Long) :
    TooManyRequestsException("Too many signup code attempts. Retry after ${retryAfterSeconds}s", retryAfterSeconds)

/**
 * 메일을 보내지 못함 (HTTP 503)
 */
class MailDeliveryException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

/**
 * 가입 인증 코드가 맞지 않음 (HTTP 400). 아직 더 시도할 수 있다
 */
class SignupCodeMismatchException :
    IllegalArgumentException("Signup code does not match")

/**
 * 가입하려는 이메일의 계정이 이미 있음 (HTTP 409). 인증 코드로 이메일 주인임을 확인한 뒤에만 던진다
 */
class EmailAlreadyRegisteredException :
    ConflictException("Email is already registered")

/**
 * 한때 유효했을 수 있지만 더는 쓸 수 없음 — 만료·사용됨·횟수 초과 (HTTP 410)
 */
open class GoneException(message: String) : RuntimeException(message)

class SignupUnavailableException :
    GoneException("Signup or its code is no longer usable")

class PasswordResetUnavailableException :
    GoneException("Password reset link is no longer usable")

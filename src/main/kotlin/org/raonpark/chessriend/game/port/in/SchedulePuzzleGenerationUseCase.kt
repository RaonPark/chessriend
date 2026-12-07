package org.raonpark.chessriend.game.port.`in`

/**
 * 퍼즐 생성을 백그라운드 작업으로 예약한다. 분석 완료 응답이 퍼즐 생성(엔진 호출) 때문에 늦어지지 않게 한다.
 */
interface SchedulePuzzleGenerationUseCase {
    /** [gameId] 게임의 퍼즐 생성을 예약한다(이미 대기 중이면 한 번만). 즉시 반환. */
    fun schedule(gameId: Long)
}

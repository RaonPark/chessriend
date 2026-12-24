package org.raonpark.chessriend.game.port.`in`

/**
 * 분석된 게임에서 내가 실수·블런더를 둔 장면을 찾아 내 실수 퍼즐로 만들어 저장한다.
 * 장면마다 깊은 엔진 평가를 하므로 오래 걸린다 — 보통 [SchedulePuzzleGenerationUseCase]로 백그라운드에서 부른다.
 */
interface GenerateMistakePuzzlesUseCase {
    /**
     * [gameId] 게임의 내 실수 퍼즐을 새로 만들어 기존 내 실수 퍼즐을 교체하고, 만든 개수를 돌려준다.
     * 게임이나 분석이 없으면 아무것도 하지 않고 0.
     */
    suspend fun generateForGame(gameId: Long): Int
}

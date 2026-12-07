package org.raonpark.chessriend.game.port.`in`

/**
 * 분석된 게임에서 내가 놓친 수(mistake/blunder)를 찾아 퍼즐로 만들어 저장한다.
 * 엔진을 여러 번 호출하므로 오래 걸린다 — 보통 [SchedulePuzzleGenerationUseCase]로 백그라운드에서 부른다.
 */
interface GeneratePuzzlesUseCase {
    /**
     * [gameId] 게임의 퍼즐을 새로 만들어 기존 퍼즐을 교체하고, 만든 개수를 돌려준다.
     * 게임이나 분석이 없으면 아무것도 하지 않고 0.
     */
    suspend fun generateForGame(gameId: Long): Int
}

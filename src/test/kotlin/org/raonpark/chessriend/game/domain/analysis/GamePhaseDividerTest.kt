package org.raonpark.chessriend.game.domain.analysis

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

/** 기물 배치만 다른 장면들 — 판정은 배치 필드만 읽는다 */
private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/** 양쪽 나이트를 하나씩 교환 → 룩·나이트·비숍·퀸 10개 */
private const val TEN_PIECES = "r1bqkb1r/pppppppp/8/8/8/8/PPPPPPPP/R1BQKB1R w KQkq - 0 1"

/** 백 1랭크에 룩·킹·룩 셋만 남음 (기물은 14개 그대로) */
private const val BACKRANK_SPARSE = "rnbqkbnr/pppppppp/8/8/2BNNB2/3Q4/PPPPPPPP/R3K2R w KQkq - 0 1"

/** 룩·나이트·비숍·퀸 6개 */
private const val SIX_PIECES = "r2qk2r/pppppppp/8/8/8/8/PPPPPPPP/R2QK2R w KQkq - 0 1"

class GamePhaseDividerTest : DescribeSpec({

    describe("divide") {
        it("첫 장면에서는 오프닝이다") {
            val division = GamePhaseDivider.divide(listOf(START, START))
            division shouldBe GamePhaseDivider.Division(middle = null, end = null)
            division.phaseAt(1) shouldBe GamePhase.OPENING
        }

        it("룩·나이트·비숍·퀸이 10개 이하가 되면 미들게임, 6개 이하가 되면 엔드게임이다") {
            val division = GamePhaseDivider.divide(listOf(START, START, TEN_PIECES, TEN_PIECES, SIX_PIECES, SIX_PIECES))

            division shouldBe GamePhaseDivider.Division(middle = 2, end = 4)
            (0..5).map { division.phaseAt(it) } shouldBe listOf(
                GamePhase.OPENING, GamePhase.OPENING,
                GamePhase.MIDDLEGAME, GamePhase.MIDDLEGAME,
                GamePhase.ENDGAME, GamePhase.ENDGAME,
            )
        }

        it("1랭크(8랭크)에 기물이 4개 미만이면 기물이 많아도 미들게임이다") {
            GamePhaseDivider.divide(listOf(START, BACKRANK_SPARSE)).middle shouldBe 1
        }

        it("미들게임과 엔드게임이 같은 장면에서 시작하면 미들게임은 없다") {
            val division = GamePhaseDivider.divide(listOf(START, SIX_PIECES))

            division shouldBe GamePhaseDivider.Division(middle = null, end = 1)
            division.phaseAt(0) shouldBe GamePhase.OPENING
            division.phaseAt(1) shouldBe GamePhase.ENDGAME
        }

        it("한번 넘어간 단계로는 돌아가지 않는다") {
            // 미들게임 뒤에 기물 수가 다시 많아 보이는 장면이 와도 미들게임 그대로
            GamePhaseDivider.divide(listOf(START, TEN_PIECES, START)).phaseAt(2) shouldBe GamePhase.MIDDLEGAME
        }

        it("장면이 없으면 단계 경계도 없다") {
            GamePhaseDivider.divide(emptyList()) shouldBe GamePhaseDivider.Division(middle = null, end = null)
        }
    }
})

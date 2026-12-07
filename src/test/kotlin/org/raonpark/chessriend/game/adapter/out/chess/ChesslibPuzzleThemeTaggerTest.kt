package org.raonpark.chessriend.game.adapter.out.chess

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme

/**
 * 테마별 실제 포지션으로 판정 검증. 각 케이스는 (상대 실수 직전 FEN, 상대 실수, 정답 라인).
 * 정답 라인은 엔진 결과가 아니라 테마 패턴을 보여주는 합법 수순이다. 백이 퍼즐을 푸는 쪽.
 */
class ChesslibPuzzleThemeTaggerTest : DescribeSpec({

    val tagger = ChesslibPuzzleThemeTagger()

    // 부정 케이스가 "라인 재생 실패 → 빈 집합"으로 우연히 통과하지 않도록 합법 수순인지 먼저 확인
    fun tag(fen: String, lastMove: String, vararg solution: String): Set<PuzzleTheme> {
        PuzzleLine.of(fen, listOf(lastMove) + solution).shouldNotBeNull()
        return tagger.tag(fen, lastMove, solution.toList())
    }

    describe("체크메이트") {
        it("백랭크 메이트로 끝나면 CHECKMATE") {
            // 흑 ...Rd2?? → Re8#
            val themes = tag("3r2k1/5ppp/8/8/8/8/5PPP/4R1K1 b - - 0 1", "d8d2", "e1e8")
            themes shouldContain PuzzleTheme.CHECKMATE
        }

        it("메이트가 아니면 붙지 않는다") {
            val themes = tag("4k3/p4p2/8/8/2B5/5N2/8/4K3 b - - 0 1", "a7a6", "c4f7", "e8f7", "f3g5")
            themes shouldNotContain PuzzleTheme.CHECKMATE
        }
    }

    describe("더블 체크 · 디스커버드 체크") {
        // e파일: Re1 - Ne4 - (Be7) - Ke8. 흑 ...Bb4?? 로 줄이 열림
        val fen = "4k3/4b3/8/8/4N3/8/8/4R1K1 b - - 0 1"

        it("나이트와 룩이 동시에 체크하면 DOUBLE_CHECK + DISCOVERED_CHECK") {
            val themes = tag(fen, "e7b4", "e4f6")
            themes shouldContain PuzzleTheme.DOUBLE_CHECK
            themes shouldContain PuzzleTheme.DISCOVERED_CHECK
            themes shouldContain PuzzleTheme.DISCOVERED_ATTACK
        }

        it("비켜선 나이트는 체크하지 않고 뒤의 룩만 체크하면 DISCOVERED_CHECK 만") {
            val themes = tag(fen, "e7b4", "e4c3")
            themes shouldContain PuzzleTheme.DISCOVERED_CHECK
            themes shouldNotContain PuzzleTheme.DOUBLE_CHECK
        }

        it("움직인 기물만 체크하면 둘 다 아님") {
            val themes = tag("4k3/p4p2/8/8/2B5/5N2/8/4K3 b - - 0 1", "a7a6", "c4f7", "e8f7", "f3g5")
            themes shouldNotContain PuzzleTheme.DISCOVERED_CHECK
            themes shouldNotContain PuzzleTheme.DOUBLE_CHECK
        }
    }

    describe("디스커버드 어택") {
        it("나이트가 체크하며 비키자 열린 d파일로 룩이 퀸을 잡는다") {
            // 흑 ...Qd8?? → Nf5+ Kg8 Rxd8+
            val themes = tag(
                "8/6k1/8/q7/3N4/8/5PPP/3R2K1 b - - 0 1",
                "a5d8", "d4f5", "g7g8", "d1d8",
            )
            themes shouldContain PuzzleTheme.DISCOVERED_ATTACK
            themes shouldNotContain PuzzleTheme.DISCOVERED_CHECK
            themes shouldNotContain PuzzleTheme.FORK
        }
    }

    describe("포크") {
        it("Nc7+ 로 킹과 룩을 동시에 노리고 룩을 잡는다") {
            // 흑 ...Ke8?? → Nc7+ Ke7 Nxa8
            val themes = tag("r4k2/8/8/3N4/8/8/8/6K1 b - - 0 1", "f8e8", "d5c7", "e8e7", "c7a8")
            themes shouldContain PuzzleTheme.FORK
            themes shouldNotContain PuzzleTheme.TRAPPED_PIECE
        }

        it("포크한 기물이 공짜로 잡히는 자리면 포크가 아니다") {
            // 같은 포크지만 흑 비숍 b6 가 c7 을 지킴 → 나이트가 나쁜 자리
            val themes = tag("r4k2/8/1b6/3N4/8/8/8/7K b - - 0 1", "f8e8", "d5c7", "e8e7", "c7a8")
            themes shouldNotContain PuzzleTheme.FORK
        }

        it("마지막 수의 이중 공격은 회수를 확인할 수 없어 포크로 보지 않는다") {
            val themes = tag("r4k2/8/8/3N4/8/8/8/6K1 b - - 0 1", "f8e8", "d5c7")
            themes shouldNotContain PuzzleTheme.FORK
        }
    }

    describe("지켜지지 않은 기물") {
        it("안 지켜진 나이트를 그냥 잡는다") {
            // 흑 ...Nd5?? → Qxd5
            val themes = tag("6k1/8/5n2/8/8/8/8/3Q2K1 b - - 0 1", "f6d5", "d1d5")
            themes shouldContain PuzzleTheme.HANGING_PIECE
        }

        it("상대가 방금 같은 가치 기물을 잡은 것을 되잡는 교환은 아니다") {
            // 흑 ...Nxd5 (내 나이트를 잡음) → Qxd5 는 되잡기
            val themes = tag("6k1/8/5n2/3N4/8/8/8/3Q2K1 b - - 0 1", "f6d5", "d1d5")
            themes shouldNotContain PuzzleTheme.HANGING_PIECE
        }

        it("지켜지는 기물을 잡으면 아니다") {
            val themes = tag("6k1/8/4pn2/8/8/8/8/3Q2K1 b - - 0 1", "f6d5", "d1d5")
            themes shouldNotContain PuzzleTheme.HANGING_PIECE
        }
    }

    describe("핀") {
        it("룩이 퀸을 킹에 묶으면 ABSOLUTE_PIN (상대 핀 아님)") {
            // 흑 ...Qe5?? → Re1 (e파일 퀸 핀)
            val themes = tag("4k3/8/8/3q4/8/8/5K2/3R4 b - - 0 1", "d5e5", "d1e1")
            themes shouldContain PuzzleTheme.ABSOLUTE_PIN
            themes shouldNotContain PuzzleTheme.RELATIVE_PIN
        }

        it("비숍이 룩을 퀸에 묶으면 RELATIVE_PIN (절대 핀 아님)") {
            // 흑 ...Kh7?? → Bc4 (c4-f7-g8 대각선, 룩이 비키면 퀸을 잃음)
            val themes = tag("6qk/5r2/8/8/8/8/4B3/K7 b - - 0 1", "h8h7", "e2c4")
            themes shouldContain PuzzleTheme.RELATIVE_PIN
            themes shouldNotContain PuzzleTheme.ABSOLUTE_PIN
        }

        it("뒤의 기물이 더 싸면 핀이 아니다") {
            // c4-f7-g8 대각선에 룩(f7) 뒤 나이트(g8)
            val themes = tag("6nk/5r2/8/8/8/8/4B3/K7 b - - 0 1", "h8h7", "e2c4")
            themes shouldNotContain PuzzleTheme.RELATIVE_PIN
        }
    }

    describe("스큐어") {
        it("Ra6+ 로 킹을 비키게 하고 6랭크 뒤의 룩을 잡는다") {
            // 흑 ...Rh6?? → Ra6+ Kd7 Rxh6
            val themes = tag("7r/8/3k4/8/8/8/8/R5K1 b - - 0 1", "h8h6", "a1a6", "d6d7", "a6h6")
            themes shouldContain PuzzleTheme.SKEWER
            themes shouldNotContain PuzzleTheme.X_RAY
            themes shouldNotContain PuzzleTheme.FORK
        }
    }

    describe("X-ray") {
        it("Qxd8+ Qxd8 Rxd8# — 흑 퀸 너머로 d8 을 노리던 룩이 되잡는다") {
            val themes = tag(
                "3r2k1/5ppp/2q5/Q7/8/8/5PPP/3R2K1 b - - 0 1",
                "c6d5", "a5d8", "d5d8", "d1d8",
            )
            themes shouldContain PuzzleTheme.X_RAY
            themes shouldContain PuzzleTheme.CHECKMATE
            themes shouldNotContain PuzzleTheme.HANGING_PIECE
        }
    }

    describe("기물 트래핑") {
        it("a2 를 잡은 비숍을 b3 로 가둔 뒤 잡는다") {
            // 흑 ...Bxa2?? → b3 Kg8 Rxa2
            val themes = tag("7k/8/8/3b4/8/8/PPP5/R5K1 b - - 0 1", "d5a2", "b2b3", "h8g8", "a1a2")
            themes shouldContain PuzzleTheme.TRAPPED_PIECE
        }

        it("체크 중에 잡힌 기물은 갇힌 게 아니다 (포크 회수)") {
            val themes = tag("r4k2/8/8/3N4/8/8/8/6K1 b - - 0 1", "f8e8", "d5c7", "e8e7", "c7a8")
            themes shouldNotContain PuzzleTheme.TRAPPED_PIECE
        }
    }

    describe("유인(디코이)") {
        it("Bxf7+ Kxf7 Ng5+ — 킹을 f7 로 끌어내 체크") {
            val themes = tag("4k3/p4p2/8/8/2B5/5N2/8/4K3 b - - 0 1", "a7a6", "c4f7", "e8f7", "f3g5")
            themes shouldContain PuzzleTheme.ATTRACTION
            themes shouldNotContain PuzzleTheme.HANGING_PIECE
        }
    }

    describe("디플렉션") {
        it("Rc8 희생으로 e4 비숍을 지키던 룩을 끌어낸 뒤 Nxe4") {
            // 흑 ...Be4 → Rc8 Rxc8 Nxe4
            val themes = tag(
                "4r1k1/5ppp/8/5b2/8/8/3N4/2R3K1 b - - 0 1",
                "f5e4", "c1c8", "e8c8", "d2e4",
            )
            themes shouldContain PuzzleTheme.DEFLECTION
            themes shouldNotContain PuzzleTheme.INTERFERENCE
            themes shouldNotContain PuzzleTheme.ATTRACTION
        }
    }

    describe("정리 희생") {
        it("Ng6 로 e파일을 비우고 hxg6 후 Re8+") {
            val themes = tag("6k1/p4ppp/8/4N3/8/8/8/4R1K1 b - - 0 1", "a7a6", "e5g6", "h7g6", "e1e8")
            themes shouldContain PuzzleTheme.CLEARANCE
        }
    }

    describe("간섭") {
        it("Nd5 로 d8 룩과 d2 비숍 사이를 끊고 Rxd2") {
            // 흑 ...Bd2 → Nd5 h6 Rxd2
            val themes = tag(
                "3r2k1/7p/8/8/1b3N2/8/2R5/6K1 b - - 0 1",
                "b4d2", "f4d5", "h7h6", "c2d2",
            )
            themes shouldContain PuzzleTheme.INTERFERENCE
            themes shouldNotContain PuzzleTheme.DEFLECTION
        }
    }

    describe("사잇수") {
        it("...Bxc3 를 바로 되잡지 않고 Re7+ 를 먼저, Kg6 뒤 bxc3") {
            val themes = tag("8/6k1/8/8/1b6/2N5/1P6/4R1K1 b - - 0 1", "b4c3", "e1e7", "g7g6", "b2c3")
            themes shouldContain PuzzleTheme.INTERMEZZO
            themes shouldNotContain PuzzleTheme.FORK
        }

        it("바로 되잡으면 사잇수가 아니다") {
            val themes = tag("8/6k1/8/8/1b6/2N5/1P6/4R1K1 b - - 0 1", "b4c3", "b2c3")
            themes shouldNotContain PuzzleTheme.INTERMEZZO
        }
    }

    describe("조용한 수") {
        it("체크·잡기·공격 없는 b3 가 결정적") {
            val themes = tag("7k/8/8/3b4/8/8/PPP5/R5K1 b - - 0 1", "d5a2", "b2b3", "h8g8", "a1a2")
            themes shouldContain PuzzleTheme.QUIET_MOVE
        }

        it("체크로 시작하면 아니다") {
            val themes = tag("r4k2/8/8/3N4/8/8/8/6K1 b - - 0 1", "f8e8", "d5c7", "e8e7", "c7a8")
            themes shouldNotContain PuzzleTheme.QUIET_MOVE
        }
    }

    describe("재생할 수 없는 라인") {
        it("불법 수가 있으면 빈 집합") {
            tagger.tag("6k1/8/5n2/8/8/8/8/3Q2K1 b - - 0 1", "f6d5", listOf("d1d8")).shouldBeEmpty()
        }

        it("FEN 이 깨져 있으면 빈 집합") {
            tagger.tag("not a fen", "e2e4", listOf("e7e5")).shouldBeEmpty()
        }

        it("둘 수가 없는(스테일메이트) 포지션은 추크츠방 후보에서 빠진다") {
            // Kd6 후 흑은 둘 수가 없음(스테일메이트)
            tagger.zugzwangProbes("3k4/3P4/8/3K4/8/8/8/8 w - - 0 1", listOf("d5d6")).shouldBeEmpty()
        }
    }

    describe("zugzwangProbes") {
        it("내 수 직후 상대가 체크가 아니고 수가 적으면 후보 + 차례 넘긴 포지션") {
            // 폰 엔드게임: Kd6 후 흑은 Kc8/Ke8 뿐
            val probes = tagger.zugzwangProbes("3k4/8/2K5/3P4/8/8/8/8 w - - 0 1", listOf("c6d6"))
            probes shouldHaveSize 1
            probes[0].fen.split(" ")[1] shouldBe "b"
            probes[0].passedFen.split(" ")[1] shouldBe "w"
            probes[0].fen.split(" ")[0] shouldBe probes[0].passedFen.split(" ")[0]
        }

        it("상대가 체크면 차례를 넘길 수 없어 후보가 아니다") {
            val probes = tagger.zugzwangProbes("3r2k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1", listOf("e1e8"))
            probes.shouldBeEmpty()
        }

        it("상대 수가 많으면 후보가 아니다") {
            val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
            tagger.zugzwangProbes(start, listOf("e2e4")).shouldBeEmpty()
        }
    }
})

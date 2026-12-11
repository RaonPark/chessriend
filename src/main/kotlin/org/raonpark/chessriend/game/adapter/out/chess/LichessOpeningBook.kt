package org.raonpark.chessriend.game.adapter.out.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.MoveList
import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.game.domain.Opening
import org.raonpark.chessriend.game.port.out.OpeningBook
import org.springframework.stereotype.Component

private val log = KotlinLogging.logger {}

/**
 * 리체스 공개 오프닝 표 기반 [OpeningBook].
 *
 * - 데이터: `resources/openings/{a..e}.tsv` (열: eco, name, pgn) — github.com/lichess-org/chess-openings, CC0.
 *   갱신 방법과 출처 커밋은 `resources/openings/README.md`.
 * - 각 라인의 수순을 chesslib 으로 재생해 "끝 포지션 → 오프닝" 표를 만든다(~3,900 라인).
 *   처음 조회할 때 한 번 만든다 — 오프닝을 쓰지 않는 테스트 컨텍스트가 비용을 내지 않도록.
 * - 같은 포지션에 이름이 둘 이상이면 먼저 나온 라인을 쓴다(파일·행 순서).
 */
@Component
class LichessOpeningBook : OpeningBook {

    private val byPosition: Map<String, Opening> by lazy { load() }

    override fun lookup(fen: String): Opening? = byPosition[positionKey(fen)]

    /** 표에 든 포지션 수 (테스트·로그용) */
    internal val size: Int get() = byPosition.size

    private fun load(): Map<String, Opening> {
        val table = HashMap<String, Opening>(4096)
        var lines = 0
        var duplicates = 0
        for (path in RESOURCES) {
            val stream = requireNotNull(javaClass.classLoader.getResourceAsStream(path)) { "오프닝 표 없음: $path" }
            stream.bufferedReader().useLines { rows ->
                rows.drop(1) // 헤더: eco, name, pgn
                    .filter { it.isNotBlank() }
                    .forEach { row ->
                        val (eco, name, pgn) = row.split('\t').also { require(it.size == 3) { "$path 형식 오류: $row" } }
                        val key = positionKey(endFen(pgn))
                        lines++
                        if (table.putIfAbsent(key, Opening(eco = eco, name = name)) != null) duplicates++
                    }
            }
        }
        log.info { "opening book loaded: lines=$lines positions=${table.size} duplicates=$duplicates" }
        return table
    }

    /** "1. e4 e5 2. Nf3" → 수순을 둔 뒤의 FEN */
    private fun endFen(pgn: String): String {
        val sans = pgn.split(' ').filter { it.isNotBlank() && !MOVE_NUMBER.matches(it) }
        val board = Board()
        val moves = MoveList().apply { loadFromSan(sans.joinToString(" ")) }
        moves.forEach { board.doMove(it) }
        return board.fen
    }

    companion object {
        private val RESOURCES = listOf("a", "b", "c", "d", "e").map { "openings/$it.tsv" }
        private val MOVE_NUMBER = Regex("""\d+\.+""")

        /** 포지션 비교 키 = 기물 배치 + 차례 + 캐슬링 권리 (FEN 앞 세 칸) */
        internal fun positionKey(fen: String): String = fen.trim().split(' ').take(3).joinToString(" ")
    }
}

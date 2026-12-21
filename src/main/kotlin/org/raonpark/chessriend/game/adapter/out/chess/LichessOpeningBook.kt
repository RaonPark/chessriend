package org.raonpark.chessriend.game.adapter.out.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.MoveList
import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.game.domain.Opening
import org.raonpark.chessriend.game.domain.OpeningLine
import org.raonpark.chessriend.game.port.out.OpeningBook
import org.springframework.stereotype.Component

private val log = KotlinLogging.logger {}

/**
 * 리체스 공개 오프닝 표 기반 [OpeningBook].
 *
 * - 데이터: `resources/openings/{a..e}.tsv` (열: eco, name, pgn) — github.com/lichess-org/chess-openings, CC0.
 *   갱신 방법과 출처 커밋은 `resources/openings/README.md`.
 * - 각 라인의 수순을 chesslib 으로 재생해 "끝 포지션 → 오프닝" 표와 "이름 → 라인" 표를 만든다(~3,900 라인).
 *   처음 조회할 때 한 번 만든다 — 오프닝을 쓰지 않는 테스트 컨텍스트가 비용을 내지 않도록.
 * - 같은 포지션에 이름이 둘 이상이면 먼저 나온 라인을 쓴다(파일·행 순서).
 * - 같은 이름의 라인이 둘 이상이면 수순이 가장 짧은 라인을 쓴다(그 이름이 처음 붙는 장면). 길이가 같으면 먼저 나온 것.
 */
@Component
class LichessOpeningBook : OpeningBook {

    private val table: Table by lazy { load() }

    override fun lookup(fen: String): Opening? = table.byPosition[positionKey(fen)]

    override fun lineOf(name: String): OpeningLine? = table.byName[name]

    /** 표에 든 포지션 수 (테스트·로그용) */
    internal val size: Int get() = table.byPosition.size

    private class Table(val byPosition: Map<String, Opening>, val byName: Map<String, OpeningLine>)

    private fun load(): Table {
        val byPosition = HashMap<String, Opening>(4096)
        val byName = HashMap<String, OpeningLine>(4096)
        var lines = 0
        var duplicates = 0
        for (path in RESOURCES) {
            val stream = requireNotNull(javaClass.classLoader.getResourceAsStream(path)) { "오프닝 표 없음: $path" }
            stream.bufferedReader().useLines { rows ->
                rows.drop(1) // 헤더: eco, name, pgn
                    .filter { it.isNotBlank() }
                    .forEach { row ->
                        val (eco, name, pgn) = row.split('\t').also { require(it.size == 3) { "$path 형식 오류: $row" } }
                        val line = parseLine(pgn)
                        lines++
                        if (byPosition.putIfAbsent(positionKey(line.fen), Opening(eco = eco, name = name)) != null) duplicates++
                        byName.merge(name, line) { kept, candidate -> if (candidate.moves.size < kept.moves.size) candidate else kept }
                    }
            }
        }
        log.info { "opening book loaded: lines=$lines positions=${byPosition.size} names=${byName.size} duplicates=$duplicates" }
        return Table(byPosition, byName)
    }

    /** "1. e4 e5 2. Nf3" → 수순(SAN)과 그 수순을 둔 뒤의 FEN */
    private fun parseLine(pgn: String): OpeningLine {
        val sans = pgn.split(' ').filter { it.isNotBlank() && !MOVE_NUMBER.matches(it) }
        val board = Board()
        val moves = MoveList().apply { loadFromSan(sans.joinToString(" ")) }
        moves.forEach { board.doMove(it) }
        return OpeningLine(moves = sans, fen = board.fen)
    }

    companion object {
        private val RESOURCES = listOf("a", "b", "c", "d", "e").map { "openings/$it.tsv" }
        private val MOVE_NUMBER = Regex("""\d+\.+""")

        /** 포지션 비교 키 = 기물 배치 + 차례 + 캐슬링 권리 (FEN 앞 세 칸) */
        internal fun positionKey(fen: String): String = fen.trim().split(' ').take(3).joinToString(" ")
    }
}

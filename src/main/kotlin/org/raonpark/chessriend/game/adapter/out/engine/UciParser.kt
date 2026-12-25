package org.raonpark.chessriend.game.adapter.out.engine

import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis
import org.raonpark.chessriend.game.domain.analysis.EngineLine
import org.raonpark.chessriend.game.domain.analysis.PositionEval

/**
 * UCI `info ... score cp|mate N` 라인 파서.
 *
 * UCI 점수는 **side-to-move 관점**이므로 백 관점으로 정규화한다(프론트 engineSearch.ts 와 동일):
 * FEN 의 차례가 흑('b')이면 부호를 뒤집는다.
 *
 * 프로세스 spawn 없이 단위 테스트 가능하도록 순수 함수로 분리.
 */
object UciParser {
    private val CP = Regex("""\bscore cp (-?\d+)""")
    private val MATE = Regex("""\bscore mate (-?\d+)""")

    /** FEN 차례에 따른 부호 보정값(백=+1, 흑=-1). */
    fun flipFor(fen: String): Int =
        if (fen.trim().split(Regex("\\s+")).getOrNull(1) == "b") -1 else 1

    /**
     * 단일 `info` 라인에서 점수를 백 관점으로 추출. score 가 없으면 null.
     */
    fun parseScore(line: String, flip: Int): EvalScore? {
        if (!line.startsWith("info") || " score " !in line) return null
        CP.find(line)?.let { return EvalScore(cp = it.groupValues[1].toInt() * flip, mate = null) }
        MATE.find(line)?.let { return EvalScore(cp = null, mate = it.groupValues[1].toInt() * flip) }
        return null
    }

    /** `info` 한 줄에서 뽑은 MultiPV 라인 정보. [score] 는 백 관점, [move] 는 pv 첫 수(UCI). */
    data class UciInfo(val multipv: Int, val score: EvalScore, val move: String?)

    private val MULTIPV = Regex("""\bmultipv (\d+)""")
    private val PV_FIRST = Regex("""\bpv (\S+)""")

    /** score 가 있는 `info` 라인을 [UciInfo] 로 파싱. multipv 표기가 없으면 1번 라인으로 본다. */
    fun parseInfo(line: String, flip: Int): UciInfo? {
        val score = parseScore(line, flip) ?: return null
        val multipv = MULTIPV.find(line)?.groupValues?.get(1)?.toInt() ?: 1
        return UciInfo(multipv = multipv, score = score, move = PV_FIRST.find(line)?.groupValues?.get(1))
    }

    /**
     * `bestmove` 이전까지의 라인에서 MultiPV 1·2순위의 **마지막** 점수와 최선수를 추출(백 관점).
     * 1순위 점수가 하나도 없으면 null. 2순위 라인이 없으면(강제 수) secondBest 는 null.
     */
    fun extractPositionEval(lines: List<String>, fen: String): PositionEval? {
        val flip = flipFor(fen)
        val latest = HashMap<Int, UciInfo>()
        var bestMoveToken: String? = null
        for (line in lines) {
            if (line.startsWith("bestmove")) {
                bestMoveToken = line.split(Regex("\\s+")).getOrNull(1)?.takeIf { it != "(none)" }
                break
            }
            parseInfo(line, flip)?.let { latest[it.multipv] = it }
        }
        val first = latest[1] ?: return null
        return PositionEval(
            best = first.score,
            secondBest = latest[2]?.score,
            bestMove = first.move ?: bestMoveToken,
        )
    }

    /** `info` 한 줄의 후보 수순 — [score] 는 백 관점, [pv] 는 UCI 수열 */
    data class UciPvLine(val depth: Int, val multipv: Int, val score: EvalScore, val pv: List<String>)

    private val DEPTH = Regex("""\bdepth (\d+)""")
    private val PV = Regex("""\bpv (.+)$""")
    private val BOUND = Regex("""\b(upperbound|lowerbound)\b""")
    private val WHITESPACE = Regex("\\s+")

    /**
     * 점수와 수순이 함께 있는 `info` 줄을 [UciPvLine] 으로. 경계 점수(`upperbound`·`lowerbound`)는 확정 값이 아니라 버린다.
     * multipv 표기가 없으면 1번 라인으로 본다.
     */
    fun parsePvLine(line: String, flip: Int): UciPvLine? {
        if (!line.startsWith("info") || BOUND.containsMatchIn(line)) return null
        val score = parseScore(line, flip) ?: return null
        val depth = DEPTH.find(line)?.groupValues?.get(1)?.toInt() ?: return null
        val pv = PV.find(line)?.groupValues?.get(1)?.trim()?.split(WHITESPACE)?.filter { it.isNotEmpty() }
        if (pv.isNullOrEmpty()) return null
        val multipv = MULTIPV.find(line)?.groupValues?.get(1)?.toInt() ?: 1
        return UciPvLine(depth = depth, multipv = multipv, score = score, pv = pv)
    }

    /**
     * `bestmove` 이전까지의 라인에서 후보 수(MultiPV)들을 뽑는다(백 관점).
     *
     * 깊이마다 1·2·…순위가 따로 갱신되므로, **모든 순위가 나온 가장 깊은 깊이**의 묶음을 쓴다.
     * 시간 상한으로 탐색이 중간에 멈추면 마지막 깊이는 일부 순위만 나와 있어서, 깊이가 섞이지 않게 한 단계 앞을 쓴다.
     * 수순 줄이 하나도 없으면 null.
     */
    fun extractCandidates(lines: List<String>, fen: String): CandidateAnalysis? {
        val flip = flipFor(fen)
        val byDepth = sortedMapOf<Int, MutableMap<Int, UciPvLine>>()
        for (line in lines) {
            if (line.startsWith("bestmove")) break
            parsePvLine(line, flip)?.let { byDepth.getOrPut(it.depth) { HashMap() }[it.multipv] = it }
        }
        if (byDepth.isEmpty()) return null
        val width = byDepth.values.maxOf { it.keys.max() }
        val (depth, ranked) = byDepth.entries.reversed().firstOrNull { (_, ranked) -> (1..width).all { it in ranked } }
            ?: byDepth.entries.last()
        val candidates = (1..width).mapNotNull { ranked[it] }
            .map { EngineLine(move = it.pv.first(), score = it.score, pv = it.pv) }
        return CandidateAnalysis(lines = candidates, depth = depth)
    }

    /**
     * `bestmove` 이전까지의 라인들 중 **마지막** score 를 백 관점으로 반환.
     * 점수 라인이 하나도 없으면 null.
     */
    fun extractEval(lines: List<String>, fen: String): EvalScore? {
        val flip = flipFor(fen)
        var last: EvalScore? = null
        for (line in lines) {
            parseScore(line, flip)?.let { last = it }
            if (line.startsWith("bestmove")) break
        }
        return last
    }
}

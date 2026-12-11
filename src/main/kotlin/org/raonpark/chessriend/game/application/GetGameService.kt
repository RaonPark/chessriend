package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.flow.toList
import org.raonpark.chessriend.game.domain.GameAnnotation
import org.raonpark.chessriend.game.domain.GameNote
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameSearchCriteria
import org.raonpark.chessriend.game.domain.OpeningFamilyCount
import org.raonpark.chessriend.game.port.`in`.GetGameUseCase
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.domain.PagedResult
import org.raonpark.chessriend.shared.exception.GameNotFoundException
import org.springframework.stereotype.Service

private val log = KotlinLogging.logger {}

@Service
class GetGameService(
    private val gameRepository: GameRepository,
) : GetGameUseCase {

    override suspend fun getGame(id: Long): Game =
        gameRepository.findById(id) ?: throw GameNotFoundException(id)

    override suspend fun deleteGame(id: Long) {
        gameRepository.findById(id) ?: throw GameNotFoundException(id)
        gameRepository.deleteById(id)
        log.info { "game deleted: id=$id" }
    }

    override suspend fun deleteGames(ids: List<Long>) {
        gameRepository.deleteByIds(ids)
        log.info { "games deleted in batch: count=${ids.size}" }
    }

    override suspend fun deleteAllGames() {
        gameRepository.deleteAll()
        log.warn { "all games deleted" }
    }

    override suspend fun updateNote(id: Long, nickname: String?, memo: String?): GameNote {
        val note = GameNote.of(nickname, memo)
        gameRepository.findById(id) ?: throw GameNotFoundException(id)
        gameRepository.updateNote(id, note)
        return note
    }

    override suspend fun updateAnnotations(id: Long, annotations: GameAnnotation) {
        gameRepository.findById(id) ?: throw GameNotFoundException(id)
        gameRepository.updateAnnotations(id, annotations)
        log.debug { "annotations updated: gameId=$id" }
    }

    override suspend fun getOpeningGroups(): List<OpeningFamilyCount> =
        OpeningFamilyCount.groupOf(gameRepository.countByOpening())

    override suspend fun getGames(
        page: Int,
        size: Int,
        criteria: GameSearchCriteria,
    ): PagedResult<Game> {
        val offset = page * size
        val content = gameRepository.findAll(offset, size, criteria).toList()
        val totalElements = gameRepository.count(criteria)
        val totalPages = if (totalElements == 0L) 0 else ((totalElements + size - 1) / size).toInt()

        return PagedResult(
            content = content,
            page = page,
            size = size,
            totalElements = totalElements,
            totalPages = totalPages,
        )
    }
}

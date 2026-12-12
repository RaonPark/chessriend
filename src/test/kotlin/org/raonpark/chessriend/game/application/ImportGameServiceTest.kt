package org.raonpark.chessriend.game.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.port.out.ChessGameClient
import org.raonpark.chessriend.game.port.out.GameFetchCriteria
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.exception.ExternalApiException
import org.raonpark.chessriend.shared.exception.ImportAlreadyInProgressException
import org.raonpark.chessriend.shared.exception.ImportCooldownException
import org.raonpark.chessriend.shared.exception.UnsupportedGameSourceException
import org.raonpark.chessriend.shared.resilience.LocalCooldown
import org.raonpark.chessriend.shared.resilience.LocalDistributedLock
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlin.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ImportGameServiceTest : DescribeSpec({

    val lichessClient = mockk<ChessGameClient> {
        io.mockk.every { source } returns GameSource.LICHESS
    }
    val gameRepository = mockk<GameRepository>()
    // 기본: 표 판정이 게임을 그대로 돌려준다 (판정 자체는 OpeningClassifierTest)
    val openingClassifier = mockk<OpeningClassifier> {
        io.mockk.every { classify(any<Game>()) } answers { firstArg() }
    }
    val distributedLock = LocalDistributedLock()
    val importProperties = ImportProperties(cooldownSeconds = 60)
    // 성공한 가져오기는 쿨다운을 건다 → 테스트끼리 막지 않도록 테스트마다 새 쿨다운·서비스
    var cooldown = LocalCooldown()
    var service = ImportGameService(listOf(lichessClient), gameRepository, openingClassifier, distributedLock, cooldown, importProperties)

    beforeEach {
        // 응답 설정은 두고 호출 기록만 지운다 — verify(exactly = …) 가 앞 테스트의 호출을 세지 않도록
        io.mockk.clearMocks(lichessClient, gameRepository, answers = false)
        cooldown = LocalCooldown()
        service = ImportGameService(listOf(lichessClient), gameRepository, openingClassifier, distributedLock, cooldown, importProperties)
        // 기본: 이 닉네임으로 저장한 게임이 없다 → 기간 없이 가져와도 since 가 비어 있다
        coEvery { gameRepository.findLatestPlayedAt(any(), any()) } returns null
    }

    val criteria = GameFetchCriteria(username = "testuser")

    fun createGame(sourceGameId: String, id: Long? = null) = Game(
        id = id,
        source = GameSource.LICHESS,
        sourceGameId = sourceGameId,
        ownerUsername = "testuser",
        players = Players(Player("White", 1500), Player("Black", 1500)),
        moves = listOf(Move(1, Color.WHITE, "e4", "fen", 3.seconds, null)),
        result = GameResult.WHITE_WIN,
        timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
        opening = null,
        pgn = "1. e4 1-0",
        playedAt = Instant.now(),
        importedAt = Instant.now(),
    )

    describe("importGames") {
        it("새 게임을 가져와서 저장한다") {
            val game = createGame("game1")
            val savedGame = game.copy(id = 1L)

            io.mockk.every { lichessClient.fetchGames(criteria) } returns flowOf(game)
            coEvery { gameRepository.existsBySourceGameId("game1") } returns false
            coEvery { gameRepository.save(game) } returns savedGame

            val result = service.importGames(GameSource.LICHESS, criteria).toList()

            result.size shouldBe 1
            result[0].id shouldBe 1L
            coVerify(exactly = 1) { gameRepository.save(game) }
        }

        it("가져온 게임의 오프닝을 표로 판정해 저장한다") {
            val game = createGame("game-opening").copy(opening = Opening(eco = null, name = "Kings Pawn Opening 1...e5"))
            val classified = game.copy(opening = Opening(eco = "C20", name = "King's Pawn Game"))

            io.mockk.every { lichessClient.fetchGames(criteria) } returns flowOf(game)
            coEvery { gameRepository.existsBySourceGameId("game-opening") } returns false
            io.mockk.every { openingClassifier.classify(game) } returns classified
            coEvery { gameRepository.save(classified) } returns classified.copy(id = 9L)

            val result = service.importGames(GameSource.LICHESS, criteria).toList()

            result.single().opening shouldBe Opening(eco = "C20", name = "King's Pawn Game")
            coVerify(exactly = 1) { gameRepository.save(classified) }
        }

        it("이미 존재하는 게임은 skip한다") {
            val game1 = createGame("existing")
            val game2 = createGame("new")
            val savedGame2 = game2.copy(id = 2L)

            io.mockk.every { lichessClient.fetchGames(criteria) } returns flowOf(game1, game2)
            coEvery { gameRepository.existsBySourceGameId("existing") } returns true
            coEvery { gameRepository.existsBySourceGameId("new") } returns false
            coEvery { gameRepository.save(game2) } returns savedGame2

            val result = service.importGames(GameSource.LICHESS, criteria).toList()

            result.size shouldBe 1
            result[0].sourceGameId shouldBe "new"
            coVerify(exactly = 0) { gameRepository.save(match { it.sourceGameId == "existing" }) }
        }

        it("지원하지 않는 source는 UnsupportedGameSourceException을 던진다") {
            shouldThrow<org.raonpark.chessriend.shared.exception.UnsupportedGameSourceException> {
                service.importGames(GameSource.CHESS_COM, criteria).toList()
            }
        }

        it("max는 중복 제거 후 적용된다 (이미 저장된 게임이 카운트를 갉아먹지 않음)") {
            // 클라이언트는 4개 emit: [existing1, new1, existing2, new2]
            // max=2 이면 "새 게임 2개"가 되어야 함 → new1, new2 저장
            val existing1 = createGame("existing-1")
            val new1 = createGame("new-1")
            val existing2 = createGame("existing-2")
            val new2 = createGame("new-2")

            val criteriaMax2 = GameFetchCriteria(username = "testuser", max = 2)
            io.mockk.every { lichessClient.fetchGames(criteriaMax2) } returns
                flowOf(existing1, new1, existing2, new2)
            coEvery { gameRepository.existsBySourceGameId("existing-1") } returns true
            coEvery { gameRepository.existsBySourceGameId("existing-2") } returns true
            coEvery { gameRepository.existsBySourceGameId("new-1") } returns false
            coEvery { gameRepository.existsBySourceGameId("new-2") } returns false
            coEvery { gameRepository.save(new1) } returns new1.copy(id = 1L)
            coEvery { gameRepository.save(new2) } returns new2.copy(id = 2L)

            val result = service.importGames(GameSource.LICHESS, criteriaMax2).toList()

            result.size shouldBe 2
            result[0].sourceGameId shouldBe "new-1"
            result[1].sourceGameId shouldBe "new-2"
        }

        it("max보다 적은 새 게임이 있으면 있는 만큼만 반환한다") {
            val existing = createGame("existing")
            val new1 = createGame("new-1")

            val criteriaMax5 = GameFetchCriteria(username = "testuser", max = 5)
            io.mockk.every { lichessClient.fetchGames(criteriaMax5) } returns flowOf(existing, new1)
            coEvery { gameRepository.existsBySourceGameId("existing") } returns true
            coEvery { gameRepository.existsBySourceGameId("new-1") } returns false
            coEvery { gameRepository.save(new1) } returns new1.copy(id = 1L)

            val result = service.importGames(GameSource.LICHESS, criteriaMax5).toList()

            result.size shouldBe 1
        }

        it("max가 null이면 모든 새 게임을 반환한다") {
            val new1 = createGame("new-1")
            val new2 = createGame("new-2")
            val new3 = createGame("new-3")

            io.mockk.every { lichessClient.fetchGames(criteria) } returns flowOf(new1, new2, new3)
            coEvery { gameRepository.existsBySourceGameId(any()) } returns false
            coEvery { gameRepository.save(any()) } answers {
                val g = firstArg<Game>()
                g.copy(id = g.sourceGameId.last().digitToInt().toLong())
            }

            val result = service.importGames(GameSource.LICHESS, criteria).toList()

            result.size shouldBe 3
        }

        it("동일 소스와 유저의 가져오기가 이미 진행 중이면 ImportAlreadyInProgressException 을 던진다") {
            val existingToken = distributedLock.tryLock("import:LICHESS:lockeduser", 1.minutes)
            try {
                shouldThrow<ImportAlreadyInProgressException> {
                    service.importGames(GameSource.LICHESS, GameFetchCriteria(username = "LockedUser")).toList()
                }
            } finally {
                if (existingToken != null) {
                    distributedLock.unlock("import:LICHESS:lockeduser", existingToken)
                }
            }
        }
    }

    describe("새 게임만 가져오기") {
        val latest = Instant.parse("2026-12-10T12:30:00Z")
        var saved2 = false

        it("기간을 고르지 않으면 마지막으로 저장한 게임 다음부터 오래된 순으로 이어 받는다") {
            val since = criteria.copy(since = latest, oldestFirst = true)
            coEvery { gameRepository.findLatestPlayedAt(GameSource.LICHESS, "testuser") } returns latest
            io.mockk.every { lichessClient.fetchGames(since) } returns flowOf()

            service.importGames(GameSource.LICHESS, criteria).toList()

            io.mockk.verify(exactly = 1) { lichessClient.fetchGames(since) }
        }

        it("새 게임이 max 보다 많으면 오래된 N판만 받고, 다음 가져오기는 그 뒤부터 이어 받는다 (사이가 비지 않는다)") {
            // 마지막 저장 게임 뒤로 새 게임 3판(오래된 순으로 내려온다), max=2
            val g1 = createGame("next-1").copy(playedAt = Instant.parse("2026-12-11T01:00:00Z"))
            val g2 = createGame("next-2").copy(playedAt = Instant.parse("2026-12-11T02:00:00Z"))
            val g3 = createGame("next-3").copy(playedAt = Instant.parse("2026-12-11T03:00:00Z"))
            val first = GameFetchCriteria(username = "gapuser", max = 2, since = latest, oldestFirst = true)
            val second = first.copy(since = g2.playedAt)
            coEvery { gameRepository.findLatestPlayedAt(GameSource.LICHESS, "gapuser") } returnsMany listOf(latest, g2.playedAt)
            io.mockk.every { lichessClient.fetchGames(first) } returns flowOf(g1, g2, g3)
            io.mockk.every { lichessClient.fetchGames(second) } returns flowOf(g2, g3)
            coEvery { gameRepository.existsBySourceGameId(any()) } answers { firstArg<String>() == "next-2" && saved2 }
            coEvery { gameRepository.save(any()) } answers {
                val g = firstArg<Game>()
                if (g.sourceGameId == "next-2") saved2 = true
                g.copy(id = 1L)
            }

            val firstRun = service.importGames(GameSource.LICHESS, GameFetchCriteria(username = "gapuser", max = 2)).toList()
            cooldown = LocalCooldown() // 쿨다운은 따로 검증 — 이 테스트에서는 바로 다시 가져온다
            service = ImportGameService(listOf(lichessClient), gameRepository, openingClassifier, distributedLock, cooldown, importProperties)
            val secondRun = service.importGames(GameSource.LICHESS, GameFetchCriteria(username = "gapuser", max = 2)).toList()

            firstRun.map { it.sourceGameId } shouldBe listOf("next-1", "next-2")
            secondRun.map { it.sourceGameId } shouldBe listOf("next-3")
        }

        it("저장한 게임이 없으면 since 없이 가져온다") {
            io.mockk.every { lichessClient.fetchGames(criteria) } returns flowOf()

            service.importGames(GameSource.LICHESS, criteria).toList()

            io.mockk.verify(exactly = 1) { lichessClient.fetchGames(criteria) }
        }

        it("기간을 고르면(시작이든 끝이든) 마지막 게임 시각을 쓰지 않는다") {
            val older = criteria.copy(since = Instant.parse("2024-01-01T00:00:00Z"))
            val untilOnly = GameFetchCriteria(username = "untiluser", until = Instant.parse("2024-12-31T23:59:59Z"))
            coEvery { gameRepository.findLatestPlayedAt(any(), any()) } returns latest
            io.mockk.every { lichessClient.fetchGames(older) } returns flowOf()
            io.mockk.every { lichessClient.fetchGames(untilOnly) } returns flowOf()

            service.importGames(GameSource.LICHESS, older).toList()
            service.importGames(GameSource.LICHESS, untilOnly).toList()

            io.mockk.verify(exactly = 1) { lichessClient.fetchGames(older) }
            io.mockk.verify(exactly = 1) { lichessClient.fetchGames(untilOnly) }
        }
    }

    describe("가져오기 쿨다운") {
        it("성공한 뒤에는 같은 플랫폼·닉네임(대소문자 무시)을 60초 동안 막는다 — 새 게임이 없어도") {
            io.mockk.every { lichessClient.fetchGames(any()) } returns flowOf()
            service.importGames(GameSource.LICHESS, criteria).toList()

            val ex = shouldThrow<ImportCooldownException> {
                service.importGames(GameSource.LICHESS, GameFetchCriteria(username = "TestUser")).toList()
            }
            ex.retryAfterSeconds shouldBe 60L
            io.mockk.verify(exactly = 1) { lichessClient.fetchGames(any()) }
        }

        it("기간을 골라 가져와도 쿨다운을 적용한다") {
            io.mockk.every { lichessClient.fetchGames(any()) } returns flowOf()
            service.importGames(GameSource.LICHESS, criteria).toList()

            shouldThrow<ImportCooldownException> {
                service.importGames(GameSource.LICHESS, criteria.copy(since = Instant.parse("2020-01-01T00:00:00Z"))).toList()
            }
        }

        it("다른 닉네임은 막지 않는다") {
            io.mockk.every { lichessClient.fetchGames(any()) } returns flowOf()
            service.importGames(GameSource.LICHESS, criteria).toList()

            service.importGames(GameSource.LICHESS, GameFetchCriteria(username = "otheruser")).toList()

            io.mockk.verify(exactly = 2) { lichessClient.fetchGames(any()) }
        }

        it("외부 API 오류로 실패하면 쿨다운을 걸지 않는다 — 바로 다시 시도할 수 있다") {
            io.mockk.every { lichessClient.fetchGames(any()) } returns flow { throw ExternalApiException("lichess down") }
            shouldThrow<ExternalApiException> { service.importGames(GameSource.LICHESS, criteria).toList() }

            cooldown.remaining("import:LICHESS:testuser") shouldBe Duration.ZERO
        }

        it("도중에 중단하면(구독 취소) 쿨다운을 걸지 않는다") {
            val g1 = createGame("cancel-1")
            val g2 = createGame("cancel-2")
            io.mockk.every { lichessClient.fetchGames(any()) } returns flowOf(g1, g2)
            coEvery { gameRepository.existsBySourceGameId(any()) } returns false
            coEvery { gameRepository.save(any()) } answers { firstArg<Game>().copy(id = 1L) }

            service.importGames(GameSource.LICHESS, criteria).take(1).toList()

            cooldown.remaining("import:LICHESS:testuser") shouldBe Duration.ZERO
        }

        it("쿨다운으로 거절해도 락은 풀린다") {
            io.mockk.every { lichessClient.fetchGames(any()) } returns flowOf()
            service.importGames(GameSource.LICHESS, criteria).toList()
            shouldThrow<ImportCooldownException> { service.importGames(GameSource.LICHESS, criteria).toList() }

            val token = distributedLock.tryLock("import:LICHESS:testuser", 1.minutes)
            (token != null) shouldBe true
            distributedLock.unlock("import:LICHESS:testuser", requireNotNull(token))
        }
    }

    describe("getImportStatus") {
        it("마지막 게임 시각과 남은 쿨다운(초, 올림)을 돌려준다") {
            val latest = Instant.parse("2026-12-10T12:30:00Z")
            coEvery { gameRepository.findLatestPlayedAt(GameSource.LICHESS, "testuser") } returns latest

            val before = service.getImportStatus(GameSource.LICHESS, "testuser")
            before.latestGameAt shouldBe latest
            before.cooldownRemainingSeconds shouldBe 0L

            io.mockk.every { lichessClient.fetchGames(any()) } returns flowOf()
            service.importGames(GameSource.LICHESS, criteria).toList()

            val after = service.getImportStatus(GameSource.LICHESS, "TESTUSER")
            after.cooldownRemainingSeconds shouldBe 60L
        }

        it("가져온 게임이 없으면 latestGameAt 은 null") {
            service.getImportStatus(GameSource.LICHESS, "newbie").latestGameAt shouldBe null
        }

        it("온라인 가져오기가 없는 소스(PGN)는 UnsupportedGameSourceException") {
            shouldThrow<UnsupportedGameSourceException> { service.getImportStatus(GameSource.PGN, "testuser") }
        }

        it("빈 닉네임은 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> { service.getImportStatus(GameSource.LICHESS, " ") }
        }
    }
})

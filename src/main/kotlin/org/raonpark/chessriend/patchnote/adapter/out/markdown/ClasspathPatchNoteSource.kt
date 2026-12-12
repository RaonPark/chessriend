package org.raonpark.chessriend.patchnote.adapter.out.markdown

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.port.out.PatchNoteSource
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.stereotype.Component

private val log = KotlinLogging.logger {}

/**
 * classpath `patch-notes` 폴더의 패치 노트 글(`.md`) — 위치는 [LOCATION].
 *
 * - 정본은 `docs/patch-notes/YYYY-MM-DD_*.md`. 빌드(`processResources`)가 리소스로 복사한다(`build.gradle.kts`)
 * - 글은 배포할 때만 바뀌므로 처음 조회할 때 한 번 읽어 둔다(`LichessOpeningBook`과 같은 방식)
 * - 형식이 틀리거나 버전이 겹치면 [IllegalStateException] — 서버 쪽 데이터 문제라 400이 아니라 500.
 *   실제 글 전체를 읽는 `ClasspathPatchNoteSourceTest`가 배포 전에 잡는다
 */
@Component
class ClasspathPatchNoteSource : PatchNoteSource {

    private val notes: List<PatchNote> by lazy { load() }

    override fun findAll(): List<PatchNote> = notes

    private fun load(): List<PatchNote> {
        val resources = PathMatchingResourcePatternResolver().getResources(LOCATION)
        val loaded = try {
            resources.map { resource ->
                val name = resource.filename ?: resource.description
                PatchNoteMarkdown.parse(resource.inputStream.bufferedReader().use { it.readText() }, name)
            }.also(PatchNoteMarkdown::requireUniqueVersions)
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("패치 노트 형식 오류 — ${e.message}", e)
        }
        log.info { "patch notes loaded: count=${loaded.size} latest=${loaded.maxOfOrNull { it.version }}" }
        return loaded
    }

    companion object {
        internal const val LOCATION = "classpath*:patch-notes/*.md"
    }
}

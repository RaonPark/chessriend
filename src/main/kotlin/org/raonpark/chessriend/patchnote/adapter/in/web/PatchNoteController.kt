package org.raonpark.chessriend.patchnote.adapter.`in`.web

import org.raonpark.chessriend.patchnote.domain.PatchVersion
import org.raonpark.chessriend.patchnote.port.`in`.GetPatchNotesUseCase
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** 앱 안의 패치 노트 — 버전 목록과 버전별 글 */
@RestController
@RequestMapping("/api/patch-notes")
class PatchNoteController(
    private val getPatchNotesUseCase: GetPatchNotesUseCase,
) {

    /** 모든 버전 — 최신부터. 상단 메뉴 N 표시·꼬리말 현재 버전도 이 목록의 첫 버전을 쓴다 */
    @GetMapping
    suspend fun list(): List<PatchNoteSummaryResponse> =
        getPatchNotesUseCase.getAll().map(PatchNoteSummaryResponse::from)

    /** 버전 하나의 글. 버전 형식이 아니면(`1.2`, `abc`) 400, 없는 버전이면 404 */
    @GetMapping("/{version}")
    suspend fun get(@PathVariable version: String): PatchNoteResponse =
        PatchNoteResponse.from(getPatchNotesUseCase.get(PatchVersion.parse(version)))
}

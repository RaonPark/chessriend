package org.raonpark.chessriend.patchnote.port.`in`

import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.domain.PatchVersion

interface GetPatchNotesUseCase {
    /** 모든 패치 노트 — 최신 버전부터 */
    fun getAll(): List<PatchNote>

    /** [version]의 패치 노트. 없으면 `PatchNoteNotFoundException` */
    fun get(version: PatchVersion): PatchNote
}

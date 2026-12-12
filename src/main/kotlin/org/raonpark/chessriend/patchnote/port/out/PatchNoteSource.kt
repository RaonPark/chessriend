package org.raonpark.chessriend.patchnote.port.out

import org.raonpark.chessriend.patchnote.domain.PatchNote

/** 패치 노트 글을 읽어 오는 곳. 글은 배포할 때만 바뀐다 */
interface PatchNoteSource {
    /** 모든 패치 노트. 순서는 정하지 않는다. 버전은 서로 다르다 */
    fun findAll(): List<PatchNote>
}

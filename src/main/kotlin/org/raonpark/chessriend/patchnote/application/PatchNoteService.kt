package org.raonpark.chessriend.patchnote.application

import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.domain.PatchVersion
import org.raonpark.chessriend.patchnote.port.`in`.GetPatchNotesUseCase
import org.raonpark.chessriend.patchnote.port.out.PatchNoteSource
import org.raonpark.chessriend.shared.exception.PatchNoteNotFoundException
import org.springframework.stereotype.Service

@Service
class PatchNoteService(
    private val patchNoteSource: PatchNoteSource,
) : GetPatchNotesUseCase {

    override fun getAll(): List<PatchNote> =
        patchNoteSource.findAll().sortedByDescending { it.version }

    override fun get(version: PatchVersion): PatchNote =
        patchNoteSource.findAll().firstOrNull { it.version == version }
            ?: throw PatchNoteNotFoundException(version.toString())
}

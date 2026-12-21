import { useState } from 'react'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { useConfirm } from '@/shared/hooks/useConfirm'
import { useDeleteFolder, useRenameFolder } from '../api/mutations'
import { NameDialog } from '../components/NameDialog'
import type { LnbSelection } from '../utils/gameFilters'

interface FolderRef {
  id: string
  name: string
}

/**
 * 폴더 이름 변경·삭제 (LNB 폴더 메뉴와 목록 제목 옆 버튼이 함께 쓴다).
 * 고른 폴더를 바꾸면 제목도 새 이름으로, 지우면 "모든 게임"으로 돌아간다. dialogs를 화면에 그려야 창이 뜬다
 */
export function useFolderEditing({ selection, onSelect }: { selection: LnbSelection; onSelect: (selection: LnbSelection) => void }) {
  const renameFolder = useRenameFolder()
  const deleteFolder = useDeleteFolder()
  const { confirm, dialogProps } = useConfirm()
  const [renaming, setRenaming] = useState<FolderRef | null>(null)

  async function requestDelete(folder: FolderRef) {
    const ok = await confirm({
      title: '폴더 삭제',
      message: `"${folder.name}" 폴더를 삭제하시겠습니까? 폴더 안의 게임은 지워지지 않고 "모든 게임"에 남습니다.`,
      confirmLabel: '삭제',
      variant: 'danger',
    })
    if (!ok) return
    await deleteFolder.mutateAsync(folder.id)
    if (selection.type === 'folder' && selection.id === folder.id) onSelect({ type: 'all' })
  }

  const dialogs = (
    <>
      <NameDialog
        open={renaming !== null}
        title="폴더 이름 변경"
        confirmLabel="저장"
        initialName={renaming?.name ?? ''}
        isPending={renameFolder.isPending}
        onSubmit={async (name) => {
          if (!renaming) return
          await renameFolder.mutateAsync({ id: renaming.id, name })
          if (selection.type === 'folder' && selection.id === renaming.id) onSelect({ type: 'folder', id: renaming.id, name })
        }}
        onClose={() => setRenaming(null)}
      />
      <ConfirmDialog {...dialogProps} />
    </>
  )

  return { requestRename: setRenaming, requestDelete, dialogs }
}

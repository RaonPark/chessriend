import { useMemo } from 'react'
import { useParams, Link, useNavigate, useSearchParams } from 'react-router-dom'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { useConfirm } from '@/shared/hooks/useConfirm'
import { useGame } from '../api/queries'
import { useDeleteGame, useUpdateAnnotations } from '../api/mutations'
import { useBoardStore } from '../stores/boardStore'
import { getPlayerBadge } from '../utils/outcome'
import { parseLineParam } from '../utils/lineParam'
import { GameViewer } from './GameViewer'
import { GameInfoPanel } from './GameInfoPanel'
import { PlayerBar } from './PlayerBar'
import { GameNicknameHeader } from './GameNote'

export function GameDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  // ?move=N — 그 수(0-based ply)를 둔 직후 포지션으로 열기 (퍼즐 → "원본 게임에서 보기")
  const [searchParams] = useSearchParams()
  const initialMoveIndex = parseMoveParam(searchParams.get('move'))
  // &line=uci,uci — 그 장면에서 변형선으로 넣을 수순 (퍼즐 → 경기 보러 가기, 실전에서 놓친 정답). move 가 있어야 쓴다
  const rawLine = searchParams.get('line')
  const initialLine = useMemo(
    () => (initialMoveIndex != null ? parseLineParam(rawLine) : undefined),
    [initialMoveIndex, rawLine],
  )
  const { data: game, isLoading, error, refetch } = useGame(id!)
  const deleteMutation = useDeleteGame()
  const annotationMutation = useUpdateAnnotations(id!)
  const getAnnotationsSnapshot = useBoardStore((s) => s.getAnnotationsSnapshot)
  const markAnnotationsClean = useBoardStore((s) => s.markAnnotationsClean)
  const { confirm, dialogProps } = useConfirm()

  function handleSaveAnnotations() {
    const snapshot = getAnnotationsSnapshot()
    annotationMutation.mutate(snapshot, {
      onSuccess: () => markAnnotationsClean(),
    })
  }

  async function handleDelete() {
    const ok = await confirm({
      title: '게임 삭제',
      message: '이 게임을 삭제하시겠습니까?',
      confirmLabel: '삭제',
      variant: 'danger',
    })
    if (!ok) return
    deleteMutation.mutate(id!, {
      onSuccess: () => navigate('/games'),
    })
  }

  if (isLoading) return <LoadingSpinner />
  if (error) return <ErrorMessage message="게임 정보를 불러오지 못했습니다." onRetry={() => refetch()} />
  if (!game) return null

  const hasMoves = game.moves && game.moves.length > 0

  return (
    <>
      {hasMoves ? (
        // 보드 + 패널(목록 링크·이름·탭·대국자·기보·메모·경기 정보). 삭제는 "경기 정보" 탭에 있음
        <GameViewer
          game={game}
          initialMoveIndex={initialMoveIndex}
          initialLine={initialLine}
          onSaveAnnotations={handleSaveAnnotations}
          isSaving={annotationMutation.isPending}
          onDelete={handleDelete}
          isDeleting={deleteMutation.isPending}
        />
      ) : (
        // 수가 없는 게임: 보드 없이 대국자와 경기 정보만
        <div className="max-w-xl space-y-3">
          <Link to="/games" className="inline-block text-[13px] font-semibold text-brand hover:underline dark:text-brand-dark">
            &larr; 게임 목록
          </Link>
          <GameNicknameHeader nickname={game.nickname} />
          <div className="divide-y divide-stone-100 rounded-lg bg-white ring-1 ring-stone-200 dark:divide-stone-800/70 dark:bg-surface-dark dark:ring-stone-800">
            {(['white', 'black'] as const).map((color) => (
              <PlayerBar
                key={color}
                color={color}
                name={game[color].name}
                rating={game[color].rating}
                badge={getPlayerBadge(game, color)}
                stats={null}
              />
            ))}
          </div>
          <GameInfoPanel game={game} analysis={null} onDelete={handleDelete} isDeleting={deleteMutation.isPending} />
        </div>
      )}

      <ConfirmDialog {...dialogProps} />
    </>
  )
}

function parseMoveParam(raw: string | null): number | undefined {
  if (raw == null || !/^-?\d+$/.test(raw)) return undefined
  return Number(raw)
}

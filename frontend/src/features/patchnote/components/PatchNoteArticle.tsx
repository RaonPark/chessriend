import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { usePatchNote } from '../api/queries'
import type { PatchNoteSummary } from '../types/patchNote'
import { formatPatchDate } from '../utils/patchVersion'
import { LatestChip, PatchTypeChip, PatchVersionBadge } from './PatchNoteBadges'
import { PatchNoteInline, PatchNoteMarkdown } from './PatchNoteMarkdown'

interface PatchNoteArticleProps {
  /** 머리(버전·날짜·제목·예고)는 목록에 있던 값으로 바로 그리고, 본문만 따로 받는다 */
  note: PatchNoteSummary
  isLatest: boolean
  older?: PatchNoteSummary
  newer?: PatchNoteSummary
  onSelect: (version: string) => void
}

/** 패치 노트 화면 오른쪽 — 고른 버전의 글 + 이전·다음 버전 */
export function PatchNoteArticle({ note, isLatest, older, newer, onSelect }: PatchNoteArticleProps) {
  const { data, isLoading, error, refetch } = usePatchNote(note.version)

  return (
    <article className="rounded-lg bg-white px-5 py-6 ring-1 ring-stone-200 sm:px-10 sm:py-8 dark:bg-surface-dark dark:ring-stone-800">
      <header className="break-keep">
        <div className="flex flex-wrap items-center gap-2">
          <PatchVersionBadge version={note.version} />
          <PatchTypeChip type={note.type} />
          {isLatest && <LatestChip />}
          <span className="ml-auto text-[13px] tabular-nums text-stone-400 dark:text-stone-500">{formatPatchDate(note.date)}</span>
        </div>
        <h2 className="mt-4 text-balance text-[28px] font-extrabold leading-tight tracking-tight text-stone-900 dark:text-stone-50">{note.title}</h2>
        <p className="mt-2 text-[16px] leading-7 text-stone-600 dark:text-stone-300">
          <PatchNoteInline text={note.summary} />
        </p>
      </header>

      <div className="mt-8">
        {isLoading ? (
          <LoadingSpinner />
        ) : error ? (
          <ErrorMessage message="패치 노트를 불러오지 못했습니다." onRetry={() => refetch()} />
        ) : (
          data && <PatchNoteMarkdown content={data.content} />
        )}
      </div>

      {(older || newer) && (
        <nav
          aria-label="이전·다음 버전"
          className="mt-10 grid grid-cols-2 gap-4 border-t border-stone-200 pt-4 dark:border-stone-800"
        >
          {older ? <SiblingButton note={older} label="← 이전 버전" onSelect={onSelect} /> : <span />}
          {newer && <SiblingButton note={newer} label="다음 버전 →" alignRight onSelect={onSelect} />}
        </nav>
      )}
    </article>
  )
}

function SiblingButton({
  note,
  label,
  alignRight = false,
  onSelect,
}: {
  note: PatchNoteSummary
  label: string
  alignRight?: boolean
  onSelect: (version: string) => void
}) {
  return (
    <button
      type="button"
      onClick={() => onSelect(note.version)}
      className={`min-w-0 rounded-md px-3 py-2.5 transition hover:bg-stone-50 dark:hover:bg-white/[0.03] ${alignRight ? 'text-right' : 'text-left'}`}
    >
      <span className="block text-[12px] text-stone-400 dark:text-stone-500">{label}</span>
      <span className="mt-0.5 block truncate text-[14px] font-semibold text-stone-800 dark:text-stone-100">
        <span className="font-mono">v{note.version}</span> {note.title}
      </span>
    </button>
  )
}

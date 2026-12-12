import { Children, type ReactNode } from 'react'
import ReactMarkdown, { type Components, type ExtraProps } from 'react-markdown'
import remarkGfm from 'remark-gfm'

/**
 * 패치 노트 본문 마크다운 → 화면.
 * 패치 노트 양식(`docs/patch-notes/TEMPLATE.md`)의 요소를 시안(`docs/mockups/patch-notes-ui.html`) 모양으로 그린다.
 *
 * | 마크다운 | 화면 |
 * |---|---|
 * | `## ✨ 패치 하이라이트` 등 | 밑줄 있는 절 제목 |
 * | `### 기능 — 어디서` | ` — ` 뒤(위치)를 흐린 글씨로 |
 * | 머리 칸이 모두 이모지로 시작하고 내용이 한 줄인 표 (하이라이트) | 카드 |
 * | `> 💬 **개발자 코멘트**` 인용 | 말풍선 상자 |
 * | `**확인 사항**`으로 시작하는 문단 | 상자 |
 * | `※`로 시작하는 문단 | 작은 회색 글씨 |
 * | `` `[분석]` `` | 영역 태그 |
 * | `---` | 숨김 (절 제목에 이미 선이 있다) |
 * | 문단 안 줄바꿈 | 그대로 줄을 바꾼다 (문장마다 줄을 바꿔 쓰므로) |
 * | 제목·문단 맨 앞 이모지 | 따로 떼어 간격을 준다 |
 */
export function PatchNoteMarkdown({ content }: { content: string }) {
  return (
    <div className="break-keep">
      <ReactMarkdown remarkPlugins={[remarkGfm]} components={components}>
        {content}
      </ReactMarkdown>
    </div>
  )
}

/** 한 줄 예고처럼 문단 없이 인라인만 (`!!` 같은 코드, 굵은 글씨) */
export function PatchNoteInline({ text }: { text: string }) {
  return (
    <ReactMarkdown allowedElements={['code', 'strong', 'em']} unwrapDisallowed components={components}>
      {text}
    </ReactMarkdown>
  )
}

type HastElement = NonNullable<ExtraProps['node']>
type HastNode = HastElement | HastElement['children'][number]

function textOf(node: HastNode): string {
  if (node.type === 'text') return node.value
  if (node.type === 'element') return node.children.map(textOf).join('')
  return ''
}

function childElements(node: HastElement | undefined, tagName: string): HastElement[] {
  return (node?.children ?? []).filter(
    (child): child is HastElement => child.type === 'element' && child.tagName === tagName,
  )
}

const STARTS_WITH_EMOJI = /^\p{Extended_Pictographic}/u

interface HighlightCard {
  emoji: string
  title: string
  description: string
}

/** 하이라이트 표(머리 칸이 모두 이모지로 시작, 내용 한 줄)면 카드 목록, 아니면 null */
function toHighlightCards(table: HastElement | undefined): HighlightCard[] | null {
  const headRow = childElements(childElements(table, 'thead')[0], 'tr')[0]
  const bodyRows = childElements(childElements(table, 'tbody')[0], 'tr')
  if (!headRow || bodyRows.length !== 1) return null
  const heads = childElements(headRow, 'th').map((cell) => textOf(cell).trim())
  const cells = childElements(bodyRows[0], 'td').map((cell) => textOf(cell).trim())
  if (heads.length === 0 || heads.length !== cells.length || !heads.every((h) => STARTS_WITH_EMOJI.test(h))) {
    return null
  }
  return heads.map((head, i) => {
    const space = head.indexOf(' ')
    return {
      emoji: space > 0 ? head.slice(0, space) : head,
      title: space > 0 ? head.slice(space + 1).trim() : '',
      description: cells[i],
    }
  })
}

// 좁은 화면에서는 한 줄에 하나씩 — 3·4칸이면 카드 글이 한 글자씩 꺾인다
const CARD_COLUMNS: Record<number, string> = {
  1: 'grid-cols-1',
  2: 'sm:grid-cols-2',
  3: 'sm:grid-cols-3',
  4: 'sm:grid-cols-2 lg:grid-cols-4',
}

/** `### 기능 이름 — 어디서` → [기능 이름, 어디서]. ` — `가 없으면 뒤는 빈 배열 */
function splitLocation(children: ReactNode): [ReactNode[], ReactNode[]] {
  const parts = Children.toArray(children)
  const index = parts.findIndex((part) => typeof part === 'string' && part.includes(' — '))
  if (index < 0) return [parts, []]
  const text = parts[index] as string
  const cut = text.indexOf(' — ')
  return [
    [...parts.slice(0, index), text.slice(0, cut)],
    [text.slice(cut + ' — '.length), ...parts.slice(index + 1)],
  ]
}

/** 맨 앞 이모지 하나(⚖️ 🏷️ 처럼 변형 선택자가 붙은 것 포함)와 뒤따르는 공백 */
const LEADING_EMOJI = /^(\p{Extended_Pictographic}[\uFE0F\u200D\p{Extended_Pictographic}]*)\s+/u

/**
 * 맨 앞 이모지를 따로 떼어 간격을 준다 — 이모지 글꼴에서는 뒤의 공백이 좁아져 「✨패치」처럼 붙어 보인다.
 * 이모지는 화면 읽기에서 뺀다(제목이 「버그 수정」으로 읽히도록).
 */
function spaceLeadingEmoji(children: ReactNode): ReactNode[] {
  const parts = Children.toArray(children)
  const first = parts[0]
  const match = typeof first === 'string' ? LEADING_EMOJI.exec(first) : null
  if (!match) return parts
  return [
    <span key="emoji" aria-hidden className="mr-2">
      {match[1]}
    </span>,
    (first as string).slice(match[0].length),
    ...parts.slice(1),
  ]
}

const AREA_TAG = /^\[(.+)\]$/

const components: Components = {
  h1: ({ children }) => (
    <h3 className="mt-10 border-b border-amber-100 pb-2 text-lg font-bold text-amber-900 first:mt-0 dark:border-gray-700 dark:text-amber-100">
      {spaceLeadingEmoji(children)}
    </h3>
  ),
  h2: ({ children }) => (
    <h3 className="mt-10 border-b border-amber-100 pb-2 text-lg font-bold text-amber-900 first:mt-0 dark:border-gray-700 dark:text-amber-100">
      {spaceLeadingEmoji(children)}
    </h3>
  ),
  h3: ({ children }) => {
    const [name, where] = splitLocation(children)
    return (
      <h4 className="mt-7 flex flex-wrap items-baseline gap-x-2 gap-y-1 text-base font-bold text-gray-900 dark:text-gray-100">
        <span>{spaceLeadingEmoji(name)}</span>
        {where.length > 0 && (
          <span className="text-sm font-normal text-amber-700 dark:text-amber-400">— {where}</span>
        )}
      </h4>
    )
  },
  h4: ({ children }) => <h5 className="mt-5 text-sm font-bold text-amber-800 dark:text-amber-300">{children}</h5>,
  p: ({ node, children }) => {
    const first = node?.children[0]
    // 패치 노트는 문장마다 줄을 바꿔 쓴다 → 문단 안 줄바꿈을 살린다(whitespace-pre-line)
    if (first?.type === 'text' && first.value.startsWith('※')) {
      return <p className="mt-3 whitespace-pre-line text-sm leading-6 text-gray-500 dark:text-gray-400">{children}</p>
    }
    if (first?.type === 'element' && first.tagName === 'strong' && textOf(first) === '확인 사항') {
      return (
        <div className="mt-4 whitespace-pre-line rounded-lg border border-amber-300 bg-amber-100/40 px-4 py-3 text-sm leading-6 text-gray-700 dark:border-amber-800 dark:bg-amber-900/20 dark:text-gray-300">
          <span aria-hidden className="mr-1.5">
            ✅
          </span>
          {children}
        </div>
      )
    }
    return (
      <p className="mt-3 whitespace-pre-line leading-7 text-gray-700 dark:text-gray-300">
        {spaceLeadingEmoji(children)}
      </p>
    )
  },
  blockquote: ({ node, children }) => {
    if (node && textOf(node).trim().startsWith('💬')) {
      return (
        <blockquote className="mt-5 rounded-r-lg border-l-4 border-amber-400 bg-amber-50 px-4 py-3 dark:border-amber-600 dark:bg-gray-900/60 [&_strong]:text-amber-700 dark:[&_strong]:text-amber-400 [&>p:first-child]:mt-0">
          {children}
        </blockquote>
      )
    }
    return (
      <blockquote className="mt-4 border-l-4 border-amber-200 pl-4 dark:border-gray-600 [&>p:first-child]:mt-0">
        {children}
      </blockquote>
    )
  },
  ul: ({ children }) => (
    <ul className="mt-3 list-disc space-y-1.5 pl-5 leading-7 text-gray-700 marker:text-amber-400 dark:text-gray-300 dark:marker:text-amber-600">
      {children}
    </ul>
  ),
  ol: ({ children }) => (
    <ol className="mt-3 list-decimal space-y-1.5 pl-5 leading-7 text-gray-700 marker:text-amber-500 dark:text-gray-300">
      {children}
    </ol>
  ),
  strong: ({ children }) => <strong className="font-semibold text-amber-900 dark:text-amber-200">{children}</strong>,
  a: ({ href, children }) => (
    <a href={href} target="_blank" rel="noreferrer" className="text-amber-700 underline underline-offset-2 hover:text-amber-900 dark:text-amber-400">
      {children}
    </a>
  ),
  code: ({ className, children }) => {
    const tag = AREA_TAG.exec(String(children))
    if (!className && tag) {
      return (
        <span className="mr-0.5 inline-block rounded-md bg-amber-100 px-1.5 py-px align-[1px] text-xs font-semibold text-amber-800 dark:bg-amber-900/50 dark:text-amber-300">
          {tag[1]}
        </span>
      )
    }
    return (
      <code className={className ?? 'rounded bg-gray-100 px-1 py-px font-mono text-[0.9em] text-gray-800 dark:bg-gray-700 dark:text-gray-200'}>
        {children}
      </code>
    )
  },
  pre: ({ children }) => (
    <pre className="mt-3 overflow-x-auto rounded-lg border border-amber-100 bg-amber-50/60 px-4 py-3 font-mono text-sm leading-6 text-gray-800 dark:border-gray-700 dark:bg-gray-900 dark:text-gray-200 [&_code]:bg-transparent [&_code]:p-0">
      {children}
    </pre>
  ),
  hr: () => null,
  table: ({ node, children }) => {
    const cards = toHighlightCards(node)
    if (cards) {
      return (
        <div className={`mt-4 grid gap-3 ${CARD_COLUMNS[cards.length] ?? 'sm:grid-cols-3'}`}>
          {cards.map((card) => (
            <div
              key={card.title}
              className="rounded-lg border border-amber-200 bg-amber-50/60 px-4 py-4 text-center dark:border-gray-700 dark:bg-gray-900/40"
            >
              <div className="text-2xl" aria-hidden>
                {card.emoji}
              </div>
              <p className="mt-2 font-semibold text-amber-900 dark:text-amber-100">{card.title}</p>
              <p className="mt-1 text-xs leading-5 text-gray-600 dark:text-gray-400">{card.description}</p>
            </div>
          ))}
        </div>
      )
    }
    return (
      <div className="mt-3 overflow-hidden rounded-lg border border-amber-200 dark:border-gray-700">
        <table className="w-full text-sm">{children}</table>
      </div>
    )
  },
  thead: ({ children }) => (
    <thead className="bg-amber-50 text-left text-amber-800 dark:bg-gray-900 dark:text-amber-300">{children}</thead>
  ),
  tbody: ({ children }) => <tbody className="divide-y divide-amber-100 dark:divide-gray-700">{children}</tbody>,
  th: ({ children }) => <th className="px-3 py-2 font-semibold">{children}</th>,
  td: ({ children }) => <td className="px-3 py-2 text-gray-700 dark:text-gray-300">{children}</td>,
}

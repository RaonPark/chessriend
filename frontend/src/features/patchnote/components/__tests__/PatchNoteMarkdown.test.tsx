import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { PatchNoteInline, PatchNoteMarkdown } from '../PatchNoteMarkdown'

describe('PatchNoteMarkdown', () => {
  it('## 절 제목과 목록을 그린다', () => {
    render(<PatchNoteMarkdown content={'## 🐛 버그 수정\n\n- 고쳤어요.'} />)

    expect(screen.getByRole('heading', { name: '버그 수정' })).toBeInTheDocument()
    expect(screen.getByRole('listitem')).toHaveTextContent('고쳤어요.')
  })

  it('하이라이트 표(머리가 이모지로 시작, 내용 한 줄)는 표가 아니라 카드로 그린다', () => {
    const md = [
      '| 🧩 전술 퍼즐 | 🏷️ 전술 테마 18종 | 📒 풀이 기록 |',
      '|:---:|:---:|:---:|',
      '| 분석한 내 게임에서 저절로 생겨요 | 풀고 나면 어떤 전술이었는지 보여요 | 한 번 결과가 난 퍼즐은 다시 안 나와요 |',
    ].join('\n')

    render(<PatchNoteMarkdown content={md} />)

    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    expect(screen.getByText('전술 퍼즐')).toBeInTheDocument()
    expect(screen.getByText('🏷️')).toBeInTheDocument()
    expect(screen.getByText('한 번 결과가 난 퍼즐은 다시 안 나와요')).toBeInTheDocument()
  })

  it('이모지로 시작하지 않거나 여러 줄인 표는 그대로 표로 그린다', () => {
    const md = ['| 분류 | 테마 |', '|---|---|', '| 결정타 | 체크메이트 |', '| 동시 공격 | 포크 |'].join('\n')

    render(<PatchNoteMarkdown content={md} />)

    expect(screen.getByRole('table')).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: '포크' })).toBeInTheDocument()
  })

  it('개발자 코멘트 인용은 줄바꿈을 살린 상자로 그린다', () => {
    const md = '> 💬 **개발자 코멘트**\n> 오프닝 이름이 너무 길다.\n> 게임별로 복기할 수 있어요.'

    render(<PatchNoteMarkdown content={md} />)

    const quote = screen.getByText('개발자 코멘트').closest('blockquote')
    expect(quote).toHaveClass('bg-board-light/35')
    expect(quote).toHaveTextContent('오프닝 이름이 너무 길다.')
    // 줄마다 줄을 바꿔 보이도록 줄바꿈을 살린다
    expect(quote?.querySelector('p')).toHaveClass('whitespace-pre-line')
    expect(quote?.querySelector('p')?.textContent).toContain('길다.\n게임별로')
  })

  it('개발자 코멘트가 아닌 인용은 보통 인용으로 그린다', () => {
    render(<PatchNoteMarkdown content={'> ✏️ 2026.12.13 수정 — 표를 고쳤어요.'} />)

    expect(screen.getByText(/표를 고쳤어요/).closest('blockquote')).not.toHaveClass('bg-board-light/35')
  })

  it('`[분석]` 은 코드가 아니라 영역 태그로 그린다', () => {
    const { container } = render(<PatchNoteMarkdown content={'- `[분석]` 탁월수(`!!`) 판정을 바꿨어요.'} />)

    expect(screen.getByText('분석').tagName).toBe('SPAN')
    expect(container.querySelector('code')).toHaveTextContent('!!')
  })

  it('※ 로 시작하는 문단은 작은 글씨로 그린다', () => {
    render(<PatchNoteMarkdown content={'※ 기본형만 있는 오프닝은 펼칠 바리에이션이 없어요.'} />)

    expect(screen.getByText(/기본형만 있는 오프닝/)).toHaveClass('text-sm')
  })

  it('**확인 사항** 으로 시작하는 문단은 상자로 그린다', () => {
    render(<PatchNoteMarkdown content={'**확인 사항**: 이미 가져온 게임도 새 이름으로 바뀌어요.'} />)

    const box = screen.getByText('확인 사항').parentElement
    expect(box?.tagName).toBe('DIV')
    expect(box).toHaveClass('rounded-lg')
    expect(box).toHaveTextContent('이미 가져온 게임도 새 이름으로 바뀌어요.')
  })

  it('### 제목의 — 뒤(위치)는 따로 흐린 글씨로 그린다', () => {
    render(<PatchNoteMarkdown content={'### 🧩 전술 퍼즐 — 상단 메뉴 **퍼즐**'} />)

    const heading = screen.getByRole('heading', { level: 4 })
    expect(heading.firstElementChild).toHaveTextContent('전술 퍼즐')
    expect(heading.firstElementChild).not.toHaveTextContent('상단 메뉴')
    expect(screen.getByText('퍼즐').closest('span.text-stone-500')).toHaveTextContent('— 상단 메뉴 퍼즐')
  })

  it('### 제목에 — 가 없으면 이름만 그린다', () => {
    render(<PatchNoteMarkdown content={'### 🏷️ 전술 테마 18종'} />)

    expect(screen.getByRole('heading', { level: 4 }).children).toHaveLength(1)
  })

  it('문단 안 줄바꿈은 그대로 줄을 바꾼다 — 패치 노트는 문장마다 줄을 바꿔 쓴다', () => {
    render(<PatchNoteMarkdown content={'첫 문장이에요.\n둘째 문장이에요.'} />)

    const paragraph = screen.getByText(/첫 문장이에요/)
    expect(paragraph).toHaveClass('whitespace-pre-line')
    expect(paragraph.textContent).toBe('첫 문장이에요.\n둘째 문장이에요.')
  })

  it('제목 맨 앞 이모지는 따로 떼어 간격을 주고 화면 읽기에서 뺀다 (⚖️ 같은 변형 선택자 포함)', () => {
    render(<PatchNoteMarkdown content={'## ⚖️ 주요 변경 사항'} />)

    const heading = screen.getByRole('heading', { name: '주요 변경 사항' })
    const emoji = heading.querySelector('span[aria-hidden]')
    expect(emoji).toHaveTextContent('⚖️')
    expect(emoji).toHaveClass('mr-2')
  })

  it('이모지로 시작하지 않는 제목은 그대로 둔다', () => {
    render(<PatchNoteMarkdown content={'## 2026년 정리'} />)

    expect(screen.getByRole('heading', { name: '2026년 정리' }).querySelector('span')).toBeNull()
  })

  it('--- 구분선은 그리지 않는다', () => {
    const { container } = render(<PatchNoteMarkdown content={'앞\n\n---\n\n뒤'} />)

    expect(container.querySelector('hr')).not.toBeInTheDocument()
  })
})

describe('PatchNoteInline', () => {
  it('문단 없이 인라인 코드만 살린다', () => {
    const { container } = render(<PatchNoteInline text={'탁월수(`!!`) 판정을 바꿨어요.'} />)

    expect(container.querySelector('p')).not.toBeInTheDocument()
    expect(container.querySelector('code')).toHaveTextContent('!!')
    expect(container).toHaveTextContent('탁월수(!!) 판정을 바꿨어요.')
  })
})

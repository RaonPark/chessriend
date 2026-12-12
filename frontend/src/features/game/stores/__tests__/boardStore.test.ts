import { describe, it, expect, beforeEach } from 'vitest'
import { useBoardStore, selectCurrentArrows, selectHasUnsavedVariationMoves, selectIsCurrentInteresting, selectCanMarkInteresting } from '../boardStore'
import type { AnnotationResponse, GameAnalysis, MoveResponse, VariationResponse } from '../../types/game'

const SAMPLE_MOVES: MoveResponse[] = [
  { number: 1, color: 'WHITE', san: 'e4' },
  { number: 1, color: 'BLACK', san: 'e5' },
  { number: 2, color: 'WHITE', san: 'Nf3' },
  { number: 2, color: 'BLACK', san: 'Nc6' },
  { number: 3, color: 'WHITE', san: 'Bb5' },
]

const SAMPLE_ANNOTATIONS: AnnotationResponse = {
  moveComments: { '0': '좋은 오프닝 수', '2': 'Nc6 대신 d6도 가능' },
  variations: [
    { startMoveIndex: 1, moves: ['Bc4', 'd6'], comment: 'Italian style', moveComments: { '0': 'Bc4 메모' } },
  ],
}

function getState() {
  return useBoardStore.getState()
}

const DUMMY_ANALYSIS: GameAnalysis = {
  evaluations: [],
  depth: 16,
  analyzedAt: new Date().toISOString(),
}

describe('boardStore — Annotation', () => {
  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES)
    getState().setAnalysis(DUMMY_ANALYSIS)
  })

  describe('loadAnnotations', () => {
    it('메모와 변형선을 로드한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)

      expect(getState().moveComments).toEqual({ '0': '좋은 오프닝 수', '2': 'Nc6 대신 d6도 가능' })
      expect(getState().savedVariations).toHaveLength(1)
      expect(getState().savedVariations[0].comment).toBe('Italian style')
      expect(getState().savedVariations[0].moveComments).toEqual({ '0': 'Bc4 메모' })
      expect(getState().annotationsDirty).toBe(false)
    })
  })

  describe('loadMoves', () => {
    it('annotation 상태를 초기화한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      expect(Object.keys(getState().moveComments).length).toBeGreaterThan(0)

      getState().loadMoves(SAMPLE_MOVES)

      expect(getState().moveComments).toEqual({})
      expect(getState().savedVariations).toEqual([])
      expect(getState().annotationsDirty).toBe(false)
      expect(getState().activeVariationIndex).toBe(-1)
    })
  })

  describe('setMoveComment', () => {
    it('수에 메모를 추가한다', () => {
      getState().setMoveComment(0, '킹 폰 오프닝')

      expect(getState().moveComments['0']).toBe('킹 폰 오프닝')
      expect(getState().annotationsDirty).toBe(true)
    })

    it('빈 문자열로 메모를 삭제한다', () => {
      getState().setMoveComment(0, '메모')
      getState().setMoveComment(0, '')

      expect(getState().moveComments['0']).toBeUndefined()
    })

    it('공백만 있는 문자열로도 메모를 삭제한다', () => {
      getState().setMoveComment(0, '메모')
      getState().setMoveComment(0, '   ')

      expect(getState().moveComments['0']).toBeUndefined()
    })
  })

  describe('saveCurrentVariation', () => {
    it('변형선 모드가 아닐 때 저장하지 않는다', () => {
      getState().saveCurrentVariation()
      expect(getState().savedVariations).toHaveLength(0)
    })

    it('현재 분석 중인 변형선을 저장한다', () => {
      getState().goToMove(0)
      getState().makeMove('d7', 'd6', undefined)

      expect(getState().isInVariation).toBe(true)

      getState().saveCurrentVariation('Philidor')

      expect(getState().savedVariations).toHaveLength(1)
      expect(getState().savedVariations[0].startMoveIndex).toBe(0)
      expect(getState().savedVariations[0].moves).toEqual(['d6'])
      expect(getState().savedVariations[0].comment).toBe('Philidor')
      expect(getState().savedVariations[0].moveComments).toEqual({})
      expect(getState().annotationsDirty).toBe(true)
    })

    it('저장 후에는 방금 저장한 변형선 안에 있게 된다 (중복 저장 방지)', () => {
      getState().goToMove(0)
      getState().makeMove('d7', 'd6', undefined)

      getState().saveCurrentVariation()
      expect(getState().activeVariationIndex).toBe(0)

      // 이미 저장된 변형선이므로 다시 저장해도 늘어나지 않음
      getState().saveCurrentVariation()
      expect(getState().savedVariations).toHaveLength(1)
    })
  })

  describe('deleteSavedVariation', () => {
    it('저장된 변형선을 삭제한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      expect(getState().savedVariations).toHaveLength(1)

      getState().deleteSavedVariation(0)

      expect(getState().savedVariations).toHaveLength(0)
      expect(getState().annotationsDirty).toBe(true)
    })
  })

  describe('enterSavedVariation', () => {
    it('저장된 변형선에 진입하고 activeVariationIndex를 설정한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      const variation = getState().savedVariations[0]

      getState().enterSavedVariation(variation, 0)

      expect(getState().isInVariation).toBe(true)
      expect(getState().variationStartIndex).toBe(1)
      expect(getState().variationMoves).toEqual(['Bc4', 'd6'])
      expect(getState().variationFens).toHaveLength(3)
      expect(getState().activeVariationIndex).toBe(0)
    })

    it('진입하면 분기 포지션이 아니라 변형선의 첫 수로 바로 간다 (메모·화살표가 한 번에 보이도록)', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      getState().enterSavedVariation(getState().savedVariations[0], 0)

      expect(getState().variationIndex).toBe(0)
      expect(getState().currentFen).toBe(getState().variationFens[1])
    })

    it('특정 수를 지정하면 그 수로 바로 간다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      getState().enterSavedVariation(getState().savedVariations[0], 0, 1)

      expect(getState().variationIndex).toBe(1)
      expect(getState().currentFen).toBe(getState().variationFens[2])
    })

    it('범위를 벗어난 수 인덱스는 마지막 수로 보정한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      getState().enterSavedVariation(getState().savedVariations[0], 0, 99)

      expect(getState().variationIndex).toBe(1)
    })

    it('유효하지 않은 수가 있으면 유효한 부분까지만 로드한다', () => {
      const badVariation: VariationResponse = {
        startMoveIndex: 0,
        moves: ['d5', 'INVALID_MOVE', 'Nc3'],
        comment: '',
        moveComments: {},
      }

      getState().enterSavedVariation(badVariation, 0)

      expect(getState().isInVariation).toBe(true)
      expect(getState().variationMoves).toEqual(['d5'])
      expect(getState().variationFens).toHaveLength(2)
    })

    it('모든 수가 유효하지 않으면 진입하지 않는다', () => {
      const badVariation: VariationResponse = {
        startMoveIndex: 0,
        moves: ['INVALID'],
        comment: '',
        moveComments: {},
      }

      getState().enterSavedVariation(badVariation, 0)

      expect(getState().isInVariation).toBe(false)
    })
  })

  describe('exitVariation', () => {
    it('activeVariationIndex를 초기화한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      getState().enterSavedVariation(getState().savedVariations[0], 0)
      expect(getState().activeVariationIndex).toBe(0)

      getState().exitVariation()

      expect(getState().activeVariationIndex).toBe(-1)
      expect(getState().isInVariation).toBe(false)
    })
  })

  describe('setVariationMoveComment', () => {
    it('저장된 변형선 수에 메모를 추가한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      getState().enterSavedVariation(getState().savedVariations[0], 0)

      getState().setVariationMoveComment(1, 'd6 방어적 수')

      expect(getState().savedVariations[0].moveComments['1']).toBe('d6 방어적 수')
      expect(getState().annotationsDirty).toBe(true)
    })

    it('빈 문자열로 변형선 수 메모를 삭제한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      getState().enterSavedVariation(getState().savedVariations[0], 0)
      expect(getState().savedVariations[0].moveComments['0']).toBe('Bc4 메모')

      getState().setVariationMoveComment(0, '')

      expect(getState().savedVariations[0].moveComments['0']).toBeUndefined()
    })

    it('저장된 변형선에 진입하지 않은 상태에서는 동작하지 않는다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      // activeVariationIndex = -1 (진입하지 않음)

      getState().setVariationMoveComment(0, '메모')

      expect(getState().savedVariations[0].moveComments['0']).toBe('Bc4 메모') // 변경 없음
    })
  })

  describe('getAnnotationsSnapshot', () => {
    it('현재 상태의 스냅샷을 반환한다', () => {
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)
      getState().setMoveComment(4, '추가 메모')

      const snapshot = getState().getAnnotationsSnapshot()

      expect(snapshot.moveComments).toEqual({
        '0': '좋은 오프닝 수',
        '2': 'Nc6 대신 d6도 가능',
        '4': '추가 메모',
      })
      expect(snapshot.variations).toHaveLength(1)
      expect(snapshot.variations[0].moveComments).toEqual({ '0': 'Bc4 메모' })
    })

    it('원본 상태와 독립적인 복사본을 반환한다', () => {
      getState().setMoveComment(0, '원본')
      const snapshot = getState().getAnnotationsSnapshot()

      getState().setMoveComment(0, '수정됨')

      expect(snapshot.moveComments['0']).toBe('원본')
      expect(getState().moveComments['0']).toBe('수정됨')
    })
  })

  describe('markAnnotationsClean', () => {
    it('dirty 플래그를 false로 설정한다', () => {
      getState().setMoveComment(0, '메모')
      expect(getState().annotationsDirty).toBe(true)

      getState().markAnnotationsClean()
      expect(getState().annotationsDirty).toBe(false)
    })
  })

  describe('analysis (Blunder/Mistake/Inaccuracy)', () => {
    const sampleAnalysis: GameAnalysis = {
      evaluations: [
        { moveIndex: 0, evalBefore: { cp: 20, mate: null }, evalAfter: { cp: 15, mate: null }, cpLoss: 5, classification: null },
        { moveIndex: 1, evalBefore: { cp: 15, mate: null }, evalAfter: { cp: 50, mate: null }, cpLoss: 35, classification: null },
        { moveIndex: 2, evalBefore: { cp: 50, mate: null }, evalAfter: { cp: -100, mate: null }, cpLoss: 150, classification: 'mistake' },
        { moveIndex: 3, evalBefore: { cp: -100, mate: null }, evalAfter: { cp: 200, mate: null }, cpLoss: 300, classification: 'blunder' },
      ],
      depth: 16,
      analyzedAt: '2026-04-17T00:00:00.000Z',
    }

    it('setAnalysis가 analysis와 classificationByMove를 설정한다', () => {
      getState().markAnnotationsClean()
      getState().setAnalysis(sampleAnalysis)

      expect(getState().analysis).toBe(sampleAnalysis)
      expect(getState().classificationByMove[2]).toBe('mistake')
      expect(getState().classificationByMove[3]).toBe('blunder')
      expect(getState().classificationByMove[0]).toBeUndefined()
      // 분석 저장은 자동 POST 경로로 분리됨 — annotationsDirty를 흔들지 않는다.
      expect(getState().annotationsDirty).toBe(false)
    })

    it('clearAnalysis가 analysis를 초기화한다', () => {
      getState().setAnalysis(sampleAnalysis)
      getState().markAnnotationsClean()
      getState().clearAnalysis()

      expect(getState().analysis).toBeNull()
      expect(getState().classificationByMove).toEqual({})
      expect(getState().annotationsDirty).toBe(false)
    })

    it('setAnalysis는 기존 annotationsDirty 값을 변경하지 않는다', () => {
      // dirty=true 상태에서 setAnalysis 호출 → 그대로 true
      getState().setMoveComment(0, '메모')
      expect(getState().annotationsDirty).toBe(true)
      getState().setAnalysis(sampleAnalysis)
      expect(getState().annotationsDirty).toBe(true)

      // dirty=false 상태에서 setAnalysis 호출 → 그대로 false
      getState().markAnnotationsClean()
      expect(getState().annotationsDirty).toBe(false)
      getState().setAnalysis(sampleAnalysis)
      expect(getState().annotationsDirty).toBe(false)
    })

    it('loadAnnotations가 저장된 analysis를 복원한다', () => {
      const annotationsWithAnalysis: AnnotationResponse = {
        ...SAMPLE_ANNOTATIONS,
        analysis: sampleAnalysis,
      }

      getState().loadAnnotations(annotationsWithAnalysis)

      expect(getState().analysis).toEqual(sampleAnalysis)
      expect(getState().classificationByMove[2]).toBe('mistake')
      expect(getState().classificationByMove[3]).toBe('blunder')
      expect(getState().annotationsDirty).toBe(false)
    })

    it('loadAnnotations에 analysis가 없으면 null로 설정한다', () => {
      getState().setAnalysis(sampleAnalysis)
      getState().loadAnnotations(SAMPLE_ANNOTATIONS)

      expect(getState().analysis).toBeNull()
      expect(getState().classificationByMove).toEqual({})
    })

    it('getAnnotationsSnapshot에는 analysis가 포함되지 않는다', () => {
      // 분석은 자동 POST 경로로 분리됨 — annotations 저장 payload에서 제외.
      getState().setAnalysis(sampleAnalysis)
      const snapshot = getState().getAnnotationsSnapshot()

      expect(snapshot).not.toHaveProperty('analysis')
    })

    it('loadMoves가 analysis를 초기화한다', () => {
      getState().setAnalysis(sampleAnalysis)
      getState().loadMoves(SAMPLE_MOVES)

      expect(getState().analysis).toBeNull()
      expect(getState().classificationByMove).toEqual({})
    })
  })

  describe('다중 변형선', () => {
    it('같은 분기점에서 여러 변형선을 저장할 수 있다', () => {
      // 첫 번째 변형선 저장
      getState().goToMove(0)
      getState().makeMove('d7', 'd6', undefined)
      getState().saveCurrentVariation('Philidor')
      getState().exitVariation()

      // 두 번째 변형선 저장
      getState().goToMove(0)
      getState().makeMove('d7', 'd5', undefined)
      getState().saveCurrentVariation('Scandinavian')

      expect(getState().savedVariations).toHaveLength(2)
      expect(getState().savedVariations[0].comment).toBe('Philidor')
      expect(getState().savedVariations[1].comment).toBe('Scandinavian')
      expect(getState().savedVariations[0].startMoveIndex).toBe(0)
      expect(getState().savedVariations[1].startMoveIndex).toBe(0)
    })
  })
})

describe('boardStore — 화살표', () => {
  const E2E4 = { startSquare: 'e2', endSquare: 'e4', color: '#ffaa00' }
  const G1F3 = { startSquare: 'g1', endSquare: 'f3', color: '#4caf50' }

  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES)
    getState().setAnalysis(DUMMY_ANALYSIS)
  })

  it('분석 전에는 화살표를 그릴 수 없다', () => {
    getState().clearAnalysis()
    getState().toggleArrow(E2E4)
    expect(selectCurrentArrows(getState())).toEqual([])
    expect(getState().annotationsDirty).toBe(false)
  })

  it('메인라인 포지션별로 저장되고 dirty가 된다', () => {
    getState().goToMove(1)
    getState().toggleArrow(G1F3)

    expect(getState().moveArrows).toEqual({ '1': [G1F3] })
    expect(selectCurrentArrows(getState())).toEqual([G1F3])
    expect(getState().annotationsDirty).toBe(true)

    getState().goToMove(2)
    expect(selectCurrentArrows(getState())).toEqual([])
  })

  it('시작 포지션(-1)에도 그릴 수 있다', () => {
    getState().toggleArrow(E2E4)
    expect(getState().moveArrows).toEqual({ '-1': [E2E4] })
  })

  it('같은 화살표를 같은 색으로 다시 그리면 지워지고, 다른 색이면 색이 바뀐다', () => {
    getState().toggleArrow(E2E4)
    getState().toggleArrow({ ...E2E4, color: '#f44336' })
    expect(getState().moveArrows['-1']).toEqual([{ ...E2E4, color: '#f44336' }])

    getState().toggleArrow({ ...E2E4, color: '#f44336' })
    expect(getState().moveArrows).toEqual({})
  })

  it('clearCurrentArrows는 현재 포지션 화살표만 지운다', () => {
    getState().toggleArrow(E2E4)
    getState().goToMove(1)
    getState().toggleArrow(G1F3)

    getState().clearCurrentArrows()

    expect(getState().moveArrows).toEqual({ '-1': [E2E4] })
  })

  it('저장된 변형선 안에서는 그 변형선의 moveArrows에 저장', () => {
    getState().loadAnnotations({ ...SAMPLE_ANNOTATIONS, analysis: DUMMY_ANALYSIS })
    getState().enterSavedVariation(SAMPLE_ANNOTATIONS.variations[0], 0)
    getState().goToVariationMove(0)
    getState().toggleArrow(G1F3)

    expect(getState().savedVariations[0].moveArrows).toEqual({ '0': [G1F3] })
    expect(getState().moveArrows).toEqual({})
    expect(getState().annotationsDirty).toBe(true)
  })

  it('저장 전 변형선의 화살표는 변형선 저장 시 함께 저장된다', () => {
    getState().makeMove('d2', 'd4') // 시작 포지션에서 분기 (기보 1.e4와 다른 수)
    getState().toggleArrow(G1F3)
    expect(selectCurrentArrows(getState())).toEqual([G1F3])

    getState().saveCurrentVariation()

    expect(getState().savedVariations[0].moveArrows).toEqual({ '0': [G1F3] })
  })

  it('변형선을 나가면 저장 전 화살표는 버려진다', () => {
    getState().makeMove('d2', 'd4')
    getState().toggleArrow(G1F3)
    getState().exitVariation()
    getState().makeMove('c2', 'c4')

    expect(selectCurrentArrows(getState())).toEqual([])
  })

  it('loadAnnotations / getAnnotationsSnapshot에 moveArrows 포함', () => {
    getState().loadAnnotations({ ...SAMPLE_ANNOTATIONS, moveArrows: { '0': [E2E4] } })
    expect(getState().moveArrows).toEqual({ '0': [E2E4] })
    expect(getState().getAnnotationsSnapshot().moveArrows).toEqual({ '0': [E2E4] })
  })
})

describe('boardStore — 저장된 변형선 이어가기', () => {
  // 1.e4 e5 이후(startMoveIndex 1) 분기: 2.Bc4 d6
  const VARIATION = { startMoveIndex: 1, moves: ['Bc4', 'd6'], comment: '', moveComments: { '0': 'Bc4 메모' } }

  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES)
    getState().loadAnnotations({ moveComments: {}, variations: [VARIATION], analysis: DUMMY_ANALYSIS })
    getState().enterSavedVariation(getState().savedVariations[0], 0)
  })

  it('저장된 변형선 안에서 수정이 없으면 미저장 수가 없다', () => {
    getState().goToVariationMove(1)
    expect(selectHasUnsavedVariationMoves(getState())).toBe(false)
  })

  it('끝에서 이어서 두면 같은 변형선에 머물고 미저장 수가 생긴다', () => {
    getState().goToVariationMove(1)
    getState().makeMove('g1', 'f3')

    expect(getState().activeVariationIndex).toBe(0)
    expect(getState().variationMoves).toEqual(['Bc4', 'd6', 'Nf3'])
    expect(selectHasUnsavedVariationMoves(getState())).toBe(true)
  })

  it('저장하면 기존 변형선이 이어진 수로 갱신되고 메모는 유지된다', () => {
    getState().goToVariationMove(1)
    getState().makeMove('g1', 'f3')
    getState().saveCurrentVariation()

    expect(getState().savedVariations).toHaveLength(1)
    expect(getState().savedVariations[0].moves).toEqual(['Bc4', 'd6', 'Nf3'])
    expect(getState().savedVariations[0].moveComments).toEqual({ '0': 'Bc4 메모' })
    expect(getState().annotationsDirty).toBe(true)
    expect(selectHasUnsavedVariationMoves(getState())).toBe(false)
  })

  it('중간에서 다른 수를 두면 원본은 그대로 두고 새 변형선(미저장)으로 분기한다', () => {
    getState().goToVariationMove(0) // 2.Bc4 이후
    getState().makeMove('g8', 'f6') // d6 대신 Nf6

    expect(getState().activeVariationIndex).toBe(-1)
    expect(getState().variationMoves).toEqual(['Bc4', 'Nf6'])
    expect(getState().savedVariations[0].moves).toEqual(['Bc4', 'd6'])

    getState().saveCurrentVariation()
    expect(getState().savedVariations).toHaveLength(2)
    expect(getState().savedVariations[1].moves).toEqual(['Bc4', 'Nf6'])
  })

  it('다음 수와 같은 수를 두면 새로 만들지 않고 한 수 앞으로 이동한다', () => {
    getState().goToVariationMove(0)
    getState().makeMove('d7', 'd6')

    expect(getState().variationIndex).toBe(1)
    expect(getState().variationMoves).toEqual(['Bc4', 'd6'])
    expect(getState().activeVariationIndex).toBe(0)
    expect(selectHasUnsavedVariationMoves(getState())).toBe(false)
  })

  it('저장 안 한 이어진 수에 남은 메모·화살표는 서버 스냅샷에서 제외된다', () => {
    getState().goToVariationMove(1)
    getState().makeMove('g1', 'f3') // index 2 (미저장)
    getState().setVariationMoveComment(2, '미저장 수 메모')
    getState().toggleArrow({ startSquare: 'e8', endSquare: 'g8', color: '#ffaa00' })

    const snapshot = getState().getAnnotationsSnapshot()
    expect(snapshot.variations[0].moveComments).toEqual({ '0': 'Bc4 메모' })
    expect(snapshot.variations[0].moveArrows ?? {}).toEqual({})
  })
})

describe('boardStore — deleteCurrentVariation', () => {
  const VARIATION = { startMoveIndex: 1, moves: ['Bc4', 'd6'], comment: '', moveComments: {} }
  const OTHER = { startMoveIndex: 0, moves: ['d5'], comment: '', moveComments: {} }

  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES)
    getState().loadAnnotations({ moveComments: {}, variations: [OTHER, VARIATION], analysis: DUMMY_ANALYSIS })
  })

  it('저장된 변형선 안에서 호출하면 그 변형선을 삭제하고 분기 지점(메인라인)으로 돌아간다', () => {
    getState().enterSavedVariation(getState().savedVariations[1], 1)
    getState().goToVariationMove(1)

    getState().deleteCurrentVariation()

    expect(getState().savedVariations).toEqual([OTHER])
    expect(getState().isInVariation).toBe(false)
    expect(getState().currentIndex).toBe(1)
    expect(getState().annotationsDirty).toBe(true)
  })

  it('저장 전 변형선이면 저장된 변형선은 건드리지 않고 버린다', () => {
    getState().goToMove(1)
    getState().makeMove('f1', 'c4')

    getState().deleteCurrentVariation()

    expect(getState().savedVariations).toHaveLength(2)
    expect(getState().isInVariation).toBe(false)
    expect(getState().annotationsDirty).toBe(false)
  })
})

describe('boardStore — 기보와 같은 수', () => {
  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES) // 1.e4 e5 2.Nf3 Nc6 3.Bb5
    getState().setAnalysis(DUMMY_ANALYSIS)
  })

  it('메인라인에서 다음 기보 수와 같은 수를 두면 변형선을 만들지 않고 한 수 앞으로 간다', () => {
    getState().goToMove(0) // 1.e4 이후
    const ok = getState().makeMove('e7', 'e5')

    expect(ok).toBe(true)
    expect(getState().isInVariation).toBe(false)
    expect(getState().currentIndex).toBe(1)
    expect(getState().currentFen).toBe(getState().mainlineFens[2])
  })

  it('시작 포지션에서 첫 기보 수(1.e4)를 둬도 메인라인으로 간다', () => {
    getState().makeMove('e2', 'e4')
    expect(getState().isInVariation).toBe(false)
    expect(getState().currentIndex).toBe(0)
  })

  it('분석 전이어도 기보와 같은 수는 그대로 진행된다 (단순 이동이므로)', () => {
    getState().clearAnalysis()
    getState().goToMove(1)
    expect(getState().makeMove('g1', 'f3')).toBe(true)
    expect(getState().currentIndex).toBe(2)
  })

  it('기보와 다른 수는 기존처럼 변형선을 만든다', () => {
    getState().goToMove(0)
    getState().makeMove('d7', 'd5')
    expect(getState().isInVariation).toBe(true)
  })
})

describe('boardStore — 둘 수 없는 수', () => {
  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES)
  })

  // chess.js는 불법 수에 예외를 던진다. 예외가 보드 드롭 처리까지 올라가면 드래그 상태가 안 풀려 기물이 반투명으로 남는다
  it.each([
    ['제자리에 내려놓기', 'e2', 'e2'],
    ['갈 수 없는 칸', 'e2', 'e5'],
    ['빈 칸에서 시작', 'e4', 'e5'],
  ])('%s → 예외 없이 false, 포지션 그대로', (_, from, to) => {
    const before = getState().currentFen

    expect(() => getState().makeMove(from, to)).not.toThrow()
    expect(getState().makeMove(from, to)).toBe(false)
    expect(getState().currentFen).toBe(before)
    expect(getState().isInVariation).toBe(false)
  })
})

describe('boardStore — 흥미로운 수(!?)', () => {
  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES)
    getState().loadAnnotations(SAMPLE_ANNOTATIONS) // analysis를 응답 값(없음)으로 덮으므로 setAnalysis보다 먼저
    getState().setAnalysis(DUMMY_ANALYSIS)
  })

  it('메인라인 현재 수를 표시했다가 다시 누르면 해제한다', () => {
    getState().goToMove(2)
    getState().toggleInterestingMove()
    expect(getState().interestingMoves).toEqual([2])
    expect(selectIsCurrentInteresting(getState())).toBe(true)
    expect(getState().annotationsDirty).toBe(true)

    getState().toggleInterestingMove()
    expect(getState().interestingMoves).toEqual([])
    expect(selectIsCurrentInteresting(getState())).toBe(false)
  })

  it('시작 포지션(-1)이나 분석 전에는 표시할 수 없다', () => {
    getState().goToStart()
    expect(selectCanMarkInteresting(getState())).toBe(false)
    getState().toggleInterestingMove()
    expect(getState().interestingMoves).toEqual([])

    getState().goToMove(0)
    getState().clearAnalysis()
    expect(selectCanMarkInteresting(getState())).toBe(false)
    getState().toggleInterestingMove()
    expect(getState().interestingMoves).toEqual([])
  })

  it('저장된 변형선의 수에 표시하면 그 변형선에 기록된다 (메인라인과 분리)', () => {
    const variation = getState().savedVariations[0]
    getState().enterSavedVariation(variation, 0, 1)
    getState().toggleInterestingMove()

    expect(getState().savedVariations[0].interestingMoves).toEqual([1])
    expect(getState().interestingMoves).toEqual([])
    expect(selectIsCurrentInteresting(getState())).toBe(true)
  })

  it('저장 전 변형선에 표시하면 변형선을 먼저 저장하고 기록한다', () => {
    getState().goToMove(1) // 1...e5 이후
    getState().makeMove('f1', 'c4') // 2.Bc4
    getState().makeMove('g8', 'f6') // 2...Nf6
    getState().toggleInterestingMove()

    const saved = getState().savedVariations
    expect(saved).toHaveLength(2)
    expect(saved[1].moves).toEqual(['Bc4', 'Nf6'])
    expect(saved[1].interestingMoves).toEqual([1])
    expect(selectHasUnsavedVariationMoves(getState())).toBe(false)
  })

  it('불러오기와 스냅샷에 포함되고, 저장 안 된 변형선 수의 표시는 보내지 않는다', () => {
    getState().loadAnnotations({
      ...SAMPLE_ANNOTATIONS,
      interestingMoves: [4],
      variations: [{ ...SAMPLE_ANNOTATIONS.variations[0], interestingMoves: [0, 5] }],
    })
    expect(getState().interestingMoves).toEqual([4])

    const snapshot = getState().getAnnotationsSnapshot()
    expect(snapshot.interestingMoves).toEqual([4])
    expect(snapshot.variations[0].interestingMoves).toEqual([0]) // 5는 변형선 길이(2) 밖
  })

  it('새 기보를 불러오면 초기화된다', () => {
    getState().goToMove(0)
    getState().toggleInterestingMove()
    getState().loadMoves(SAMPLE_MOVES)
    expect(getState().interestingMoves).toEqual([])
  })
})

describe('boardStore — openLine (퍼즐 → 경기 보러 가기)', () => {
  beforeEach(() => {
    getState().loadMoves(SAMPLE_MOVES)
    getState().loadAnnotations(SAMPLE_ANNOTATIONS) // 1...e5 뒤 Bc4 d6 저장된 변형선
  })

  it('저장된 변형선이 없으면 저장 전 변형선으로 넣고, 보드는 갈라진 장면을 보여 준다', () => {
    getState().openLine(1, ['f1c4', 'g8f6'])

    const s = getState()
    expect(s.isInVariation).toBe(true)
    expect(s.activeVariationIndex).toBe(-1)
    expect(s.variationStartIndex).toBe(1)
    expect(s.variationMoves).toEqual(['Bc4', 'Nf6'])
    expect(s.variationIndex).toBe(-1)
    expect(s.currentIndex).toBe(1)
    expect(s.currentFen).toBe(s.mainlineFens[2])
    expect(selectHasUnsavedVariationMoves(s)).toBe(true)
  })

  it('넣은 변형선은 saveCurrentVariation 한 번으로 저장 목록에 들어간다', () => {
    getState().openLine(1, ['f1c4', 'g8f6'])
    getState().saveCurrentVariation()

    const s = getState()
    expect(s.savedVariations).toHaveLength(2)
    expect(s.savedVariations[1]).toMatchObject({ startMoveIndex: 1, moves: ['Bc4', 'Nf6'] })
    expect(s.activeVariationIndex).toBe(1)
    expect(s.annotationsDirty).toBe(true)
  })

  it('같은 자리에서 이 수순으로 시작하는 저장된 변형선이 있으면 그 변형선을 연다', () => {
    getState().openLine(1, ['f1c4'])

    const s = getState()
    expect(s.activeVariationIndex).toBe(0)
    expect(s.variationMoves).toEqual(['Bc4', 'd6'])
    expect(s.variationIndex).toBe(-1)
    expect(s.currentFen).toBe(s.mainlineFens[2])
    expect(s.savedVariations).toHaveLength(1)
  })

  it('실전 수순과 같으면 변형선 없이 그 장면만 보여 준다', () => {
    getState().openLine(1, ['g1f3', 'b8c6'])

    const s = getState()
    expect(s.isInVariation).toBe(false)
    expect(s.currentIndex).toBe(1)
  })

  it('첫 수부터 둘 수 없으면 변형선 없이 그 장면만', () => {
    getState().openLine(1, ['a1a5'])

    expect(getState().isInVariation).toBe(false)
    expect(getState().currentIndex).toBe(1)
  })

  it('게임에 없는 수 번호면 아무것도 넣지 않는다', () => {
    getState().openLine(10, ['f1c4'])

    expect(getState().isInVariation).toBe(false)
  })

  it('둘 수 없는 수가 중간에 있으면 그 앞까지만 넣는다', () => {
    getState().openLine(1, ['f1c4', 'g8f6', 'a1a8'])

    expect(getState().variationMoves).toEqual(['Bc4', 'Nf6'])
  })
})

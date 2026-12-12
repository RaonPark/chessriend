# patchnote — 앱 안 패치 노트

상단 메뉴 **패치 노트**(`/patch-notes`)가 보여 주는 글을 내려 준다. `game`과 코드를 주고받지 않는 최상위 컨텍스트이고, **DB를 쓰지 않는다.** 글의 정본은 저장소의 `docs/patch-notes/YYYY-MM-DD_*.md`다.

```
patchnote/
├── domain/
│   ├── PatchVersion.kt        # 큰.중간.작은 버전 — 숫자로 비교(1.10.0 > 1.9.0), 모양으로 종류(PatchType) 결정
│   └── PatchNote.kt           # 버전·날짜·제목·한 줄 예고·본문
├── port/
│   ├── in/GetPatchNotesUseCase.kt   # getAll(최신부터) · get(version)
│   └── out/PatchNoteSource.kt       # findAll — 글을 어디서 읽는지 감춘다
├── application/PatchNoteService.kt  # 정렬, 없는 버전이면 PatchNoteNotFoundException
└── adapter/
    ├── in/web/                # PatchNoteController + PatchNoteResponse.kt
    └── out/markdown/
        ├── ClasspathPatchNoteSource.kt   # classpath*:patch-notes/*.md 를 처음 조회할 때 한 번 읽어 둔다
        └── PatchNoteMarkdown.kt          # front matter 파싱, 버전 중복 검사
```

## 글이 서버에 들어오는 길

1. `docs/patch-notes/2026-12-12_brilliant-missed.md`처럼 날짜로 시작하는 글을 쓴다. `TEMPLATE.md`·`EXAMPLES.md`·`GLOSSARY.md`는 날짜로 시작하지 않아 빠진다
2. `processResources`가 그 글들을 `patch-notes/`로 복사한다(`build.gradle.kts`). 배포 jar에 글이 함께 들어간다
3. `ClasspathPatchNoteSource`가 첫 조회 때 읽어 메모리에 둔다. 글은 배포할 때만 바뀌므로 다시 읽지 않는다(`LichessOpeningBook`과 같은 방식)

글을 고쳐도 실행 중인 서버에는 반영되지 않는다. 다시 빌드·실행해야 한다.

## 글 형식

맨 위 `---` 사이 네 줄이 front matter다. YAML 라이브러리 없이 `key: value` 줄만 읽는다(값 안의 `:`는 그대로 둔다).

```markdown
---
version: 1.2.1
date: 2026-12-12
title: 탁월수 판정
summary: 탁월수(`!!`) 판정을 바꿨어요.
---

## ⚖️ 주요 변경 사항
...
```

- 네 키 모두 있어야 한다. 모르는 키는 무시한다. BOM·CRLF는 받아 준다
- 닫는 `---` 아래가 본문(`content`)이고, 앞뒤 빈 줄은 뗀다. 본문 안의 `---`는 구분선으로 남는다
- 버전을 올리는 규칙(첫째: 앱 전체 / 둘째: 새 기능 / 셋째: 고침)은 `docs/patch-notes/TEMPLATE.md`의 「버전 붙이는 법」

## 오류

| 경우 | 결과 |
|---|---|
| 없는 버전 `GET /api/patch-notes/9.9.9` | 404 `PatchNoteNotFoundException` |
| 버전 모양이 틀림 `GET /api/patch-notes/1.2` | 400 (`PatchVersion.parse`의 `IllegalArgumentException`) |
| 글의 front matter가 틀리거나 버전이 겹침 | 500 — 요청이 아니라 서버 쪽 글 문제라 `IllegalStateException`으로 감싼다 |

마지막 경우는 배포 전에 `ClasspathPatchNoteSourceTest`가 잡는다. 실제 글 전체를 읽고, `docs/patch-notes`의 날짜 글이 하나도 빠짐없이 복사됐는지, 굵게(`**`)가 한글 조사 앞에서 끊기지 않는지도 본다.

## BE ↔ FE

응답의 `type`(`MAJOR`·`MINOR`·`PATCH`)은 프론트 `features/patchnote/types/patchNote.ts`의 `PatchType`과 1:1이다(`.claude/rules/be-fe-sync.md`). 프론트는 종류를 버전에서 다시 계산하지 않고 이 값을 쓴다.

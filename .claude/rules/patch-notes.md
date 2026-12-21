---
paths:
  - "docs/patch-notes/**/*.md"
---

# Patch Notes

- 패치 노트를 쓰거나 고치기 전에 `docs/patch-notes/`의 세 파일을 읽는다. 이 파일에 그 내용을 다시 적지 않는다
  - `TEMPLATE.md`: 양식과 작성 규칙
  - `EXAMPLES.md`: 사람이 쓴 실제 패치 노트 문장. 말투와 단어 고르는 법은 이 예시를 따른다
  - `GLOSSARY.md`: 화면 이름과 체스 용어 표기, 쓰지 않는 말. 새 표기는 더하기 전에 사용자에게 묻는다(`glossary.md`)
- 기준 예시는 `docs/patch-notes/2026-12-13_import-incremental-cooldown.md`(짧은 패치) · `docs/patch-notes/2026-12-12_opening-grouping.md`(새 기능)
- 파일 이름은 `YYYY-MM-DD_{feature}.md`. 날짜는 내보내는 날이다
- 맨 위에 front matter(`version`·`date`·`title`·`summary`)를 둔다. 앱 **패치 노트** 화면(`/patch-notes`)이 이 폴더의 날짜 글을 빌드 때 리소스로 복사해 읽는다(`build.gradle.kts` `processResources`, `patchnote/`). 버전 규칙은 `TEMPLATE.md`
- 고친 뒤 `ClasspathPatchNoteSourceTest`를 돌린다. 형식 오류, 버전 중복, 굵게 끊김을 잡는다
- 사용자가 체감하는 변화가 없으면(리팩터링·테스트·문서·개발 환경만 바뀐 경우) 쓰지 않는다
- 클래스 이름, DTO, 테이블, 라이브러리 같은 개발자용 내용은 작업내역(`docs.md`)에 쓴다
- 개발자 코멘트는 만든 사람이 한 말로 쓴다. 이유를 지어 넣지 않는다
- 새로 쓸 때는 `/patch-note` 스킬을 쓴다

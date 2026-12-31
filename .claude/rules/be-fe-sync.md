---
paths:
  - "src/main/kotlin/**/domain/**/*.kt"
  - "src/main/resources/application*.yml"
  - "frontend/src/features/*/types/*.ts"
  - "frontend/src/features/*/constants.ts"
  - "frontend/src/features/*/utils/*.ts"
---

# 백엔드 ↔ 프론트 동기화 값

아래 값은 백엔드와 프론트에 따로 있다. **한쪽을 바꾸면 같은 작업에서 다른 쪽도 바꾼다.** 컴파일러가 잡아 주지 않는다.

| 값 | 백엔드 | 프론트 |
|---|---|---|
| 분석 depth 18 | `application.yml` `depth: ${CHESS_ENGINE_DEPTH:18}` | `features/puzzle/constants.ts` `PUZZLE_EVAL_DEPTH` (복기 화면 실시간 평가의 상한 `LIVE_EVAL_*`은 표시 전용이라 맞추지 않는다) |
| 수 분류 값 (`brilliant`·`only`·`blunder`·`mistake`·`inaccuracy`) | `MoveClassifier`가 내는 문자열 | `features/game/types/game.ts` `MoveClassification` + `utils/moveSymbols.ts` 기호 + `components/MoveList.tsx` `CLASSIFICATION_BG` 색 + `utils/analysisStats.ts` 집계 |
| 퍼즐 테마 18종 | `PuzzleTheme` enum | `features/puzzle/types/puzzle.ts` `PuzzleTheme` + `utils/puzzleThemes.ts` `PUZZLE_THEMES` 라벨·설명 (+ `docs/puzzle-themes.md`) |
| 패치 종류 (`MAJOR`·`MINOR`·`PATCH`) | `patchnote/domain/PatchVersion.kt` `PatchType` (버전 모양으로 정한다) | `features/patchnote/types/patchNote.ts` `PatchType` + `utils/patchVersion.ts` `PATCH_TYPE_LABELS` 라벨 + `components/PatchNoteBadges.tsx` `TYPE_CHIP_COLORS` 색 |
| 분석이 막힌 이유 (`CONCURRENT_LIMIT`) | `game/domain/analysis/AnalysisLimit.kt` `AnalysisBlockReason` | `features/game/types/game.ts` `AnalysisBlockReason` + `components/GameViewer.tsx` `ANALYSIS_BLOCK_MESSAGES` 문구 |
| 이메일·비밀번호·닉네임 규칙 (254자, 8자 이상 128자 이하, 50자) | `user/domain/EmailLogin.kt` `EmailAddress`·`Password`, `User.MAX_NICKNAME_LENGTH` | `features/auth/utils/credentials.ts` |
| 재설정 메일 다시 보내기 60초 (가입 코드는 응답의 `resendAfterSeconds`를 쓴다) | `user/application/AuthLimiters.kt` `AuthMailLimiter.RESEND_AFTER` | `features/auth/constants.ts` `RESET_MAIL_RESEND_MS` |
| 구글 콜백이 돌려보내는 주소 (`/login?error=google`·`registered`, `/account?google=linked`·`used`·`failed`) | `user/adapter/in/security/SocialLoginHandler.kt` `*_PATH` | `features/auth/components/LoginPage.tsx` `googleErrorMessage` + `types/account.ts` `GoogleLinkOutcome`·`components/AccountPage.tsx` `NOTICES` |
| 재설정 링크 주소 `/reset-password#token=` | `user/application/PasswordResetService.kt` `RESET_PATH` | `app/router.tsx` + `features/auth/components/ResetPasswordPage.tsx` |
| API로 나가는 enum | `GameSource`, `TimeCategory`, `RatingBand`, `OwnerOutcome`, `PuzzleOutcome`, `PuzzleMode`, `GamePhase`, `Color` | 같은 이름의 유니온 타입 (`OwnerOutcome`은 `GameOutcomeFilter`, `Color`는 `color: 'WHITE' \| 'BLACK'`) |

- 새 enum이나 분류 값을 API로 내보내면 이 표에 행을 추가한다
- 프론트 쪽 라벨·색 객체는 `Record<유니온, …>`로 되어 있어, 유니온에 값을 더하면 빠진 곳이 컴파일 오류로 드러난다. 백엔드와 유니온 사이는 사람이 맞춰야 한다

## 수 분류 판정은 백엔드만 한다

- 판정 로직과 임곗값은 `game/domain/analysis/MoveClassifier.kt` 한 곳이다 (`BRILLIANT_WIN_TOLERANCE`, `ONLY_*`, `BRILLIANT_MIN_WIN_AFTER` 등)
- 프론트 `features/game/utils/classification.ts`에도 `MATE_SCORE`·`BRILLIANT_WIN_TOLERANCE`·`PIECE_VALUES`·분류 기준이 있지만, 자기 테스트 말고는 import하는 곳이 없는 옛 코드다. 판정 기준을 바꿀 때 이 파일은 맞추지 않고, 새 코드에서 쓰지도 않는다 (지울지는 미정)
- 판정 기준을 바꾸면 이미 저장된 분석(`game_analyses`)은 옛 기준 그대로 남는다. 재분석이 필요한지 사용자에게 알린다(대화와 작업내역에 적는다. 패치 노트에는 적용 범위를 쓰지 않는다)

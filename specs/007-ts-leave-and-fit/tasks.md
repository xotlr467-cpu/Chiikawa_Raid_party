# Tasks: 나가기 확인과 화면 비율 맞추기

**Input**: specs/007-ts-leave-and-fit의 spec.md, plan.md, research.md, data-model.md, contracts/window-layout.md, quickstart.md.
**Tests**: FR-018에 따라 화면 없는 판단(확인 안내·배율·채팅 접힘·받은 글 수)은 JUnit 시험을 넣는다. 화면 배치는 화면 사진으로 확인하고, 사람이 창을 띄워 해 보는 확인은 미완료로 둔다.
**Format**: `[ID] [P?] [Story] 설명` — [P]는 다른 파일이라 함께 해도 되는 일.

## Phase 1: 준비

- [x] T001 [@ts] specs/007-ts-leave-and-fit/의 문서와 `.specify/feature.json`이 007을 가리키는지 확인하고, 화면 사진 도구(저장소 밖)로 지금 화면을 찍어 research.md 1번 근거를 남긴다

## Phase 2: 공통 기반 (판단 클래스)

- [x] T002 [P] [@ts] client/src/test/java/chiikawa/client/window/WindowFitTest.java에 배율 시험: 1280×720→1, 1920×1032→1032/720, 2560×720→1, 1280×1440→1, 960×540→0.75, 0 이하→1, 가운데 여백 `((w − 1280·s)/2, (h − 720·s)/2)`
- [x] T003 [P] [@ts] client/src/main/java/chiikawa/client/window/WindowFit.java 구현: BASE 1280×720, MIN 960×540, `scale(w,h) = min(w/1280, h/720)`(w·h가 0 이하이면 1), `offset`
- [x] T004 [P] [@ts] client/src/test/java/chiikawa/client/window/LeaveConfirmTest.java에 화면별 안내 시험: CONNECT 없음, LOBBY "방에서 나갈까요?"·캐릭터와 준비가 사라짐, MAP·BATTLE·CHOICE "게임에서 나갈까요?"·"다시 들어올 수 없"·"쓰러짐", RESULT "결과 화면에서 나갈까요?"·"다시 하기"
- [x] T005 [P] [@ts] client/src/main/java/chiikawa/client/window/LeaveConfirm.java 구현: `record LeaveConfirm(String title, String message)`, `static Optional<LeaveConfirm> of(ScreenState)` (data-model 1번 표)
- [x] T006 [P] [@ts] client/src/test/java/chiikawa/client/window/ChatFoldTest.java에 접힘 시험: 처음 접힘·0, 접힌 동안 다른 사람 글만 unread 증가(내 글 제외), fresh는 새 글의 마지막 3개, 펼치면 unread 0·fresh 비움, 펼친 동안 받은 글은 unread 0, joined=false면 접힘·0, 받은 수가 목록 100개 상한을 넘어도 새 글 수가 맞음
- [x] T007 [P] [@ts] client/src/main/java/chiikawa/client/window/ChatFold.java 구현: `sync(joined, received, entries, me)`, `expand()`, `collapse()`, `expanded()`, `unread()`, `fresh()` (data-model 3번 상태 바뀜)
- [x] T008 [@ts] client/src/test/java/chiikawa/client/window/GameSessionChatTest.java에 `chatReceived()` 시험(받을 때마다 1 증가, 100개 상한 뒤에도 증가, 나가기·끊김 뒤 0) 추가 후 client/src/main/java/chiikawa/client/window/GameSession.java에 구현

## Phase 3: US2 1280×720에서 화면 전체가 보이기 (P1)

목표: 1280×720 판에 여섯 화면이 스크롤 없이 들어감. 독립 확인: 화면 사진에서 스크롤 막대 0개.

- [x] T009 [US2] [@ts] client/src/main/java/chiikawa/client/window/GameWindow.java에 `static final class View`(세션·그림을 받아 판·겹침 층·화면 전환·refresh를 맡음)를 만들고, `start()`는 View를 Scene에 붙이고 창 크기만 정하게 바꾼다. 화면 영역의 ScrollPane과 `setMinSize(1280, 680)`을 없앤다
- [x] T010 [US2] [@ts] GameWindow.View의 알림을 판 위 가운데 겹침 말풍선(위 8px, 최대 너비 760, 클릭 통과)으로 옮기고 client/src/main/resources/window/game.css에 말풍선 모양 추가 (contracts/window-layout.md 2번)
- [x] T011 [US2] [@ts] 화면 사진으로 여섯 화면·1·3인 전투·전투 기록 열기를 1280×720에서 확인하고, 잘리는 화면이 있으면 해당 Pane(client/src/main/java/chiikawa/client/window/*Pane.java)의 여백·크기를 1280×680 안에 들게 고친다

## Phase 4: US4 화면을 가리지 않는 채팅 (P2)

목표: 아래 40px 채팅 줄과 펼치는 목록. 독립 확인: 창 두 개로 접힌 채 알림 확인 → 펼쳐 답 → 접기.

- [x] T012 [US4] [@ts] client/src/main/java/chiikawa/client/window/ChatPane.java를 바꾼다: 채팅 줄(높이 40, `기록 ▲ n` 토글·최근 글 칸·입력 칸·보내기·빠른 신호 네 개), 펼치는 목록(480×260, 최근 100개, 접기 버튼), 접힌 동안 새 글은 최근 글 칸에서 4초 강조. 상태는 ChatFold로 정한다. 입력 칸 Enter 전송, 펼쳤을 때 Esc 접기, 펼치면 입력 칸에 포커스
- [x] T013 [US4] [@ts] GameWindow.View에 채팅 줄(판 아래, 접속 화면에서는 숨김)과 목록 겹침(왼쪽 아래, 판 아래 끝에서 116px 위 — 아래 버튼 줄을 덮지 않음)을 붙이고, game.css에 채팅 줄·최근 글 칸·목록 모양 추가

## Phase 5: US1 나가기 전에 한 번 더 묻기 (P1)

목표: 다섯 화면의 나가기와 창 닫기가 확인 창을 거침. 독립 확인: quickstart 시나리오 A.

- [x] T014 [US1] [@ts] client/src/main/java/chiikawa/client/window/의 LobbyPane·MapPane·BattlePane·ChoicePane·ResultPane 생성자에 나가기 요청(Runnable)을 받아, 나가기 버튼이 `session.leave()` 대신 그것을 부르게 바꾼다
- [x] T015 [US1] [@ts] GameWindow.View에 `requestLeave(Runnable afterLeave)` 구현: `LeaveConfirm.of(지금 화면)`이 없으면 아무것도 안 함, 이미 열려 있으면 무시, Alert(창에 묶임, 버튼 "나가기"=OK_DONE·"취소"=CANCEL_CLOSE, 기본 버튼과 처음 포커스는 취소, game.css 적용)를 show로 띄우고 나가기일 때만 `session.leave()` 뒤 afterLeave. refresh에서 화면 종류가 바뀌면 확인 창을 닫고 나가지 않음
- [x] T016 [US1] [@ts] GameWindow.start()에 창 닫기 요청 처리: 지금 화면에 확인 안내가 있으면 닫기를 막고 `requestLeave(stage::close)`, 접속 화면이면 그대로 닫기. `stop()`의 연결 정리는 그대로 둔다

## Phase 6: US3 창 크기를 바꿔도 비율 유지 (P2)

목표: 아무 창 크기에서 판이 16:9로 가운데. 독립 확인: 최대화·가로 긴 창·세로 긴 창·960×540 화면 사진.

- [x] T017 [US3] [@ts] GameWindow.View에서 판(1280×720 고정)을 Group으로 감싸 여백 StackPane 가운데에 놓고, 여백 크기가 바뀔 때마다 `WindowFit.scale`로 Scale(기준점 0,0)을 다시 건다. game.css에 여백 색 추가
- [x] T018 [US3] [@ts] GameWindow.start()의 창 최소 크기를 안쪽 960×540(테두리 두께를 더해)으로 바꾸고 처음 크기는 안쪽 1280×720으로 둔다
- [x] T019 [US3] [@ts] 화면 사진으로 1920×1032·960×540·가로로 긴 창·세로로 긴 창에서 판 비율과 여백을 확인한다

## Phase 7: 마무리

- [x] T020 [P] [@ts] README.md의 "창으로 하기"에 나가기 확인 창, 창 크기에 맞춰 커지는 화면, 아래 채팅 줄과 기록 열기를 짧게 적는다
- [x] T021 [@ts] 루트 `./gradlew.bat test` 전체 통과를 확인하고 결과와 화면 사진 확인 요약을 specs/007-ts-leave-and-fit/verification.md에 적는다
- [ ] T022 [@ts] `speckit-analyze`로 spec·plan·tasks가 서로 맞는지 보고 specs/007-ts-leave-and-fit/analysis.md에 적고 어긋난 곳을 고친다
- [ ] T023 [@ts] quickstart 시나리오 A~D를 창 1~3개로 직접 따라 해 본다(사람이 직접. SC-001·SC-004 포함)

## Dependencies & Execution Order

- Phase 2(판단 클래스) → Phase 3(US2 판) → Phase 4(US4 채팅, 판 위 겹침 층이 필요) → Phase 5(US1, View가 필요) → Phase 6(US3, 판이 필요) → Phase 7.
- US1의 확인 안내 판단(T004·T005)은 Phase 2에서 끝나므로 US1 화면 연결(T014~T016)은 View만 있으면 US4와 따로 할 수 있다.
- T002~T007은 서로 다른 파일이라 함께 할 수 있다.

## Parallel Example

```text
T002 WindowFitTest + T004 LeaveConfirmTest + T006 ChatFoldTest   (시험 먼저)
T003 WindowFit     + T005 LeaveConfirm     + T007 ChatFold         (구현)
```

## Implementation Strategy

- 먼저 US2(잘림 해결)를 끝내 사용자가 본 문제를 없앤다. 이어서 채팅 자리(US4), 나가기 확인(US1), 창 크기 배율(US3) 순서로 붙인다.
- 각 단계 뒤 화면 사진으로 1280×720을 다시 확인한다. 마지막에 README·전체 시험·일관성 점검을 한다.

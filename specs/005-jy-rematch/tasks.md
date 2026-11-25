# Tasks: 경기 후 다시 하기

Input: spec.md, plan.md, research.md, data-model.md, contracts/rematch-protocol.md.
Tests: FR-011에 따라 시험 먼저 작성하고 실패 확인 뒤 구현한다. 새 기능은 사용자 요청으로 jy가 담당한다.

## Phase 1: Setup
- [x] T001 최신 main과 전체 시험 기준을 확인한다. `specs/005-jy-rematch/quickstart.md`에 검증을 기록한다 [@jy]

## Phase 2: Foundational
- [x] T002 [P] `common/src/test/java/chiikawa/common/protocol/RematchProtocolTest.java`에 새 요청·응답 왕복, VERSION=3, NOT_FINISHED 문구를 시험한다 [@jy]
- [x] T003 `common/src/main/java/chiikawa/common/protocol/`의 MessageType·Message·MessageCodec·Protocol·RejectCode에 v3 규약을 구현하고 기존 버전 기대값을 맞춘다 [@jy]

## Phase 3: US1 결과에서 다시 로비로 (P1)
- [x] T004 [P] [US1] `server/src/test/java/chiikawa/server/room/RoomRematchTest.java`에서 닉네임·캐릭터·순서 유지와 전원 ready=false·WAITING을 시험한다 [@jy]
- [x] T005 [P] [US1] `server/src/test/java/chiikawa/server/GameLoopRematchTest.java`에서 1·2·3인 전원 동의 전 결과 유지·전원 동의 후 복귀·중복·잘못된 요청·연속 판을 시험한다 [@jy]
- [x] T006 [US1] `server/src/main/java/chiikawa/server/room/Room.java`와 `server/src/main/java/chiikawa/server/GameLoop.java`에 동의 Set·returnToLobby·Run 초기화를 구현한다 [@jy]
- [x] T007 [P] [US1] `client/src/test/java/chiikawa/client/window/GameSessionRematchTest.java`에 승인 전 화면 유지·대기자 표시·로비 승인 초기화·다음 판을 시험한다 [@jy]
- [x] T008 [US1] `client/src/main/java/chiikawa/client/window/GameSession.java`·ResultPane.java에 다시 하기 요청·버튼·미동의자·대기 표시를 연결한다 [@jy]
- [x] T009 [P] [US1] `client/src/test/java/chiikawa/client/ConsoleRematchTest.java`에 again 요청과 받은 동의 상태·로비 재준비를 시험한다 [@jy]
- [x] T010 [US1] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 again과 ROOM_STATE WAITING의 상태 초기화를 구현한다 [@jy]

## Phase 4: US2 끊김·이전 판 요청 격리 (P2)
- [x] T011 [US2] `server/src/test/java/chiikawa/server/GameLoopRematchTest.java`에 미동의자 나가기/끊김·아무도 동의 안 함·지난 판 타이머 token을 시험한다 [@jy]
- [x] T012 [US2] `server/src/main/java/chiikawa/server/GameLoop.java`에 현재 참가자 동의 재평가·전역 timer token을 구현하고 기존 FakeTurnTimer 시험을 맞춘다 [@jy]

## Phase 5: 검증과 인계
- [x] T013 `tools/verification/RematchSmoke.java`로 실제 TCP 1·2·3인 동일 연결 두 판과 끊김 후 복귀를 확인한다 [@jy]
- [x] T014 `README.md`와 `specs/005-jy-rematch/quickstart.md`에 v3·again·다시 하기·검증 결과를 기록하고 전체 build를 확인한다 [@jy]
- [x] T015 ts 검토를 위한 v3 규약·설계·구현 PR을 열고 `specs/005-jy-rematch/tasks.md`에 남은 수동 확인을 구분한다 [@jy]

## Dependencies / parallel example
T001 → T002 → T003 → T004/T005 → T006 → T007/T009 → T008/T010 → T011 → T012 → T013~T015.
시험 T004·T005는 파일이 달라 독립 작성 가능하다. 같은 GameLoop·GameSession 수정은 순차 처리한다.
US1 MVP는 연결 유지 로비 복귀와 다음 READY 시작이다. US2로 끊김과 늦은 타이머 격리를 추가한다.

검토 요청: PR #60을 열었다. ts의 규약 v3 검토·승인 및 quickstart의 수동 창 확인은 병합 전 남은 확인이다.

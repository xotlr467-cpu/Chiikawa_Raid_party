# Tasks: 연결 확인 신호와 응답 속도 표시

**Input**: spec.md·plan.md·research.md·data-model.md·contracts/

## Phase 1: Setup
- [x] T001 [@ts] 010 명세·품질 확인·계획을 specs/010-ts-heartbeat/와 .specify/feature.json에 작성

## Phase 2: Foundational
- [x] T002 [@ts @jy] common/src/test/java/chiikawa/common/protocol/HeartbeatProtocolTest.java에 token 범위·길이·버전 시험 작성 후 Message/MessageCodec/Protocol 및 specs/010-ts-heartbeat/contracts/heartbeat-protocol.md 구현 (공동 최종 확인은 PR에서)

## Phase 3: US1 서버 침묵 감지 (P1)
독립 확인: 실제 TCP 침묵 클라이언트 퇴장·LEFT, 기존 투표/보상 이탈 시험.
- [x] T003 [US1] [@ts] common/src/test/java/chiikawa/common/net/ReceiveDeadlineTest.java에 수신 재시작·한 번 마감·종료 시험 후 ReceiveDeadline.java 구현
- [x] T004 [US1] [@ts] server/src/test/java/chiikawa/server/HeartbeatIntegrationTest.java에 입장 전후 PING/PONG·오류·구버전·침묵 퇴장/LEFT·부분 줄 시험 작성
- [x] T005 [US1] [@ts] server/src/main/java/chiikawa/server/ClientSession.java·GameServer.java·GameLoop.java에 기본 5000/15000ms 설정 주입·PING 처리·기존 close 연결
- [x] T006 [US1] [@ts] server/src/test/java/chiikawa/server/GameLoopHeartbeatTest.java에 게임/채팅/기록 불변·로비/전투/투표/보상 끊김 경로 검증

## Phase 4: US2 클라이언트 침묵 감지 (P1)
독립 확인: 응답 없는 실제 가짜 서버 종료 알림 한 번, 정상 왕복 유지.
- [x] T007 [US2] [@ts] client/src/test/java/chiikawa/client/HeartbeatConnectionTest.java에 침묵·수신 재시작·왕복/값 일치·종료 정리 시험 작성
- [x] T008 [US2] [@ts] client/src/main/java/chiikawa/client/ServerConnection.java에 독립 송신/감시·최대 16개 token·RTT·종료 정리 구현

## Phase 5: US3 응답 표시 (P2)
독립 확인: GameSession 상태·콘솔 ping/help, 40px 줄과 기존 버튼 유지.
- [x] T009 [P] [US3] [@ts] client/src/test/java/chiikawa/client/window/GameSessionHeartbeatTest.java에 초기/갱신/복귀·Notice/게임 불변 시험 후 GameSession.java·ConnectionOutbox.java 구현
- [x] T010 [P] [US3] [@ts] client/src/test/java/chiikawa/client/ConsoleHeartbeatTest.java에 ping/help 시험 후 console/ConsoleClient.java 구현
- [x] T011 [US3] [@ts] client/src/main/java/chiikawa/client/window/ChatPane.java에 110px 응답 칸·최근 글 210px·500ms 주황색 표시, GameWindow.java 연결

## Phase 6: Polish
- [x] T012 [@ts] README.md 설명 추가, 전체 시험·선택적 화면 사진 결과를 specs/010-ts-heartbeat/verification.md에 기록
- [x] T013 [@ts] Spec Kit 교차 점검을 specs/010-ts-heartbeat/analysis.md에 기록하고 명세/계획/할 일/구현 불일치 수정
- [x] T014 [@ts] git pull origin main 후 전체 시험·push·템플릿 PR 생성, verification.md에 최종 결과 기록
- [ ] T015 [@ts] specs/010-ts-heartbeat/quickstart.md의 실제 Wi-Fi 단절/절전·1~3인 직접 확인 (사람 확인 전 미완료 유지)

## Dependencies / Strategy

T001→T002→T003→T004→T005→T006 (서버 MVP) →T007→T008→T009/T010→T011→T012→T013→T014. T015는 별도 사람 확인. T009/T010은 다른 파일이라 병렬 가능하나 이 작업은 한 작업자가 순차 수행한다. 각 이야기에서 시험을 먼저 작성하고 구현 뒤 독립 검증한다.

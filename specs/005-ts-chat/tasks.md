# Tasks: 채팅과 빠른 신호

**Input**: specs/005-ts-chat의 spec.md, plan.md, research.md, data-model.md, contracts/.
**Tests**: 요청된 JUnit·TCP 시험 포함. 직접 창 확인과 두 사람 계약 확인은 미완료로 둔다.

## Phase 1: 준비

- [ ] T001 [@ts] specs/005-ts-chat/spec.md와 설계 문서·.specify/feature.json 경로 확인
- [ ] T002 [@ts @jy] specs/005-ts-chat/contracts/chat-protocol.md 메시지 형식 둘 다 확인

## Phase 2: 공통 기반

- [ ] T003 [@ts] common/src/test/java/chiikawa/common/protocol/ChatMessageTest.java에 형식·UTF-8 경계 시험 추가
- [ ] T004 [@ts] common/src/main/java/chiikawa/common/protocol/의 MessageType·Message·MessageCodec·RejectCode·Protocol·ChatRules에 계약 구현 (본문 1~200 코드 포인트, 제어 문자 금지)

## Phase 3: US1 방에서 대화 (P1)

목표: 방 전체 전달, 콘솔 사용 가능. 독립 확인: 1·2·3개 연결 모두 같은 글 수신.

- [ ] T005 [US1] [@ts] server/src/test/java/chiikawa/server/GameLoopChatTest.java와 ChatIntegrationTest.java에 전체 전달·이름 위조 방지·상태 불변 시험 추가
- [ ] T006 [US1] [@ts] server/src/main/java/chiikawa/server/GameLoop.java에 CHAT 큐 처리·이름 부여·전체 전송 추가
- [ ] T007 [P] [US1] [@ts] client/src/test/java/chiikawa/client/ConsoleChatTest.java에 say 전송·출력·결과 화면 시험 추가
- [ ] T008 [US1] [@ts] client/src/main/java/chiikawa/client/console/ConsoleClient.java에 say·출력·도움말 추가

## Phase 4: US2 안전한 거절 (P1)

목표: 거절해도 연결 유지, 전원 같은 순서. 독립 확인: 거절 후 정상 명령 성공.

- [ ] T009 [US2] [@ts] server/src/test/java/chiikawa/server/GameLoopChatTest.java에 다섯 거절·1000ms 경계·연결별 제한·동시 전송 순서 시험 추가
- [ ] T010 [US2] [@ts] server/src/main/java/chiikawa/server/GameLoop.java에 연결당 성공 시각·1000ms 제한·퇴장 정리 구현

## Phase 5: US3 창과 빠른 신호 (P2)

목표: 모든 게임 화면의 공통 채팅. 독립 확인: 화면 없는 GameSession 시험과 혼합 방 직접 확인.

- [ ] T011 [US3] [@ts] client/src/test/java/chiikawa/client/window/GameSessionChatTest.java에 100개 보관·화면 유지·거절·퇴장·빠른 신호 시험 추가
- [ ] T012 [US3] [@ts] client/src/main/java/chiikawa/client/window/GameSession.java에 불변 채팅 상태·보내기·정리 추가
- [ ] T013 [US3] [@ts] client/src/main/java/chiikawa/client/window/ChatPane.java와 GameWindow.java에 160px 공통 채팅·줄바꿈·입력·Enter·빠른 신호·게임 영역 스크롤 배치
- [ ] T014 [US3] [@ts] specs/005-ts-chat/quickstart.md 순서대로 1280×720 1·2·3인, 전투 기록 동시 열기, 혼합 방 모든 화면과 기존 게임 조작 직접 확인

## Phase 6: 마무리

- [ ] T015 [@ts] README.md 창·콘솔 사용법에 채팅 추가
- [ ] T016 [@ts] specs/005-ts-chat/analysis.md에 speckit-analyze 결과 기록·불일치 수정
- [ ] T017 [@ts] 루트 ./gradlew.bat test 전체 통과 결과를 specs/005-ts-chat/verification.md에 기록
- [ ] T018 [@ts] git pull origin main 후 전체 재시험, feature/ts-chat 올리기, .github/pull_request_template.md의 모든 칸을 채운 PR 생성

## 의존성과 실행 전략

T001 → T003/T004 → US1 → US2 → US3 → 마무리. T002·T014는 사람 검토 대기이며 구현 자동화의 차단 조건이 아니다.
US1의 콘솔 시험과 서버 시험, US2의 순서·거절 시험 설계, US3의 상태 시험과 화면 배치 검토는 서로 다른 파일에서 병렬 진행 가능하다.
이번 작업은 위임 없이 순서대로 처리한다. 각 시험을 먼저 추가해 실패를 확인하고 구현 후 해당 시험을 통과시킨다.
MVP는 US1의 콘솔 방 채팅이며 안전한 거절을 붙인 뒤 창과 빠른 신호를 추가한다.

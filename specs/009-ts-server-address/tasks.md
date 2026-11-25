# Tasks: 서버 접속 주소 표시

**Input**: spec.md, plan.md, research.md, data-model.md, contracts/server-address.md
**Tests**: 합성 장치 시험은 사용자 요구. 각 항목 담당 ts.

## Phase 1: Setup

- [ ] T001 [@ts] `.specify/feature.json`이 009를 가리키고 `specs/009-ts-server-address/checklists/requirements.md`가 통과하는지 확인한다.

## Phase 2: Foundational

- [ ] T002 [@ts] `server/src/main/java/chiikawa/server/ServerMain.java`의 시작 지점과 `client/src/main/java/chiikawa/client/window/ConnectPane.java`의 007 배치 제약을 확인한다.

## Phase 3: US1 서버 주소 (P1, MVP)

목표: 운영자가 시작 출력에서 주소 후보를 본다. 독립 시험: 합성 장치 목록의 후보·순서·문구 확인.

- [ ] T003 [US1] [@ts] `server/src/test/java/chiikawa/server/ServerAddressTextTest.java`에 꺼짐·루프백 장치/주소·IPv6 제외, 가상 순서, 빈 후보, 포트, 조회 실패 시험을 먼저 작성하고 실패를 확인한다.
- [ ] T004 [US1] [@ts] `server/src/main/java/chiikawa/server/ServerAddressText.java`에 Device의 `addresses는 List.copyOf로 불변 복사`, 표시 이름 없으면 이름만 사용, 선택·정렬·문장 순수 함수를 구현한다.
- [ ] T005 [US1] [@ts] `server/src/main/java/chiikawa/server/ServerMain.java`에 장치 열거·예외 복구와 실제 포트 출력 연결을 구현한다.

## Phase 4: US2 접속 안내 (P2)

목표: 서버 창 주소를 찾아 입력한다. 독립 시험: 창·콘솔·README 안내 및 판 내부 배치 확인.

- [ ] T006 [P] [US2] [@ts] `client/src/main/java/chiikawa/client/window/ConnectPane.java`에 줄바꿈 안내를 넣고 1280×720 배치를 확인한다.
- [ ] T007 [P] [US2] [@ts] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 접속 안내를 넣고 `client/src/test/java/chiikawa/client/ConsoleClientTest.java`에서 확인한다.
- [ ] T008 [P] [US2] [@ts] `README.md`에 같은 네트워크·방화벽·주소와 포트 입력 순서를 쓴다.

## Phase 5: 점검

- [ ] T009 [@ts] `./run-server.bat`을 실제 실행하고 종료하여 `specs/009-ts-server-address/verification.md`에 출력·종료 확인을 기록한다.
- [ ] T010 [@ts] 루트 `./gradlew.bat test` 전부 실행하고 `specs/009-ts-server-address/verification.md`에 수를 기록한다.
- [ ] T011 [@ts] `specs/009-ts-server-address/analysis.md`에 speckit-analyze 일관성 점검과 수정 결과를 기록한다.
- [ ] T012 [@ts] `specs/009-ts-server-address/quickstart.md`의 별도 컴퓨터 실제 접속을 사람이 확인한다(직접 확인 대기).

## Dependencies & Execution Order

T001 → T002 → T003 → T004 → T005 → US1 확인 → T006/T007/T008 → T009/T010 → T011. T012는 별도 컴퓨터 필요.
US2는 계약을 기준으로 별도 작업 가능하지만 본 작업은 US1 후 순차 처리한다.

## Parallel Examples

US1은 시험·구현·연결 의존성 때문에 순차. US2의 창(T006)·콘솔(T007)·README(T008)는 서로 다른 파일이라 병렬 가능하다. 이번 작업은 일꾼 추가 없이 직접 수행한다.

## Implementation Strategy

US1을 최소 기능으로 먼저 확인하고 US2를 추가한 뒤 실제 실행과 전체 시험을 수행한다. 직접 접속은 자동 시험으로 대신 체크하지 않는다.

---

description: "그래픽 화면(003-ts-graphic-screens) 구현 할 일 목록"
---

# Tasks: 그래픽 화면 (ts-graphic-screens)

**Input**: `specs/003-ts-graphic-screens/`의 설계 문서

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/screens.md, quickstart.md

**Tests**: 포함한다. 시험을 먼저 쓰고, 실패하는 것을 확인한 뒤 구현한다. 시험 대상은 JavaFX를 모르는 판단 클래스(data-model 2~7번)와 `GameSession`이다. JavaFX 화면 클래스는 quickstart 시나리오로 사람이 확인한다(research 6·11번).

**Organization**: 명세의 사용자 이야기(US1 접속·로비 → US2 전투 보기·턴 진행 → US3 카드 쓰기 → US4 결과·나가기) 순서로 묶었다.

**분담 (plan.md 추천안, jy가 이 PR에서 확인)**: ts는 JavaFX 바탕, 화면 전환, 접속·로비·결과 화면, 그림. jy는 전투 기록 문장, 카드·대상·변화량 판단, 전투·손패 화면, 움직임. 바꾸고 싶으면 PR 댓글로 남기고, 바꾸면 이 문서를 고친 뒤 시작한다.

각 할 일 끝에 `[@ts]`, `[@jy]`, `[@ts @jy]`로 담당을 표시한다.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: 동시에 해도 됨 (다른 파일, 끝나지 않은 할 일에 의존하지 않음)
- **[Story]**: 어느 사용자 이야기의 할 일인지 (US1~US4)
- 모든 경로는 저장소 루트 기준이다. 새 화면 코드의 패키지는 `chiikawa.client.window`이다.

## 공통 규칙 (모든 할 일에 적용)

- 통신 규약과 서버 코드는 바꾸지 않는다(SC-010). 바꿔야 할 것 같으면 멈추고 상대와 상의한다.
- 화면은 `RoomView`·`BattleView`의 값만 그린다. HP·기력·차례를 화면에서 계산해 바꾸지 않는다(원칙 I, FR-014).
- 판단 클래스(`ScreenState`, `CardChoice`, `TargetSelection`, `Notice`, `StateChange`, `GameSession`, `ImagePaths`, `BattleLogText`)는 `javafx`를 import하지 않는다. T006 시험이 확인한다.
- 화면 요소는 화면 스레드에서만 바꾼다. 받은 메시지는 `Platform.runLater`로 넘기고, 보내기는 보내기 전용 스레드에서 한다(research 5번).
- 화면별 요소, 조작이 보내는 메시지, 문구는 `contracts/screens.md`를 따른다.
- 글꼴은 `client/src/main/resources/window/game.css`에서 한 번만 정한다(`Malgun Gothic`, research 4번).

---

## Phase 1: Setup (시작 전 확인과 JavaFX 바탕)

- [x] T001 `main`에서 `./gradlew.bat test`가 모두 통과하는지 확인하고, `specs/002-ts-turn-battle/tasks.md`의 T047이 미완료로 남은 이유(밸런스를 003 뒤로 미룸, 2026-11-04)가 적혀 있는지 확인한다 [@ts @jy]
- [x] T002 `client/build.gradle`에 `org.openjfx.javafxplugin` 0.1.0과 `javafx { version = '21.0.5'; modules = ['javafx.controls'] }`를 추가하고, `./gradlew.bat :client:test`가 기존처럼 통과하는지 확인한다(research 1번). 콘솔 실행(`run-client.bat`)과 `ClientMain`은 그대로 둔다 [@ts]
- [x] T003 `client/src/main/java/chiikawa/client/window/GameWindowMain.java`(`Application`을 상속하지 않는 시작 클래스, `main`에서 `Application.launch(GameWindow.class, args)`)와 `GameWindow.java`(1280×720, 최소 1280×720, 제목 "먼작귀 토벌대", `game.css` 적용, 빈 화면)를 만들고, 저장소 루트에 `run-game.bat`(`run-client.bat`과 같은 모양, `:client:installDist` 뒤 창 실행)을 추가한다. 설치본에서 창이 뜨는지 직접 확인한다(research 2·3번) [@ts]

---

## Phase 2: Foundational (모든 이야기의 기반)

**목적**: 메시지를 받아 화면 상태를 정하는 `GameSession`과 화면 전환, 그림 찾기, 전투 기록 문장.

⚠️ 이 단계가 끝나야 각 화면을 붙일 수 있다. jy의 T004·T005는 JavaFX가 필요 없어 T002와 동시에 시작할 수 있다.

### 시험 먼저

- [x] T004 [P] `client/src/test/java/chiikawa/client/BattleLogTextTest.java`에 시험을 쓴다: data-model 7번 예시 세 줄(`태식: 연타 → 큰괴물 피해 3, 3`, `큰괴물: 할퀴기 → 지용 보호막 흡수 6, 지용 피해 2`, `지용: 시간 초과`)이 그대로 나오는지, `DOWN`은 "쓰러짐", `LEFT`는 "연결 끊김(쓰러짐)", 효과가 없으면 `→` 뒤가 비는지, 몬스터 정보를 받기 전이면 몬스터 이름 대신 "몬스터"인지 [@jy]
- [x] T005 `client/src/main/java/chiikawa/client/BattleLogText.java`를 만든다: `ConsoleClient.printBattleLog`·`displayTarget`의 문장 만들기를 옮기고 `TIMEOUT`을 "시간 초과"로 바꾼다. `client/src/main/java/chiikawa/client/console/ConsoleClient.java`는 이것을 쓰도록 고친다. 콘솔 시험(`ConsoleBattleTest` 등)은 `TIMEOUT` 줄 말고는 그대로 통과해야 한다 (T004 통과) [@jy]
- [x] T006 [P] `client/src/test/java/chiikawa/client/window/WindowRulesTest.java`에 시험을 쓴다: 판단 클래스(공통 규칙 목록) 소스 파일에 `import javafx`가 없는지 읽어서 확인한다. 아직 없는 파일은 건너뛰고, 파일이 생기면 자동으로 검사된다 [@ts]
- [x] T007 [P] `client/src/test/java/chiikawa/client/window/GameSessionTest.java`에 시험을 쓴다(보낸 메시지와 닫힘을 기록하는 가짜 `Outbox` 사용): 처음은 `CONNECT`, `WELCOME` → `LOBBY`, `GAME_START`만으로는 그대로, 첫 `BATTLE_STATE` → `BATTLE`, `BATTLE_END` → `RESULT`, 연결 끊김 → `CONNECT`와 `DISCONNECTED` 알림, `REJECT`는 서버 `message`로 `REJECT` 알림을 만들고 화면은 그대로, 바뀔 때마다 등록한 `Runnable`이 한 번 불리는지 [@ts]
- [x] T008 [P] `client/src/test/java/chiikawa/client/window/ImagePathsTest.java`에 시험을 쓴다: 캐릭터 3종 → `images/characters/<키>.png`, 몬스터 → `images/monster/BIG_MONSTER.png`, 카드 13종 → `images/cards/<키>.png`, 모든 `Character`·`CardKind` 값에 경로가 있는지 [@ts]

### 구현

- [x] T009 `client/src/main/java/chiikawa/client/window/ScreenState.java`(enum `CONNECT`, `LOBBY`, `BATTLE`, `RESULT`)와 `Notice.java`(record `text`, `kind`: `REJECT`/`DISCONNECTED`/`INFO`)를 만든다(data-model 1·4번) [@ts]
- [x] T010 `client/src/main/java/chiikawa/client/window/Outbox.java`(interface `send(Message)`, `close()`)와 `GameSession.java`를 만든다: `RoomView`·`BattleView`를 갖고 `accept(Message)`, `disconnected()`로 화면 상태와 알림을 정한다. `CONNECT`로 돌아갈 때 `RoomView`·`BattleView`·알림을 새로 만든다(SC-009). 바뀌면 등록한 `Runnable`을 부른다 (T007 통과) [@ts]
- [x] T011 `client/src/main/java/chiikawa/client/window/ImagePaths.java`와 `ImageCatalog.java`를 만든다: `ImagePaths`는 키 → 경로만, `ImageCatalog`는 JavaFX `Image`로 읽고 결과(실패 포함)를 기억한다. 못 읽으면 이름 글자 칸을 돌려준다(FR-025) (T008 통과) [@ts]
- [x] T012 `GameWindow.java`에 연결을 붙인다: `ServerConnection`의 메시지·끊김 알림을 `Platform.runLater`로 `GameSession`에 넘기고, `Outbox` 구현은 단일 보내기 스레드에서 `send`, 창 닫기 때 접속 중이면 `LEAVE`를 보내고 닫는다(FR-019). 화면 위쪽 알림 줄과 `ScreenState`에 따른 화면 바꾸기(아직은 화면마다 이름만 있는 빈 판)를 만든다. `REJECT`·`INFO` 알림은 4초 뒤 사라진다(FR-015) [@ts]

**Checkpoint**: 창이 뜨고, 서버에 연결된 상태로 콘솔 클라이언트가 게임을 시작하면 창의 빈 판이 로비 → 전투 → 결과로 바뀐다.

---

## Phase 3: User Story 1 - 창에서 접속하고 로비에서 준비 (Priority: P1) 🎯 MVP

**Goal**: 글자 명령 없이 창으로 접속하고 캐릭터를 고르고 준비한다.

**Independent Test**: quickstart 시나리오 B 1번. 창 2개로 접속해 선택이 서로 바로 보이고, 같은 캐릭터는 거절되고, 둘 다 준비하면 두 창이 전투 판으로 넘어간다.

### 시험 먼저

- [x] T013 [US1] `client/src/test/java/chiikawa/client/window/GameSessionTest.java`에 로비 시험을 추가한다: 접속 요청이 `HELLO version=1|nickname=<닉네임>`을 보내는지, `NICKNAME_INVALID`·`NICKNAME_TAKEN` 거절은 `CONNECT`에 머물고 연결을 닫지 않는지, `ROOM_FULL`·`GAME_IN_PROGRESS`·`VERSION_MISMATCH`는 `CONNECT`에 머물고 연결을 닫는지, 캐릭터 고르기·준비·준비 취소·나가기가 `SELECT character=<키>`·`READY`·`UNREADY`·`LEAVE`를 보내는지, 나가기 뒤 `CONNECT`인지, 준비 상태에서 캐릭터를 고르면 요청은 보내고 "먼저 준비를 취소하세요" `INFO` 알림이 생기는지(FR-005) [@ts]

### 구현

- [x] T014 [US1] `GameSession.java`에 로비 조작(`connect`, `select`, `ready`, `unready`, `leave`)을 넣는다 (T013 통과) [@ts]
- [x] T015 [P] [US1] `client/src/main/java/chiikawa/client/window/ConnectPane.java`를 만든다: contracts/screens.md 1번 — 주소(기본 `localhost`), 포트(기본 `5000`), 닉네임(1~12자), 접속 버튼(응답이 오거나 실패할 때까지 한 번만 누를 수 있음), 연결 실패 문구 "서버에 연결할 수 없습니다"와 주소·포트. 연결(`ServerConnection.connect`)은 보내기 스레드에서 한다 [@ts]
- [x] T016 [P] [US1] `client/src/main/java/chiikawa/client/window/LobbyPane.java`를 만든다: contracts/screens.md 2번 — 참가자 목록(순서, 닉네임, 캐릭터, 준비), 캐릭터 카드 3장(그림, 이름, 역할, 고른 사람 닉네임), 준비/준비 취소 버튼(내 상태에 따라 하나만), 나가기. 12자 닉네임 3명이 1280×720에서 잘리지 않게 한다(SC-006) [@ts]

**Checkpoint**: quickstart 시나리오 B 1번과 시나리오 D 1·2번이 된다.

---

## Phase 4: User Story 2 - 전투 상태를 보고 턴 진행 (Priority: P1)

**Goal**: 전투 화면 한 장에서 차례·남은 시간·몬스터 예고·전원 상태·기록을 보고, 턴 종료로 진행한다.

**Independent Test**: quickstart 시나리오 A의 2번과 4번(턴 종료만으로 패배까지). 2인이면 두 창의 숫자가 같다.

### 시험 먼저

- [x] T017 [P] [US2] `client/src/test/java/chiikawa/client/window/StateChangeTest.java`에 시험을 쓴다(data-model 5번): 이전 상태가 없으면 빈 목록, HP가 줄면 `HP_DOWN(대상, 양)`, 늘면 `HP_UP`, 보호막이 늘면 `SHIELD_UP`, 몬스터는 대상 `@MONSTER`, 차례가 다른 사람에서 나로 바뀌면 `MY_TURN`, 나에서 나(1인 다음 라운드)로 와도 라운드가 바뀌면 `MY_TURN`, 같은 두 상태는 언제나 같은 목록 [@jy]
- [x] T018 [P] [US2] `client/src/test/java/chiikawa/client/window/GameSessionBattleTest.java`에 시험을 쓴다: 턴 종료가 `END_TURN`을 보내는지, 내 차례가 아니거나 내가 `DOWN`/`LEFT`이거나 결과가 `ONGOING`이 아니면 턴 종료를 쓸 수 없다고 알려 주고 보내지 않는지(FR-016), `BATTLE_STATE`마다 `StateChange` 목록이 갱신되는지, 기록이 `BattleLogText` 문장으로 최근 10줄인지 [@jy]

### 구현

- [x] T019 [US2] `client/src/main/java/chiikawa/client/window/StateChange.java`를 만든다: 두 `BATTLE_STATE` 값(라운드, 차례, 몬스터, 플레이어 목록)을 받아 변화 목록을 돌려주는 순수 함수 (T017 통과) [@jy]
- [x] T020 [US2] `GameSession.java`에 전투 보기를 넣는다: 직전 전투 상태 보관, `StateChange` 계산, 턴 종료 조작, 기록 문장 목록 (T018 통과, T010 이후) [@jy]
- [x] T021 [US2] `client/src/main/java/chiikawa/client/window/BattlePane.java`를 만든다: contracts/screens.md 3번 — 위쪽 띠(라운드, 차례, 남은 시간 초. 0.25초마다 `timeLeftMs()`를 다시 읽고 0에서 멈춤, FR-008), 몬스터(그림, 이름, HP 막대와 숫자, 보호막, 강화, 다음 행동 이름과 설명), 플레이어 칸 1~3개(순서, 그림, 닉네임, 캐릭터, HP 막대와 숫자, 보호막, 강화, 기력, 손패·덱·버린 더미 장수, 상태. 쓰러짐은 흐리게, 끊김은 "연결 끊김"), 내 차례 강조(FR-009), 턴 종료 버튼, 기록(최근 10줄, 스크롤), 나가기. 손패 자리는 비워 둔다(US3) [@jy]
- [x] T022 [US2] `client/src/main/java/chiikawa/client/window/EffectLayer.java`를 만든다: `StateChange`대로 피해 빨간 `-양`, 회복 초록 `+양`, 보호막 파란 `+양` 숫자가 떠올랐다 사라지고, `HP_DOWN`이면 칸이 흔들리고, `MY_TURN`이면 내 칸과 턴 종료 버튼이 잠깐 빛난다. JavaFX 기본 움직임만 쓰고, 진행 중 새 상태가 오면 숫자는 바로 새 값을 보인다(research 8번) [@jy]

**Checkpoint**: 콘솔로 카드를 쓰고 창으로 보기만 해도 숫자와 움직임이 서버 값대로 나온다. 창에서는 턴 종료만으로 한 판을 끝낼 수 있다.

---

## Phase 5: User Story 3 - 마우스로 카드 쓰기 (Priority: P2)

**Goal**: 손패 카드를 눌러 쓰고, 아군 한 명 카드는 대상을 고른다.

**Independent Test**: quickstart 시나리오 A 3번, 시나리오 B 2번, 시나리오 D 3·4번.

### 시험 먼저

- [x] T023 [P] [US3] `client/src/test/java/chiikawa/client/window/CardChoiceTest.java`에 시험을 쓴다(data-model 2번): 이름·비용·설명이 `CardKind` 값인지, `dimmed`는 "내 기력 < 비용"일 때만, `usable`은 "내 차례이고, 내가 `ALIVE`이고, 전투가 `ONGOING`"일 때만, `needsTarget`은 `kind.target() == ALLY`일 때만인지 [@jy]
- [x] T024 [P] [US3] `client/src/test/java/chiikawa/client/window/TargetSelectionTest.java`에 시험을 쓴다(data-model 3번): `candidates`가 `state == ALIVE`인 닉네임을 들어온 순서로 담는지(나 포함), 새 상태에서 다시 계산하는지, 후보가 비면 닫히는지, 내 차례가 끝나거나 카드가 손패에서 사라지거나 전투가 끝나면 닫히는지 [@jy]
- [x] T025 [US3] `client/src/test/java/chiikawa/client/window/GameSessionBattleTest.java`에 카드 시험을 추가한다: 대상이 필요 없는 카드는 `PLAY card=<id>`(`target` 없음), 아군 카드는 대상 고르기를 연 뒤 고르면 `PLAY card=<id>|target=<닉네임>`, 취소하면 아무것도 보내지 않음, `usable`이 거짓이면 보내지 않음, `dimmed`인 카드는 보냄(판단은 서버, FR-014), 빠르게 두 번 누르면 두 요청을 모두 보냄 [@jy]

### 구현

- [x] T026 [US3] `client/src/main/java/chiikawa/client/window/CardChoice.java`와 `TargetSelection.java`를 만든다 (T023·T024 통과) [@jy]
- [x] T027 [US3] `GameSession.java`에 카드 조작(`playCard`, `chooseTarget`, `cancelTarget`)과 대상 고르기 자동 닫기를 넣는다 (T025 통과) [@jy]
- [x] T028 [US3] `client/src/main/java/chiikawa/client/window/HandPane.java`를 만들어 `BattlePane`의 손패 자리에 붙인다: 카드마다 그림, 이름, 비용, 설명. `dimmed`는 흐리게, `usable`이 거짓이면 누를 수 없게 보인다. 아군 카드는 살아 있는 아군 이름 버튼과 취소 버튼을 띄운다. 0~10장이 겹치지 않게 놓는다 [@jy]

**Checkpoint**: 창만으로 1인 전투를 카드로 이길 수 있고, 2인에서 아군 카드가 서로에게 들어간다.

---

## Phase 6: User Story 4 - 결과 확인과 나가기 (Priority: P3)

**Goal**: 결과를 보고 나가서 다시 시작한다. 도중에 나가거나 끊겨도 깔끔하게 정리된다.

**Independent Test**: quickstart 시나리오 A 4·5번, 시나리오 C 2번, 시나리오 D 5번.

### 시험 먼저

- [x] T029 [US4] `client/src/test/java/chiikawa/client/window/GameSessionTest.java`에 결과·나가기 시험을 추가한다: `BATTLE_END` 뒤 결과와 마지막 상태가 남는지, 결과 화면에서 나가기 → `LEAVE` 후 `CONNECT`이고 이전 전투 값이 모두 비는지, 이어서 다시 접속하면 새 `HELLO`를 보내는지(SC-009), 전투 중 끊김 → `CONNECT`와 `DISCONNECTED` 알림이 남는지 [@ts]

### 구현

- [x] T030 [US4] `GameSession.java`에 결과 화면 나가기와 다시 접속을 정리한다 (T029 통과) [@ts]
- [x] T031 [US4] `client/src/main/java/chiikawa/client/window/ResultPane.java`를 만든다: contracts/screens.md 4번 — "승리!" 또는 "패배…", 마지막 라운드, 몬스터와 플레이어 전원의 마지막 HP·상태, 마지막 기록 10줄, 나가기 [@ts]

**Checkpoint**: quickstart 시나리오 A 전체와 시나리오 C 2번(강제 종료 10번)이 된다.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [x] T032 원작 이미지를 모아 `client/src/main/resources/images/`에 data-model 6번 이름(`characters/CHIIKAWA.png` 등 캐릭터 3, `monster/BIG_MONSTER.png`, `cards/<키>.png` 13)으로 넣고, `images/SOURCES.md`에 그림마다 출처(주소), 권리자, 받은 날을 적는다. 출처를 적을 수 없는 그림은 넣지 않는다(SC-011). 교수님 확인(학습용 사용 가능, 2026-11-06)도 함께 적는다 [@ts]
  - **확인 기록 (2026-11-11)**: 그림 26장(캐릭터 3, 몬스터 4 — 004에서 바뀐 이름 `GOBLIN`·`CHIMERA`·`DEKATSUYO`·`ANOKO`, 카드 19)을 넣었다. 출처는 모두 "Google 이미지 검색"과 받은 날 2026-11-11로 적었고, 권리자는 원작 정보(ナガノ)에 적었다. 원래 올라온 페이지 주소는 아니므로 알게 되면 바꾼다. 그림 폴더는 저장소에 올리지 않는다.
- [x] T033 [P] 저장소 루트 `README.md`를 고친다: `run-game.bat` 실행 방법, OpenJFX 21.0.5 라이선스(GPL v2 + Classpath Exception)와 출처, 원작 이미지 사용 근거와 `images/SOURCES.md` 위치, "저장소를 공개하기 전에 원작 이미지를 뺀다". 외부 자료 문장("외부 이미지·폰트·소리 자료는 사용하지 않습니다")은 사실에 맞게 바꾼다 [@ts]
- [ ] T034 `./gradlew.bat test`로 전체 시험을 확인하고, quickstart.md 시나리오 A~E를 창 3개로 직접 따라 해 결과를 PR "확인 방법"에 적는다. SC-002(처음 보는 사람 2분)와 SC-003(1초, 20번)은 잰 값을 적는다 [@ts @jy]
- [x] T035 003이 끝나면 002 T047의 밸런스 조정을 창으로 플레이하며 다시 시작한다(몬스터 수치 조정, 3인 10판 재측정). 이 할 일은 002 tasks.md의 T047로 진행하고, 여기서는 시작 여부만 체크한다 [@ts @jy] — 004 US5에서 끝냄(2026-11-10, 002 T047 기록 참고)
  - **이관 (2026-11-07)**: 밸런스는 [004 US5](../004-ts-map-run/spec.md)로 옮긴다. T034는 그림이 들어온 뒤 004 화면까지 포함해 확인한다(004 plan Constitution Check VI).

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: 바로 시작. T002 → T003
- **Foundational (Phase 2)**: T004·T005(jy)는 T001 뒤 바로, JavaFX와 상관없음. T006~T012(ts)는 T002 뒤. T012는 T003·T010 뒤
- **US1 (Phase 3)**: Phase 2 뒤. ts
- **US2 (Phase 4)**: T017·T019는 T005와 상관없이 바로 시작할 수 있다. T020은 T010, T021·T022는 T012 뒤. jy
- **US3 (Phase 5)**: T023·T024·T026은 바로 시작할 수 있다. T027은 T020 뒤, T028은 T021 뒤. jy
- **US4 (Phase 6)**: Phase 2 뒤. US1과 같은 사람이라 US1 뒤에 한다. ts
- **Polish (Phase 7)**: T032는 언제든(그림이 없어도 화면은 이름 글자로 동작). T034는 US1~US4 뒤. T035는 T034 뒤

### 같은 파일을 고치는 할 일 (동시에 하면 안 됨)

- `GameSession.java`: T010(ts) → T014(ts) → T020(jy) → T027(jy) → T030(ts). jy가 고치기 전에 ts의 앞 PR이 합쳐져 있어야 한다
- `GameSessionTest.java`: T007 → T013 → T029 (모두 ts)
- `GameSessionBattleTest.java`: T018 → T025 (모두 jy)
- `GameWindow.java`: T003 → T012 (모두 ts). 화면 판은 각자 파일(`*Pane.java`)이라 겹치지 않는다

### Within Each User Story

- 시험을 먼저 쓰고 실패를 확인한 뒤 구현한다
- 판단 클래스 → `GameSession` → 화면(`*Pane`) 순서

## Parallel Example

```text
# 처음: jy는 JavaFX 없이, ts는 JavaFX 바탕
jy: T004 BattleLogTextTest → T005 BattleLogText
jy: T017 StateChangeTest → T019 StateChange
jy: T023 CardChoiceTest, T024 TargetSelectionTest → T026
ts: T002 → T003 → T006·T007·T008 → T009·T010·T011 → T012

# 그다음: ts는 로비, jy는 전투 화면
ts: T013 → T014 → T015·T016
jy: T018 → T020 → T021 → T022 → T025 → T027 → T028
```

## Implementation Strategy

### MVP First (User Story 1 + 2)

1. Phase 1~2 → 창이 뜨고 화면이 서버 상태에 따라 바뀐다
2. US1 → 창으로 접속·준비
3. US2 → 창으로 전투를 보고 턴 종료로 끝까지. 카드는 콘솔로 써도 된다
4. 여기서 한 번 함께 띄워 본다

### 단계별 추가

- US3 → 창만으로 카드 플레이
- US4 → 결과와 다시 시작
- Polish → 그림, README, 최종 확인, 그다음 002 밸런스

### PR 단위 제안 (`<종류>: <내용>`)

| PR | 할 일 | 담당 |
|---|---|---|
| `feat: JavaFX 바탕과 화면 전환` | T002, T003, T006~T012 | ts |
| `refactor: 전투 기록 문장 공통화` | T004, T005 | jy |
| `feat: 접속·로비 화면` | T013~T016 | ts |
| `feat: 전투 화면과 움직임` | T017~T022 | jy |
| `feat: 손패와 카드 사용` | T023~T028 | jy |
| `feat: 결과 화면과 다시 시작` | T029~T031 | ts |
| `docs: 그림 자료와 README` | T032, T033 | ts |

## Notes

- [P] = 다른 파일, 끝나지 않은 할 일에 의존하지 않음
- 판단 클래스는 JavaFX 없이 시험한다. 화면이 맞는지는 quickstart로 사람이 본다
- 그림이 모이지 않아도 모든 할 일을 진행할 수 있다(이름 글자 대체)

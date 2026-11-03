---

description: "접속·방 관리(001-ts-room-lobby) 구현 할 일 목록"
---

# Tasks: 접속·방 관리 (ts-room-lobby)

**Input**: `specs/001-ts-room-lobby/`의 설계 문서

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/protocol.md, quickstart.md

**Tests**: 포함한다. 명세 SC-003(동시 선택 20회 반복), SC-005(연결 끊김 10회)와 quickstart.md 1번(자동 시험)이 시험을 요구한다.
각 단계에서 시험을 먼저 쓰고, 실패하는 것을 확인한 뒤 구현한다.

**Organization**: 명세의 사용자 이야기(US1 접속·입장 → US2 캐릭터 선택 → US3 준비·시작) 순서로 묶었다.

**담당**: ts는 서버, jy는 통신 규약 코드(메시지 변환)·클라이언트·통합 시험을 맡는다. 각 할 일 끝에 `[@ts]`, `[@jy]`, `[@ts @jy]`로 표시한다.

## 분담과 진행 순서

모듈별로 나눠 서로 다른 폴더를 고치므로 충돌이 거의 없다. 메시지 형식은 `contracts/protocol.md`로 정해져 있어 동시에 작업할 수 있다.

### 0단계 — ts 먼저, PR 하나로 빨리 합치기 (가지 `feature/ts-lobby-setup`)

- T001~T007 Gradle 프로젝트 구조
- T009~T015 둘 다 쓰는 기본 타입 (`Character`, `Protocol`, `MessageType`, `RejectCode`, `PlayerEntry`, `Message`)
- 이게 `main`에 합쳐져야 1단계를 시작할 수 있다.

### 1단계 — 동시에 작업

| | ts (서버, 가지 `feature/ts-lobby-server`) | jy (통신 규약 코드·클라이언트, 가지 `feature/jy-lobby-client`) |
|---|---|---|
| 기반 | T017~T024 방 기본 틀, 게임 스레드, 연결, 서버 실행 | T008·T016 메시지 변환과 시험, T025·T026 클라이언트 통신 |
| US1 접속·입장 | T027 시험, T029~T031 입장·퇴장 | T032·T033 콘솔 접속 화면, T028 실제 소켓 통합 시험 |
| US2 캐릭터 선택 | T034 시험, T036·T037 선택 규칙 | T038 선택 명령, T035 동시 선택 20회 시험 |
| US3 준비·시작 | T039 시험, T041~T043 준비·시작 | T044 준비 명령·시작 화면, T040 시작·연결 끊김 시험 |
| 마무리 | T045 서버 로그 | T046 README |

- **ts는 `Room`(소켓 없는 순수 규칙)부터** 만든다. 그동안 jy가 T016 메시지 변환을 먼저 끝내 `main`에 합치면,
  ts가 T021 `ClientSession`에 도착했을 때 바로 쓸 수 있다.
- **통합 시험(T028·T035·T040)은 jy가 쓴다.** 서버를 만들지 않은 사람이 `contracts/protocol.md`만 보고 시험을 쓰면
  서버가 문서와 다르게 동작할 때 바로 드러난다. ts의 T023 `GameServer`가 합쳐진 뒤 실행해 본다.
- 이야기 하나(US1 → US2 → US3)가 끝날 때마다 각자 PR을 올리고 서로 검토한다.

### 2단계 — 같이

- T047 터미널 3개로 `quickstart.md` 시나리오 A~D를 함께 확인한다.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: 동시에 해도 됨 (다른 파일, 끝나지 않은 할 일에 의존하지 않음)
- **[Story]**: 어느 사용자 이야기의 할 일인지 (US1, US2, US3)
- 모든 경로는 저장소 루트 기준이다. 패키지 루트는 `chiikawa`이다.

## 공통 규칙 (모든 할 일에 적용)

- 통신은 `java.net`의 `ServerSocket`/`Socket`과 `BufferedReader`/`BufferedWriter`(UTF-8)만 쓴다. 통신 라이브러리 금지(규칙 원칙 II).
- 방 상태는 서버의 게임 스레드(`GameLoop`)만 바꾼다. `room` 패키지는 소켓·스레드를 몰라야 한다(규칙 원칙 I, V).
- 메시지 형식과 거절 코드는 `specs/001-ts-room-lobby/contracts/protocol.md`를 그대로 따른다. 바꿔야 하면 문서를 먼저 고치고 jy 확인을 받는다.

---

## Phase 1: Setup (프로젝트 기본 구조)

**Purpose**: Gradle 멀티 모듈 프로젝트를 만들어 `./gradlew test`가 돌아가게 한다.

- [X] T001 저장소 루트에 Gradle Wrapper(`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`)를 만든다. Gradle이 설치되어 있지 않으므로 Gradle 8.14.3 배포판(`https://services.gradle.org/distributions/gradle-8.14.3-bin.zip`)을 저장소 밖 임시 폴더에 내려받아 그 안의 `bin/gradle wrapper --gradle-version 8.14.3`을 저장소 루트에서 실행한다. 내려받은 배포판은 커밋하지 않는다 [@ts]
- [X] T002 `settings.gradle`에 `rootProject.name = 'chiikawa-raid-party'`와 모듈 `common`, `server`, `client`를 등록한다 [@ts]
- [X] T003 루트 `build.gradle`에 모든 하위 모듈 공통 설정을 넣는다: `java` 플러그인, Java 툴체인 21, 소스 인코딩 UTF-8, `mavenCentral()`, 시험 전용 의존성 JUnit 5(`org.junit:junit-bom`, `junit-jupiter`, `junit-platform-launcher`), `test { useJUnitPlatform() }`. 게임 코드(`implementation`)에는 외부 의존성을 넣지 않는다 [@ts]
- [X] T004 [P] `common/build.gradle`을 만든다 (공통 설정만, 추가 의존성 없음) [@ts]
- [X] T005 [P] `server/build.gradle`을 만든다: `application` 플러그인, `mainClass = 'chiikawa.server.ServerMain'`, `implementation project(':common')`, `run` 작업의 표준 입력 연결 [@ts]
- [X] T006 [P] `client/build.gradle`을 만든다: `application` 플러그인, `mainClass = 'chiikawa.client.ClientMain'`, `implementation project(':common')`, `run { standardInput = System.in }`(콘솔 입력용) [@ts]
- [X] T007 `.gitignore`에 `build/`, `.gradle/`, `*.class`, `out/`, `.idea/`, `*.iml`을 추가하고, 빈 모듈 상태에서 `./gradlew build`가 성공하는지 확인한다 [@ts]

**Checkpoint**: `./gradlew build` 성공

---

## Phase 2: Foundational (모든 이야기의 기반)

**Purpose**: 통신 규약 코드, 방 상태 기본 틀, 서버·클라이언트의 연결 뼈대를 만든다.

**⚠️ CRITICAL**: 이 단계가 끝나야 사용자 이야기 작업을 시작할 수 있다.

### 시험 먼저

- [X] T008 [P] `common/src/test/java/chiikawa/common/protocol/MessageCodecTest.java`에 시험을 쓴다: contracts/protocol.md의 모든 예시 줄(`HELLO version=1|nickname=태식`, `SELECT character=USAGI`, `READY`, `WELCOME nickname=태식`, `ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:-:WAIT`, `GAME_START ...`, `REJECT request=SELECT|code=CHARACTER_TAKEN|message=이미 선택된 캐릭터입니다`)을 해석→다시 문자열로 만들었을 때 같은지, `\r\n` 줄 끝을 받는지, 모르는 키를 무시하는지, 빈 `players=`가 빈 목록이 되는지, 1024바이트 초과·빈 줄·소문자 종류가 형식 오류인지 [@jy]
- [X] T009 [P] `common/src/test/java/chiikawa/common/protocol/ProtocolTest.java`에 닉네임 규칙 시험을 쓴다: 앞뒤 공백 제거 후 1~12자, 한글·영문·숫자·`_`만 허용. `""`, `" "`, 13자, `a|b`, `a=b`, `a,b`, `a:b`, 줄바꿈 포함은 거절 / `태식`, `ts_01`, 12자는 허용 [@ts]

### 구현

- [X] T010 [P] `common/src/main/java/chiikawa/common/model/Character.java`에 enum `CHIIKAWA`(치이카와, 방어 · 회복), `HACHIWARE`(하치와레, 균형 · 강화), `USAGI`(우사기, 공격 · 연타)를 만든다. 화면 이름·유형 필드와, 대소문자를 구분하지 않고 이름으로 찾는 `fromName(String)`(없으면 `Optional.empty()`)을 둔다 [@ts]
- [X] T011 [P] `common/src/main/java/chiikawa/common/protocol/Protocol.java`에 상수 `VERSION = 1`, `DEFAULT_PORT = 5000`, `MAX_LINE_BYTES = 1024`와 닉네임 검사 `normalizeNickname(String)`(앞뒤 공백 제거 후 1~12자, 한글·영문·숫자·`_`만 → 통과하면 정리된 닉네임, 아니면 `Optional.empty()`)을 만든다 (T009 통과) [@ts]
- [X] T012 [P] `common/src/main/java/chiikawa/common/protocol/MessageType.java`에 enum을 만든다. 클라이언트→서버: `HELLO`, `SELECT`, `READY`, `UNREADY`, `LEAVE` / 서버→클라이언트: `WELCOME`, `ROOM_STATE`, `GAME_START`, `REJECT` [@ts]
- [X] T013 [P] `common/src/main/java/chiikawa/common/protocol/RejectCode.java`에 enum을 만든다. contracts/protocol.md 거절 코드 표의 13개 코드와 각 기본 안내 문구를 그대로 넣는다 (`BAD_FORMAT` "메시지 형식이 올바르지 않습니다" … `NO_CHARACTER` "캐릭터를 먼저 선택하세요") [@ts]
- [X] T014 [P] `common/src/main/java/chiikawa/common/protocol/PlayerEntry.java`에 record `(String nickname, Character character /*null 가능*/, boolean ready)`를 만들고, `닉네임:캐릭터:준비` 형식(캐릭터 없으면 `-`, 준비는 `READY`/`WAIT`)으로 바꾸는 `encode()`, 해석하는 `decode(String)`, 목록을 `,`로 잇고 나누는 `encodeList`/`decodeList`를 둔다 [@ts]
- [X] T015 `common/src/main/java/chiikawa/common/protocol/Message.java`에 record `(MessageType type, Map<String,String> fields)`와 각 메시지를 만드는 정적 메서드(`hello(nickname)`, `select(character)`, `ready()`, `unready()`, `leave()`, `welcome(nickname)`, `roomState(phase, players)`, `gameStart(players)`, `reject(request, code, message)`)를 만든다. 항목 순서를 유지하도록 `LinkedHashMap`을 쓴다 (T012, T014에 의존) [@ts]
- [X] T016 `common/src/main/java/chiikawa/common/protocol/MessageCodec.java`에 `String encode(Message)`와 `Message decode(String line)`(형식 오류 시 `MessageFormatException`)를 만든다. 규칙: `종류` 또는 `종류 키=값|키=값`, 종류와 첫 항목 사이 공백 한 칸, 항목은 `|`로, 키와 값은 첫 번째 `=`로 나눔, 끝의 `\r` 제거, UTF-8 기준 1024바이트 초과는 오류, 모르는 종류는 `UnknownCommandException`. 같은 패키지에 두 예외 클래스도 만든다 (T008 통과) [@jy]
- [X] T017 [P] `server/src/main/java/chiikawa/server/room/RoomPhase.java`에 enum `WAITING`, `IN_GAME`을 만든다 [@ts]
- [X] T018 [P] `server/src/main/java/chiikawa/server/room/Player.java`에 플레이어 상태(`nickname`, `character`(없을 수 있음), `ready`, `joinOrder`)를 만들고 `toEntry()`로 `PlayerEntry`를 돌려준다 [@ts]
- [X] T019 `server/src/main/java/chiikawa/server/room/RoomResult.java`에 처리 결과 타입을 만든다: 거절(`RejectCode`, 연결을 닫을지 여부) 또는 성공(방송할 메시지 목록 — `ROOM_STATE`, 필요하면 이어서 `GAME_START` — 와 요청자 본인에게만 보낼 메시지 목록, 예: `WELCOME`) [@ts]
- [X] T020 `server/src/main/java/chiikawa/server/room/Room.java`에 방의 기본 틀을 만든다: `phase`(처음 `WAITING`), 들어온 순서대로 정렬된 `players`(최대 3명), 현재 상태로 `ROOM_STATE` 메시지를 만드는 `snapshot()`. 요청 처리 메서드(`join`, `select`, `ready`, `unready`, `leave`)는 이 단계에서는 선언만 하고, 각 사용자 이야기에서 채운다 (T017~T019에 의존) [@ts]
- [X] T021 `server/src/main/java/chiikawa/server/ClientSession.java`를 만든다: 소켓 하나당 세션 하나, 보낼 큐(`LinkedBlockingQueue<Message>`), 읽기 스레드(한 줄 읽기 → `MessageCodec.decode` → 게임 루프 작업 큐에 `(세션, 메시지)` 넣기 / 형식 오류는 그 자리에서 `REJECT code=BAD_FORMAT` 또는 `UNKNOWN_COMMAND`를 본인 큐에 넣음 / `readLine()`이 `null`이거나 `IOException`이면 `(세션, 끊김)`을 넣고 종료), 쓰기 스레드(큐에서 꺼내 `encode` 후 `\n`을 붙여 쓰고 `flush`, 실패하면 끊김 처리), `send(Message)`, `closeAfterFlush()`, 입장 후 설정되는 `nickname`. 세션은 `server/src/main/java/chiikawa/server/Connection.java` 인터페이스(`send`, `closeAfterFlush`)를 구현하고, 입장한 닉네임은 GameLoop가 연결별로 관리한다 [@ts]
- [X] T022 `server/src/main/java/chiikawa/server/GameLoop.java`를 만든다: 작업 큐(`LinkedBlockingQueue`)에서 하나씩 꺼내 `Room`의 해당 메서드를 부르고, `RoomResult`가 거절이면 요청자에게만 `REJECT request=<종류>|code=<코드>|message=<기본 문구>`를 보내고(연결을 닫는 코드면 보낸 뒤 닫음), 성공이면 본인용 메시지를 먼저 보내고 방송 메시지를 방에 입장한 모든 세션에 보낸다. 입장한 세션 목록(닉네임 → 세션)은 이 클래스가 관리하고, 게임 스레드에서만 만진다 (T020, T021에 의존) [@ts]
- [X] T023 `server/src/main/java/chiikawa/server/GameServer.java`를 만든다: 생성자에서 포트를 받고(`0`이면 빈 포트 — 시험용), `start()`에서 `ServerSocket`을 열고 게임 루프 스레드와 접속 받기 스레드를 시작, 실제 포트를 돌려주는 `getPort()`, 모든 연결과 스레드를 정리하는 `stop()` (T022에 의존) [@ts]
- [X] T024 `server/src/main/java/chiikawa/server/ServerMain.java`를 만든다: 첫 번째 인자가 있으면 포트로, 없으면 `Protocol.DEFAULT_PORT`(5000). 시작하면 `서버 시작: 포트 5000` 출력 (T023에 의존) [@ts]
- [X] T025 [P] `client/src/main/java/chiikawa/client/RoomView.java`를 만든다: 서버가 보낸 `ROOM_STATE`를 해석해 `phase`, 플레이어 목록(`PlayerEntry`, 순서 유지), 내 닉네임을 보관한다. 클라이언트는 이 값만 보고 화면을 그린다(직접 계산 금지) [@jy]
- [X] T026 `client/src/main/java/chiikawa/client/ServerConnection.java`를 만든다 (화면과 무관한 통신 부분): `connect(host, port)`, `send(Message)`, 받기 스레드가 한 줄씩 `decode`해서 등록된 리스너(`Consumer<Message>`)에 넘김, 연결이 끊기면 끊김 리스너 호출, `close()` (T016에 의존) [@jy]

**Checkpoint**: `./gradlew test` 에서 T008·T009 통과, 서버가 실행되고 접속을 받는다

---

## Phase 3: User Story 1 - 서버 접속과 방 입장 (Priority: P1) 🎯 MVP

**Goal**: 닉네임을 입력해 접속하면 방에 들어가고, 모든 플레이어 화면에 같은 참가자 목록이 보인다. 나가거나 끊기면 목록에서 사라진다.

**Independent Test**: 서버를 켜고 클라이언트 3개를 차례로 접속시켜 세 화면 모두 같은 참가자 목록이 보이는지, 4번째는 거절되는지, 1명을 끄면 나머지 화면에서 사라지는지 확인한다.

### 시험 먼저

- [X] T027 [P] [US1] `server/src/test/java/chiikawa/server/room/RoomTest.java`에 입장·퇴장 시험을 쓴다 (data-model.md "입장 (`HELLO`)" 검사 순서를 그대로): 정상 입장 시 `joinOrder` 1·2·3 부여와 `WELCOME`+`ROOM_STATE` 결과, 버전 다름 `VERSION_MISMATCH`(닫음), 닉네임 규칙 위반 `NICKNAME_INVALID`(유지), 게임 중 `GAME_IN_PROGRESS`(닫음), 4번째 `ROOM_FULL`(닫음), 같은 닉네임 `NICKNAME_TAKEN`(유지), 이미 입장한 연결의 재요청 `ALREADY_JOINED`, 퇴장 시 목록에서 빠지고 남은 사람 `joinOrder`가 1부터 다시 매겨짐, 마지막 사람이 나가면 `phase`가 `WAITING`으로 초기화 [@ts]
- [X] T028 [P] [US1] `server/src/test/java/chiikawa/server/GameServerIntegrationTest.java`에 실제 소켓 시험을 쓴다: `new GameServer(0)`으로 띄우고 소켓 3개로 접속해 `HELLO` → 세 소켓 모두 3명이 담긴 `ROOM_STATE`를 받음, 4번째 소켓은 `REJECT code=ROOM_FULL` 뒤 서버가 연결을 닫음, 1개 소켓을 강제로 닫으면 남은 2개가 2명짜리 `ROOM_STATE`를 받음, 형식이 틀린 줄을 보내면 `BAD_FORMAT`을 받고 다른 소켓에는 영향 없음. 응답 대기는 최대 2초로 제한한다 [@jy]

### 구현

- [X] T029 [US1] `server/src/main/java/chiikawa/server/room/Room.java`의 `join(이미 입장 여부, version, nickname)`을 data-model.md 검사 순서 1~7대로 구현한다. 통과하면 목록 맨 뒤에 추가하고 `joinOrder`를 부여, 결과는 본인에게 `WELCOME nickname=<정리된 닉네임>`, 모두에게 `ROOM_STATE` (T027 통과) [@ts]
- [X] T030 [US1] `server/src/main/java/chiikawa/server/room/Room.java`의 `leave(nickname)`을 구현한다: 목록에서 빼고(캐릭터·준비도 함께 사라짐) 남은 사람 `joinOrder`를 1부터 다시 매김, 방이 비면 `phase = WAITING`, 결과는 모두에게 `ROOM_STATE` [@ts]
- [X] T031 [US1] `server/src/main/java/chiikawa/server/GameLoop.java`에서 `HELLO` 성공 시 세션에 닉네임을 설정하고 입장 세션 목록에 넣고, `LEAVE`와 끊김 시 `Room.leave`를 부른 뒤 세션을 목록에서 빼고 연결을 닫도록 연결한다. 입장 전 세션의 끊김은 방 상태를 바꾸지 않는다 [@ts]
- [X] T032 [US1] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 접속 흐름을 만든다: 닉네임 입력 → `HELLO` 전송 → `WELCOME`이면 입장 완료, `NICKNAME_INVALID`/`NICKNAME_TAKEN`이면 안내를 보여주고 닉네임을 다시 입력, 연결을 닫는 거절이면 안내 후 종료. `ROOM_STATE`를 받을 때마다 참가자 목록을 `P1 태식 [우사기] 준비완료` 형태로 다시 출력. `leave` 명령, `help` 명령. 서버 연결이 끊기면 "서버와 연결이 끊겼습니다" 출력 후 종료 [@jy]
- [X] T033 [US1] `client/src/main/java/chiikawa/client/ClientMain.java`를 만든다: 인자 `<주소> <포트>`(없으면 `localhost`, `5000`), 접속 실패 시 "서버에 연결할 수 없습니다" 출력 후 다시 시도할지 묻기, 성공하면 `ConsoleClient` 시작 (T026, T032에 의존) [@jy]

**Checkpoint**: T027·T028 통과, quickstart.md 시나리오 A의 1번과 B의 4·5번, C의 3·4번 확인

---

## Phase 4: User Story 2 - 캐릭터 선택 (Priority: P2)

**Goal**: 치이카와·하치와레·우사기 중 하나를 고르고, 이미 고른 캐릭터는 다른 사람이 고를 수 없으며, 모두의 화면에 선택이 보인다.

**Independent Test**: 2명이 접속해 한 명이 치이카와를 고른 뒤 다른 한 명이 치이카와를 고르면 거절, 하치와레는 성공하는지 확인한다.

### 시험 먼저

- [X] T034 [P] [US2] `server/src/test/java/chiikawa/server/room/RoomTest.java`에 선택 시험을 추가한다 (data-model.md "캐릭터 선택 (`SELECT`)" 검사 순서를 그대로): 입장 전 `NOT_JOINED`, 게임 중 `GAME_IN_PROGRESS`, 없는 이름 `CHARACTER_INVALID`, 준비 완료 상태 `ALREADY_READY`, 남이 고른 캐릭터 `CHARACTER_TAKEN`, 다른 캐릭터로 바꾸면 이전 캐릭터가 다시 선택 가능, 같은 캐릭터 재선택은 변화 없이 성공, 이름 대소문자 무시(`usagi`) [@ts]
- [X] T035 [P] [US2] `server/src/test/java/chiikawa/server/GameServerIntegrationTest.java`에 동시 선택 시험을 추가한다 (SC-003): 3명 입장 후 세 소켓이 거의 동시에 `SELECT character=USAGI`를 보내는 것을 20번 반복(매번 새 서버 또는 선택 해제 후 반복)하고, 매번 성공 1명·`CHARACTER_TAKEN` 2명이며 마지막 `ROOM_STATE`에 우사기가 정확히 한 번만 있는지 확인한다. 동시에 보내기는 `CountDownLatch`로 맞춘다 [@jy]

### 구현

- [X] T036 [US2] `server/src/main/java/chiikawa/server/room/Room.java`의 `select(nickname, characterName)`을 검사 순서 1~6대로 구현한다. 성공하면 모두에게 `ROOM_STATE` (T034 통과) [@ts]
- [X] T037 [US2] `server/src/main/java/chiikawa/server/GameLoop.java`에서 `SELECT`를 `Room.select`로 연결한다. 입장 전 세션의 요청은 `NOT_JOINED`로 거절한다 (T035 통과) [@ts]
- [X] T038 [US2] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 `select <chiikawa|hachiware|usagi>` 명령을 추가한다. 참가자 목록 아래에 캐릭터별 상태(`치이카와 (방어 · 회복) - 선택 가능` / `- 태식 선택`)를 출력하고, 거절을 받으면 서버가 보낸 `message`를 그대로 보여준다 [@jy]

**Checkpoint**: T034·T035 통과, quickstart.md 시나리오 A의 2번과 B의 1번 확인

---

## Phase 5: User Story 3 - 준비 완료와 게임 시작 (Priority: P3)

**Goal**: 캐릭터를 고른 플레이어가 준비 완료하고, 방에 있는 모두(1~3명)가 준비 완료하면 게임이 시작된다.

**Independent Test**: 2명이 각자 다른 캐릭터를 고른 뒤 한 명만 준비 완료하면 시작되지 않고, 둘 다 준비 완료하면 두 화면에 동시에 "게임 시작"이 나오는지 확인한다. 1명으로도 같은 확인을 한다.

### 시험 먼저

- [X] T039 [P] [US3] `server/src/test/java/chiikawa/server/room/RoomTest.java`에 준비·시작 시험을 추가한다 (data-model.md "준비 완료 / 준비 취소"와 "게임 시작 조건"을 그대로): 캐릭터 없이 `READY` → `NO_CHARACTER`, 입장 전 `NOT_JOINED`, 게임 중 `GAME_IN_PROGRESS`, 일부만 준비 → `WAITING` 유지, 1명·2명·3명 각각 모두 준비 → `IN_GAME`과 결과에 `ROOM_STATE`(phase=IN_GAME) 다음 `GAME_START`, `UNREADY` 후 캐릭터 변경 가능, 같은 상태 반복 요청은 변화 없이 성공, 다른 사람이 모두 준비한 상태에서 준비 안 한 사람이 `leave` → 게임 시작, 게임 시작 후 새 `HELLO` → `GAME_IN_PROGRESS`(닫음) [@ts]
- [X] T040 [P] [US3] `server/src/test/java/chiikawa/server/GameServerIntegrationTest.java`에 시작 시험을 추가한다: 2명 접속 → 각자 선택 → 둘 다 `READY` → 두 소켓 모두 `ROOM_STATE phase=IN_GAME`과 같은 내용의 `GAME_START`를 받음. 1인 시나리오도 같은 확인. 로비에서 한 명이 강제로 끊기는 상황을 10번 반복해 남은 사람이 매번 계속 진행할 수 있는지 확인(SC-005) [@jy]

### 구현

- [X] T041 [US3] `server/src/main/java/chiikawa/server/room/Room.java`의 `ready(nickname)`, `unready(nickname)`을 검사 순서대로 구현한다 (T039 통과) [@ts]
- [X] T042 [US3] `server/src/main/java/chiikawa/server/room/Room.java`에 게임 시작 검사(`phase == WAITING` 이고 플레이어 1명 이상이고 모두 `ready == true`)를 넣고, `join`·`select`·`ready`·`unready`·`leave` 성공 뒤마다 부르게 한다. 조건을 만족하면 `phase = IN_GAME`으로 바꾸고 방송 메시지에 `ROOM_STATE` 다음 `GAME_START players=<목록>`을 붙인다 [@ts]
- [X] T043 [US3] `server/src/main/java/chiikawa/server/GameLoop.java`에서 `READY`, `UNREADY`를 연결한다 (T040 통과) [@ts]
- [X] T044 [US3] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 `ready`, `unready` 명령을 추가하고, `GAME_START`를 받으면 "게임 시작!"과 `P1 태식 - 우사기` 형태의 참가자·캐릭터 목록을 출력한다. 게임 시작 후에는 로비 명령 대신 "다음 기능에서 전투가 시작됩니다" 안내를 보여준다 [@jy]

**Checkpoint**: T039·T040 통과, quickstart.md 시나리오 A 전체, B의 2·3·6번, C의 1·2번, D 확인

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: 여러 이야기에 걸친 마무리

- [X] T045 [P] 서버 로그를 정리한다: `server/src/main/java/chiikawa/server/GameLoop.java`, `ClientSession.java`에서 접속·입장·선택·준비·시작·끊김·거절을 한 줄씩 `System.out`에 출력 (예: `[입장] 태식 (1/3)`, `[거절] 지용 SELECT CHARACTER_TAKEN`) [@ts]
- [X] T046 [P] 저장소 루트 `README.md`를 만든다: 프로젝트 소개 한 줄, 필요 환경(Java 21), `./gradlew test`, 서버·클라이언트 실행 방법, `specs/001-ts-room-lobby/quickstart.md` 링크, 외부 자료 출처 칸(지금은 JUnit 5만 시험용으로 사용, EPL 2.0) [@jy]
- [X] T047 `./gradlew test`로 전체 시험이 통과하는지 확인하고, `specs/001-ts-room-lobby/quickstart.md`의 시나리오 A~D를 터미널 3개로 직접 따라 해 결과를 PR "확인 방법"에 적는다 [@ts @jy]

---

실행 확인 기록: [verification.md](verification.md). 2026-11-03 jy가 Codex에 실행 확인을 위임하여, 별도 서버·콘솔 클라이언트 프로세스로 A~D를 확인했고 전체 163개 시험이 통과했다. 사람 두 명이 터미널에서 함께 수행한 것으로 기록하지 않는다.

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: 바로 시작
- **Foundational (Phase 2)**: Setup 이후. 모든 사용자 이야기를 막는다
- **US1 (Phase 3)**: Foundational 이후
- **US2 (Phase 4)**: Foundational 이후. 시험·확인에 입장이 필요하므로 실제로는 US1 다음에 한다
- **US3 (Phase 5)**: US2 이후 (캐릭터가 있어야 준비 완료 가능)
- **Polish (Phase 6)**: 모든 이야기 이후

### 같은 파일을 고치는 할 일 (동시에 하면 안 됨)

- `Room.java`: T020 → T029 → T030 → T036 → T041 → T042
- `GameLoop.java`: T022 → T031 → T037 → T043 → T045
- `ConsoleClient.java`: T032 → T038 → T044
- `RoomTest.java`: T027 → T034 → T039
- `GameServerIntegrationTest.java`: T028 → T035 → T040

### Within Each User Story

- 시험을 먼저 쓰고 실패하는 것을 확인한 뒤 구현한다
- 방 규칙(`Room`) → 서버 연결(`GameLoop`) → 콘솔 화면(`ConsoleClient`) 순서

---

## Parallel Example

```text
# Phase 1: 모듈 빌드 파일 3개는 동시에
T004 common/build.gradle
T005 server/build.gradle
T006 client/build.gradle

# Phase 2: 공통 모델·상수는 동시에
T010 Character.java
T011 Protocol.java
T012 MessageType.java
T013 RejectCode.java
T014 PlayerEntry.java
T017 RoomPhase.java
T018 Player.java

# Phase 3 (US1): 단위 시험과 통합 시험은 동시에
T027 RoomTest.java (입장·퇴장)
T028 GameServerIntegrationTest.java (3인 접속)
```

---

## Implementation Strategy

### MVP First (User Story 1만)

1. Phase 1 Setup → Phase 2 Foundational
2. Phase 3 US1 (접속·입장)
3. **멈추고 확인**: 터미널 3개로 접속, 4번째 거절, 강제 종료 시 목록 갱신
4. 여기까지 커밋 → 필요하면 PR로 중간 검토

### 단계별 추가 (위 "분담과 진행 순서" 기준)

1. 0단계(ts) → PR → 합치기
2. 1단계: ts·jy가 각자 가지에서 US1 → US2 → US3 순서로 진행, 이야기마다 PR → 서로 검토 → 합치기
3. 2단계: quickstart 전체 확인(ts·jy 함께)

### 커밋 단위 제안 (`<종류>: <내용>`)

- ts: `chore: Gradle 멀티 모듈 프로젝트와 공통 타입 구성` (0단계)
- jy: `feat: 메시지 변환과 클라이언트 통신 뼈대` (T008·T016·T025·T026)
- ts: `feat: 서버 게임 루프와 연결 뼈대` (T017~T024)
- ts / jy: `feat: 서버 접속과 방 입장·퇴장` / `feat: 콘솔 접속 화면과 입장 통합 시험` (US1)
- ts / jy: `feat: 캐릭터 선택과 중복 선택 거절` / `feat: 캐릭터 선택 명령과 동시 선택 시험` (US2)
- ts / jy: `feat: 준비 완료와 게임 시작` / `feat: 준비 명령과 시작 화면, 시작 시험` (US3)
- ts / jy: `chore: 서버 로그 정리` / `docs: README 작성` (마무리)

---

## Notes

- [P] = 다른 파일, 끝나지 않은 할 일에 의존하지 않음
- 모든 시험의 응답 대기는 시간 제한(최대 2초)을 둬서 시험이 멈추지 않게 한다
- 통신 규약(contracts/protocol.md)과 다르게 구현해야 할 이유가 생기면, 구현을 멈추고 문서를 먼저 고친 뒤 jy 확인을 받는다

# Implementation Plan: 접속·방 관리 (ts-room-lobby)

**Branch**: `001-ts-room-lobby` | **Date**: 2026-10-28 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-ts-room-lobby/spec.md`

**설계 담당자**: ts (유태식)

**구현 분담**: ts (유태식) — 서버 / jy (맹지용) — 메시지 변환·클라이언트·통합 시험. 세부 담당은 tasks.md를 따른다.

## Summary

플레이어가 Java 게임 서버에 TCP 소켓으로 접속해 하나뿐인 방(최대 3명)에 들어가고, 캐릭터를 중복 없이 고른 뒤
모두 준비 완료하면 게임이 시작되는 로비 기능을 만든다.

설계의 핵심은 세 가지다.

1. **줄 단위 텍스트 통신 규약**: `종류 키=값|키=값` 형식. 외부 라이브러리 없이 `java.net` 소켓만 쓴다([contracts/protocol.md](contracts/protocol.md)).
2. **게임 스레드 하나가 방 상태를 혼자 바꾼다**: 클라이언트별 읽기·쓰기 스레드는 큐로만 게임 스레드와 주고받는다.
   락이 필요 없고, 동시 선택은 큐에 먼저 들어온 요청이 이긴다.
3. **방 규칙(`Room`)은 네트워크와 분리된 순수 로직**이다. 소켓 없이 단위 시험할 수 있다.

확인은 콘솔 클라이언트로 하고, JavaFX 화면은 다음 기능에서 같은 통신 부분 위에 붙인다.

## Technical Context

**Language/Version**: Java 21 (LTS)

**Primary Dependencies**: 없음 (Java 표준 라이브러리만, `java.net`·`java.util.concurrent`). 시험에서만 JUnit 5

**Storage**: 없음 (모든 상태는 서버 메모리에만 둔다)

**Testing**: JUnit 5 — `Room`·`MessageCodec` 단위 시험, 실제 소켓을 쓰는 서버 통합 시험

**Target Platform**: Windows 10/11 (ts·jy 개발 환경), 같은 컴퓨터 또는 같은 네트워크(실습실)

**Project Type**: 데스크톱 클라이언트–서버 게임 (Gradle 멀티 모듈: `common`, `server`, `client`)

**Performance Goals**: 상태 변경이 다른 플레이어 화면에 1초 안에 반영(SC-002). 3명 규모라 실제로는 수십 ms 이내 예상

**Constraints**: 통신 라이브러리 사용 금지(원칙 II), 서버 권위(원칙 I), 한 줄 1024바이트 이하

**Scale/Scope**: 서버 1대, 방 1개, 동시 접속 최대 3명(+거절받는 추가 접속)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| 원칙 | 확인 | 근거 |
|---|---|---|
| I. 서버가 게임 상태의 유일한 기준 | ✅ 통과 | 방 상태는 서버 게임 스레드만 바꾼다. 클라이언트는 요청만 보내고 `ROOM_STATE`를 그대로 그린다 |
| II. Java TCP 소켓 직접 구현 | ✅ 통과 | `ServerSocket`/`Socket` + `BufferedReader`/`Writer`. 통신 라이브러리 없음. 규약은 `contracts/protocol.md`에 문서화 |
| III. 서버의 턴 검증 | ✅ 통과 (해당 부분) | 턴은 다음 기능 범위. 대신 모든 요청을 서버가 검사하고 거절 코드를 요청자에게만 보낸다. 상태 변경은 모두에게 방송 |
| IV. 1~3인 모두 지원 | ✅ 통과 | 1명부터 시작 가능, 3명 초과 거절, 캐릭터 중복 불가, 모두 준비 완료해야 시작 |
| V. 동시성 안전 | ✅ 통과 | 단일 게임 스레드 + `BlockingQueue`. 클라이언트별 쓰기 스레드로 느린 클라이언트가 전체를 막지 않는다 |
| VI. 우선순위 순서대로 단계 개발 | ✅ 통과 | 개발 순서 1단계. 하트비트·재접속 복구·JavaFX 화면은 필요해질 때로 미룬다 |
| 추가 제약: 화면과 로직 분리 | ✅ 통과 | 클라이언트 통신(`ServerConnection`)과 화면(콘솔, 나중에 JavaFX) 분리 |
| 협업 규칙 | ✅ 통과 | 기능 이름 `001-ts-...`, 통신 규약 변경 시 ts·jy 확인 |

**설계 후 다시 확인 (Phase 1 이후)**: 위 판단은 data-model.md, contracts/protocol.md 작성 후에도 그대로다. 위반 없음.

## Project Structure

### Documentation (this feature)

```text
specs/001-ts-room-lobby/
├── spec.md              # 명세
├── plan.md              # 이 문서
├── research.md          # 기술 선택과 이유
├── data-model.md        # 플레이어·방 상태와 규칙
├── quickstart.md        # 확인 방법
├── contracts/
│   └── protocol.md      # 통신 규약 v1
├── checklists/
│   └── requirements.md  # 명세 품질 검사
└── tasks.md             # 다음 단계(/speckit-tasks)에서 생성
```

### Source Code (repository root)

```text
settings.gradle                 # 모듈 3개 등록
build.gradle                    # 공통 설정 (Java 21, JUnit 5)
gradlew, gradlew.bat, gradle/   # Gradle Wrapper

common/                         # 서버·클라이언트가 같이 쓰는 코드
└── src/
    ├── main/java/chiikawa/common/
    │   ├── model/Character.java          # 치이카와·하치와레·우사기
    │   └── protocol/
    │       ├── Message.java              # 종류 + 항목(키=값)
    │       ├── MessageCodec.java         # 한 줄 ↔ Message 변환
    │       ├── MessageType.java          # HELLO, SELECT, ROOM_STATE ...
    │       ├── RejectCode.java           # 거절 코드와 기본 안내 문구
    │       ├── PlayerEntry.java          # players 목록의 한 칸 (닉네임:캐릭터:준비)
    │       └── Protocol.java             # 버전, 기본 포트, 최대 줄 길이, 닉네임 규칙
    └── test/java/chiikawa/common/protocol/
        └── MessageCodecTest.java

server/
└── src/
    ├── main/java/chiikawa/server/
    │   ├── ServerMain.java               # 실행 진입점 (포트 인자)
    │   ├── GameServer.java               # 접속 받기, 세션 생성, 게임 스레드 시작
    │   ├── GameLoop.java                 # 작업 큐를 하나씩 처리하는 게임 스레드
    │   ├── ClientSession.java            # 소켓 + 읽기 스레드 + 쓰기 스레드 + 보낼 큐
    │   └── room/
    │       ├── Room.java                 # 입장·선택·준비·나가기 규칙 (순수 로직)
    │       ├── Player.java
    │       ├── RoomPhase.java            # WAITING, IN_GAME
    │       └── RoomResult.java           # 처리 결과: 거절 또는 보낼 알림 목록
    └── test/java/chiikawa/server/
        ├── room/RoomTest.java
        └── GameServerIntegrationTest.java

client/
└── src/
    └── main/java/chiikawa/client/
        ├── ClientMain.java               # 실행 진입점 (주소, 포트 인자)
        ├── ServerConnection.java         # 접속, 보내기, 받기 스레드, 이벤트 전달 (화면과 무관)
        ├── RoomView.java                 # 받은 ROOM_STATE를 보관
        └── console/ConsoleClient.java    # 확인용 콘솔 화면 (나중에 JavaFX로 교체)
```

**Structure Decision**: Gradle 멀티 모듈 3개로 나눈다.

- `common`은 통신 규약과 캐릭터 정의만 가진다. 서버와 클라이언트가 같은 코드로 메시지를 읽고 쓰므로 형식이 어긋나지 않는다.
- `server`의 `room` 패키지는 소켓을 전혀 모른다. `GameLoop`가 요청을 `Room`에 넘기고, 결과(`RoomResult`)를 세션들에 보낸다.
- `client`는 `ServerConnection`(통신)과 `console`(화면)을 나눈다. 다음 기능에서 `javafx` 패키지를 추가해 화면만 바꾼다.

## 동작 흐름

```text
[클라이언트]                    [서버]
                         ┌─ ClientSession A ─┐
ServerConnection ──줄──▶ │ 읽기 스레드 ─────────┼──▶ 작업 큐 ──▶ GameLoop(게임 스레드)
                 ◀──줄── │ 쓰기 스레드 ◀ 보낼 큐 ◀─┼──────────────── │   │
                         └───────────────────┘                  │   ▼
                         ClientSession B, C 도 같은 구조        Room (순수 규칙)
```

1. 읽기 스레드는 한 줄을 읽어 `MessageCodec`으로 해석한 뒤 `(세션, 메시지)`를 작업 큐에 넣는다. 형식이 틀리면 바로 `BAD_FORMAT`.
2. 연결이 끊기면 읽기 스레드가 `(세션, 끊김)`을 작업 큐에 넣고 끝난다.
3. 게임 스레드는 작업을 하나씩 꺼내 `Room`에 맡기고, 결과에 따라 요청자에게 `REJECT`, 또는 모두에게 `ROOM_STATE`(+`GAME_START`)를 각 세션의 보낼 큐에 넣는다.
4. 쓰기 스레드는 보낼 큐에서 꺼내 소켓에 쓴다. 쓰기 실패는 끊김으로 처리한다.

## Complexity Tracking

규칙 위반이 없어 기록할 내용이 없다.

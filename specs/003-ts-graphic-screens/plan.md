# Implementation Plan: 그래픽 화면 (ts-graphic-screens)

**Branch**: `feature/ts-graphic-plan` | **Date**: 2026-11-06 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/003-ts-graphic-screens/spec.md`

**설계 담당자**: ts (유태식)

## Summary

콘솔 대신 JavaFX 창으로 접속부터 결과까지 플레이할 수 있게 한다. 서버와 통신 규약은 손대지 않는다.

설계의 핵심은 001·002의 클라이언트 부품 위에 화면만 얹는 것이다.

1. **상태는 그대로**: 서버 상태 보관은 `RoomView`·`BattleView`, 연결은 `ServerConnection`을 그대로 쓴다.
2. **판단과 그리기를 나눈다**: 무엇을 보여 줄지(화면 전환, 카드 흐림·사용 가능, 대상 후보, 변화량, 알림, 기록 문장)는 JavaFX를 모르는 클래스가 정하고 JUnit으로 시험한다. JavaFX 클래스는 그리기만 한다.
3. **스레드 규칙**: 받은 메시지는 화면 스레드로 넘겨 처리하고, 보내기는 별도 스레드에서 한다. 창이 멈추지 않는다.
4. **그림은 없어도 된다**: 그림이 없으면 이름 글자로 대신 보여, 그림을 모으는 일과 화면 개발이 서로를 막지 않는다.

## Technical Context

**Language/Version**: Java 21 (LTS) — 001·002와 같음

**Primary Dependencies**: OpenJFX 21.0.5 (`javafx.controls`), Gradle 플러그인 `org.openjfx.javafxplugin` 0.1.0 — `client` 모듈에만. 시험은 JUnit 5 그대로. 근거와 확인 기록은 [research.md](research.md) 1·2번

**Storage**: 없음. 그림 파일은 `client` 자원으로 포함

**Testing**: JUnit 5 — 화면 판단 클래스와 `BattleLogText` 단위 시험, 가짜 연결로 메시지 → 화면 상태 흐름 시험. 창 실행은 [quickstart.md](quickstart.md)로 사람이 확인

**Target Platform**: Windows 10/11 데스크톱

**Project Type**: 데스크톱 클라이언트–서버 게임 (Gradle 멀티 모듈 `common`, `server`, `client`) — 모듈은 늘리지 않음

**Performance Goals**: 다른 사람 행동이 1초 안에 보임(SC-003), 창이 1초 넘게 멈추지 않음(SC-007)

**Constraints**: 통신 규약·서버 규칙 변경 없음(SC-010), 클라이언트는 상태를 계산하지 않음(원칙 I), 화면과 로직 분리, 최소 창 1280×720(SC-006), 외부 자료 출처 기록(SC-011)

**Scale/Scope**: 화면 4개, 플레이어 1~3명, 카드 13종 그림, 캐릭터 3종·몬스터 1종 그림

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| 원칙 | 확인 | 근거 |
|---|---|---|
| I. 서버가 게임 상태의 유일한 기준 | ✅ 통과 | 화면은 `RoomView`·`BattleView` 값만 그린다. 카드 흐림은 안내일 뿐 요청을 막지 않고, 변화량은 받은 상태끼리의 차이로만 계산한다 |
| II. Java TCP 소켓 직접 구현 | ✅ 통과 | `ServerConnection`을 그대로 쓴다. JavaFX는 화면 라이브러리이고 통신을 대신하지 않는다 |
| III. 서버의 턴 검증 | ✅ 통과 | 차례가 아니면 버튼을 비활성으로 보이지만, 판단은 여전히 서버 거절 코드로 한다 |
| IV. 1~3인 모두 지원 | ✅ 통과 | 플레이어 칸 1~3개, 시나리오 A·B·C가 1·2·3인을 확인 |
| V. 동시성 안전 | ✅ 통과 | 화면 상태는 화면 스레드만 바꾼다. 읽기 스레드는 `Platform.runLater`로 넘기기만 한다 |
| VI. 우선순위 순서대로 단계 개발 | ✅ 통과 (기록) | 002는 실제로 띄워 확인할 수 있는 상태다. 002 T047의 밸런스만 사용자 결정(2026-11-04)으로 이 기능 뒤에 한다 |
| 추가 제약: 화면과 로직 분리 | ✅ 통과 | 판단 클래스는 JavaFX를 모르고 JUnit으로 시험한다(research 6번) |
| 추가 제약: 외부 자료 | ✅ 통과 | OpenJFX 라이선스·출처를 README에 기록한다. 원작 이미지는 교수님이 학습용 사용을 확인했고(2026-11-06), 출처·권리자를 `images/SOURCES.md`에 기록한다. 출처를 적을 수 없는 그림은 넣지 않는다 |
| 비상업 프로젝트 | ✅ 통과 | 판매·유료 배포 없음. 저장소는 비공개로 유지한다(research 9번) |
| 협업 규칙 | ✅ 통과 | 통신 규약 변경 없음. 분담은 아래와 tasks.md에서 |

**설계 후 다시 확인 (Phase 1 이후)**: data-model.md, contracts/screens.md 작성 후에도 위 판단은 그대로다. 위반 없음.

## Project Structure

### Documentation (this feature)

```text
specs/003-ts-graphic-screens/
├── spec.md
├── plan.md              # 이 문서
├── research.md          # 기술 결정과 확인 기록
├── data-model.md        # 화면 쪽 상태
├── quickstart.md        # 확인 방법
├── contracts/
│   └── screens.md       # 화면별 요소와 조작 → 메시지
└── checklists/
    └── requirements.md
```

### Source Code (repository root)

```text
client/
├── build.gradle                         # (수정) JavaFX 플러그인, 시작 클래스
├── src/main/java/chiikawa/client/
│   ├── BattleLogText.java               # (새로) ConsoleClient에서 옮긴 기록 문장
│   ├── console/ConsoleClient.java       # (수정) BattleLogText 사용
│   └── window/                          # (새로) 그래픽 화면
│       ├── ScreenState.java             # 판단 (JavaFX 모름)
│       ├── CardChoice.java              # 판단
│       ├── TargetSelection.java         # 판단
│       ├── Notice.java                  # 판단
│       ├── StateChange.java             # 판단: 두 상태의 차이
│       ├── GameSession.java             # 판단: 메시지 → 화면 상태, 조작 → 메시지
│       ├── Outbox.java                  # 판단: 보내기 길 (시험에서는 가짜)
│       ├── ConnectionOutbox.java        # 보내기 스레드와 Platform.runLater 다리
│       ├── ImagePaths.java              # 판단: 키 → 그림 경로
│       ├── GameWindowMain.java          # 시작 클래스 (research 2번)
│       ├── GameWindow.java              # JavaFX Application, 화면 전환
│       ├── ImageCatalog.java            # JavaFX Image 읽기와 대체 표시
│       ├── ConnectPane.java             # 접속 화면
│       ├── LobbyPane.java               # 로비 화면
│       ├── BattlePane.java              # 전투 화면
│       ├── HandPane.java                # 손패와 대상 고르기
│       ├── EffectLayer.java             # 움직임
│       └── ResultPane.java              # 결과 화면
├── src/main/resources/
│   ├── window/game.css                  # 글꼴과 색
│   └── images/                          # 그림 + SOURCES.md
└── src/test/java/chiikawa/client/
    ├── BattleLogTextTest.java
    └── window/                          # 판단 클래스 시험
run-game.bat                             # (새로) 설치본으로 창 실행
```

**Structure Decision**: 모듈은 늘리지 않고 `client`에 `window` 패키지를 더한다. 판단 클래스와 JavaFX 클래스는 같은 패키지에 두되, 판단 클래스는 `javafx`를 가져오지 않는다. 이 규칙은 시험 하나로 확인한다(판단 클래스의 소스에 `import javafx`가 없음).

## 동작 흐름

```text
읽기 스레드 ──메시지──▶ Platform.runLater ──▶ GameSession.accept(message)
                                                   │ RoomView·BattleView 갱신
                                                   │ ScreenState, Notice, TargetSelection, StateChange 계산
                                                   ▼
                                              각 Pane이 다시 그림 (화면 스레드)

버튼 누름 ──▶ GameSession이 보낼 메시지 결정 ──▶ 보내기 스레드 ──▶ ServerConnection.send
```

1. 접속 버튼 → 보내기 스레드에서 `connect` 후 `HELLO`. 실패하면 화면 스레드로 알림.
2. `WELCOME` → 로비, `ROOM_STATE`마다 로비를 다시 그림.
3. 첫 `BATTLE_STATE` → 전투 화면. 이후 `BATTLE_STATE`마다 이전 상태와 비교해 `StateChange`를 만들고 움직임을 보여 준다.
4. `BATTLE_END` → 결과 화면.
5. 나가기·창 닫기 → `LEAVE` 후 연결 닫기. 연결 끊김 → 알림 후 접속 화면.

## 분담 (ts 추천, jy 확인 필요)

002에서 jy가 `BattleView`와 콘솔 전투 화면을 만들었으므로 전투 화면을 jy가, 바탕과 앞뒤 화면을 ts가 맡는다.

| 담당 | 맡는 것 |
|---|---|
| ts | JavaFX 설정과 `run-game.bat`, `GameWindow`·`GameWindowMain`, `GameSession`·`ScreenState`·`Notice`, 접속·로비·결과 화면, `ImagePaths`·`ImageCatalog`, 그림 모으기와 `SOURCES.md`, README |
| jy | `BattleLogText` 옮기기, `CardChoice`·`TargetSelection`·`StateChange`, 전투·손패 화면, 움직임 |
| 함께 | quickstart 시나리오 A~E, 그다음 002 T047 밸런스 |

- 서로의 판단 클래스 시험은 상대가 검토한다.
- ts의 바탕 작업(JavaFX 설정, `GameSession`, 화면 전환)이 먼저 합쳐져야 jy가 전투 화면을 붙일 수 있다. jy는 그동안 JavaFX가 필요 없는 `BattleLogText`·`CardChoice`·`TargetSelection`·`StateChange`부터 한다.

## 정해야 할 것

| 결정 | 선택지 | ts 추천 |
|---|---|---|
| 원작 이미지 허용 | 교수님 확인 | **확인 완료.** 학습용이라 사용 가능(2026-11-06, ts 전달) |
| 이미지를 저장소에 넣기 | 넣기 / 각자 받기 | **넣기.** 저장소가 비공개이고 두 사람 화면이 같아야 한다. 공개하기 전에는 이미지를 뺀다 |
| 분담 | 위 표 | jy 확인 |

## Complexity Tracking

규칙 위반이 없어 기록할 내용이 없다.

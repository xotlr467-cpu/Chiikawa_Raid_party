# Implementation Plan: 지도 따라 토벌하기 (ts-map-run)

**Branch**: `feature/ts-map-run-plan` | **Date**: 2026-11-07 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/004-ts-map-run/spec.md`

**설계 담당자**: ts (유태식)

## Summary

한 판을 "몬스터 하나와 전투 한 번"에서 "5층 지도를 투표로 따라가며 전투·휴식·강화를 거쳐 최종보스까지"로 바꾼다.

1. **판 단위 클래스 `Run`**: 지도, 플레이어 HP·덱, 투표, 보상을 맡는다. 전투 칸마다 지금의 `Battle`을 새로 만들어 쓴다(research 1·2번).
2. **규약 v2**: 지도·판 상태·선택지·판 기록 메시지와 `VOTE`·`CHOOSE` 요청을 더하고 버전을 2로 올린다([contracts/run-protocol.md](contracts/run-protocol.md)).
3. **공통 정의 확장**: 몬스터 4종과 행동, 새 카드 6종, 카드 강화 규칙을 `common`에 둔다([data-model.md](data-model.md) 3·4번).
4. **화면**: 콘솔에 지도·투표·선택 명령, 창에 지도 화면과 선택 화면을 더한다. 둘 다 새 `RunView` 값만 그린다.
5. **밸런스**: 자동 플레이 측정 도구로 수치를 맞추고 002 T047과 003 T035를 함께 끝낸다.

## Technical Context

**Language/Version**: Java 21 (LTS) — 001~003과 같음

**Primary Dependencies**: 새 의존성 없음. 창은 003의 OpenJFX 21.0.5 그대로

**Storage**: 없음. 판 상태는 서버 메모리에만 있고 판이 끝나면 사라짐

**Testing**: JUnit 5 — `RunMap`(시드 100개), `Run`(투표·보상·휴식·강화·전투 이어가기·끊김), 강화 효과, 몬스터 행동, 새 메시지, `RunView`, 창 판단 클래스. 실제 실행은 [quickstart.md](quickstart.md)

**Target Platform**: Windows 10/11 (서버·콘솔은 Java가 되는 곳이면 됨)

**Project Type**: 데스크톱 클라이언트–서버 게임 (Gradle 멀티 모듈 `common`, `server`, `client`) — 모듈은 늘리지 않음

**Performance Goals**: 투표·이동·선택 결과가 모든 화면에 1초 안에(SC-004). 한 판 15~30라운드(SC-006)

**Constraints**: 서버가 모든 판 상태를 정함(원칙 I), 게임 스레드 하나(원칙 V), 메시지 한 줄 1024바이트(지도 약 400바이트), 1~3인(원칙 IV)

**Scale/Scope**: 지도 칸 최대 11개, 몬스터 4종, 카드 19종(새 6종), 새 메시지 6종, 새 거절 코드 5개

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| 원칙 | 확인 | 근거 |
|---|---|---|
| I. 서버가 게임 상태의 유일한 기준 | ✅ 통과 | 지도, 투표 결과, 보상 후보, 강화, 회복은 `Run`만 정한다. 클라이언트는 `RunView`에 받은 값만 둔다 |
| II. Java TCP 소켓 직접 구현 | ✅ 통과 | 같은 줄 단위 규약에 메시지를 더할 뿐이다. 규약 문서를 먼저 합의한다 |
| III. 서버의 턴 검증 | ✅ 통과 | 전투 안은 002 그대로. 투표·선택도 서버가 단계·대상을 검사하고 거절 코드로 답한다 |
| IV. 1~3인 모두 지원 | ✅ 통과 | 몬스터 HP는 인원별, 투표·선택은 연결된 사람 수로 정한다. quickstart A·B·C가 1·2·3인 |
| V. 동시성 안전 | ✅ 통과 | `Run`은 순수 로직이고 `GameLoop` 한 스레드에서만 부른다. 마감도 지금 타이머 하나와 번호로 처리한다(research 4번) |
| VI. 우선순위 순서대로 단계 개발 | ⚠️ 기록 | 003의 T032(그림)·T034(최종 확인)가 남았다. 그림은 사람이 모으는 중이라 기다리지 않고, T034는 004 화면까지 포함해 한 번에 확인한다. 003 T035(밸런스)와 002 T047은 이 기능 US5로 옮긴다(사용자 결정 2026-11-07) |
| 추가 제약: 화면과 로직 분리 | ✅ 통과 | `RunView`와 창 판단 클래스는 JavaFX를 모른다. 003 `WindowRulesTest`에 새 판단 클래스를 더한다 |
| 추가 제약: 외부 자료 | ✅ 통과 | 몬스터 그림은 003과 같은 규칙(교수님 확인, `SOURCES.md`). 장르만 참고하고 다른 게임의 이름·그림·카드는 쓰지 않는다 |
| 협업 규칙 | ✅ 통과 (조건) | 규약 변경은 첫 PR(규약과 공통 정의)에서 jy 승인 뒤 구현한다 |

**설계 후 다시 확인 (Phase 1 이후)**: data-model·contracts 작성 후에도 위 판단은 그대로다. VI은 위 기록대로 진행한다.

## Project Structure

### Documentation (this feature)

```text
specs/004-ts-map-run/
├── spec.md
├── plan.md              # 이 문서
├── research.md          # 기술 결정
├── data-model.md        # 판 상태, 지도, 카드·몬스터 정의와 시작 수치
├── quickstart.md        # 확인 방법
├── contracts/
│   └── run-protocol.md  # 규약 v2 추가분
└── checklists/
    └── requirements.md
```

### Source Code (repository root)

```text
common/src/main/java/chiikawa/common/
├── model/
│   ├── CardKind.java            # (수정) 새 카드 6종, 강화 효과, 캐릭터별 카드 묶음
│   ├── CardRef.java             # (새로) 카드 종류 + 강화 여부, "KONG+" 읽고 쓰기
│   ├── MonsterKind.java         # (새로) 몬스터 4종
│   ├── MonsterAction.java       # (수정) 행동 10종, 효과·수치
│   └── NodeKind.java            # (새로) 칸 종류
└── protocol/
    ├── MessageType.java         # (수정) VOTE, CHOOSE, RUN_MAP, RUN_STATE, CHOICES, RUN_LOG
    ├── RejectCode.java          # (수정) 새 거절 코드 5개
    ├── Protocol.java            # (수정) VERSION = 2
    ├── Message.java             # (수정) 새 메시지 만들기
    ├── BattleEntries.java       # (수정) HandCard가 CardRef 사용
    └── RunEntries.java          # (새로) 지도 칸·길, 투표, 선택지 목록 형식

server/src/main/java/chiikawa/server/
├── GameLoop.java                # (수정) battle → run, 새 요청, 마감 타이머 일반화
├── battle/
│   ├── Battle.java              # (수정) Seat·MonsterKind로 시작, 결과 돌려주기
│   ├── Seat.java                # (새로) 전투 시작값
│   ├── Monster.java             # (수정) MonsterKind 기반
│   ├── Card.java                # (수정) CardRef 사용
│   └── EffectResolver.java      # (수정) 강화 효과 적용
└── run/                         # (새로)
    ├── Run.java                 # 한 판: 단계, 투표, 보상, 휴식, 강화, 전투 이어가기
    ├── RunResult.java           # Accepted(보낼 메시지)/Rejected(코드)
    ├── RunMap.java              # 지도와 만들기
    ├── RunPlayer.java           # 판 동안의 HP·덱
    └── Rewards.java             # 보상 후보 고르기

client/src/main/java/chiikawa/client/
├── RunView.java                 # (새로) 받은 판 상태
├── RunLogText.java              # (새로) RUN_LOG 문장 (콘솔·창 공통)
├── BattleView.java              # (수정) monsterKind, CardRef
├── console/ConsoleClient.java   # (수정) map, vote, pick 명령과 출력
└── window/
    ├── ScreenState.java         # (수정) MAP, CHOICE 추가, RESULT 기준 변경
    ├── GameSession.java         # (수정) RunView, vote/choose 조작
    ├── MapLayout.java           # (새로) 판단: 칸 위치·선택 가능·투표 표시
    ├── MapPane.java             # (새로) 지도 화면
    ├── ChoicePane.java          # (새로) 보상·강화 화면
    ├── ImagePaths.java          # (수정) 몬스터 종류별 그림
    ├── BattlePane.java          # (수정) 층·칸 종류·몬스터 그림
    └── ResultPane.java          # (수정) 진 층, 지나온 길, 총 라운드

tools/verification/RunBalance.java   # (새로) 자동 플레이 밸런스 측정
```

**Structure Decision**: 모듈은 늘리지 않는다. 서버에 `run` 패키지를 더하고 `battle`은 시작값만 바꾼다. 클라이언트는 `RunView`를 콘솔과 창이 함께 쓴다.

## 동작 흐름

```text
GAME_START ─▶ Run 생성(지도 만들기) ─▶ RUN_MAP, RUN_STATE(VOTE)
VOTE ─▶ Run.vote ─▶ 모두 투표/20초 ─▶ 칸 결정
   전투 칸 ─▶ new Battle(seats, monster) ─▶ PLAY/END_TURN은 Run이 Battle에 넘김
              └ 승리 ─▶ 부활 ─▶ REWARD(CHOICES) ─▶ CHOOSE/30초 ─▶ 다음 칸
              └ 패배 ─▶ DEFEAT
   휴식 칸 ─▶ 회복 ─▶ 다음 칸
   강화 칸 ─▶ UPGRADE(CHOICES) ─▶ CHOOSE/30초 ─▶ 다음 칸
최종보스 승리 ─▶ VICTORY
```

- `GameLoop`는 `run.timerSeq()`가 바뀌면 `run.timerLimitMs()`로 타이머를 다시 맞추고, 시간 초과를 `run.timeout(seq)`로 넘긴다.
- `RunResult.Accepted`는 "모두에게"와 "사람별" 메시지를 보낼 순서대로 담는다. `GameLoop`는 그 순서대로 보내기만 한다(규약 "보내는 순서").

## 분담 (ts 추천, jy 확인 필요)

| 담당 | 맡는 것 |
|---|---|
| ts | 규약 v2 문서와 `common` 정의, 서버 `run` 패키지와 `Battle`·`GameLoop` 수정, `RunView`·`RunLogText`, 콘솔 명령, 밸런스 측정 도구 |
| jy | 창: `ScreenState`·`GameSession` 변경, `MapLayout`·`MapPane`, `ChoicePane`, `BattlePane`·`ResultPane` 변경, 몬스터 그림 표시 |
| 함께 | 규약 합의(첫 PR), quickstart 시나리오, US5 밸런스 수치 결정, 003 T034 최종 확인 |

- ts의 서버·`RunView`가 먼저 합쳐져야 jy가 창을 붙일 수 있다. jy는 그동안 `MapLayout`(판단 클래스)을 `RunView` 모양만 보고 먼저 만들 수 있다.

## PR 나누기

| 순서 | PR | 이야기 | 담당 |
|---|---|---|---|
| 1 | `docs: 규약 v2` + `feat: 공통 정의(카드·몬스터·칸·메시지)` | 기반 | ts (jy 승인 필수) |
| 2 | `feat: 지도와 투표, 전투 칸 이어가기` (서버 + 콘솔) | US1 | ts |
| 3 | `feat: 전투 보상` (서버 + 콘솔) | US2 | ts |
| 4 | `feat: 휴식과 강화 칸` (서버 + 콘솔) | US3 | ts |
| 5 | `feat: 창 지도·선택 화면` | US4 | jy |
| 6 | `test: 밸런스 측정과 수치 조정` | US5 | 함께 |

## 정해야 할 것

| 결정 | 선택지 | ts 추천 |
|---|---|---|
| 규약 버전 | 1 유지 / 2로 올림 | **2로 올림** (research 3번) |
| 새 카드 6종과 이름 | data-model 3번 | jy 의견 받기 |
| 몬스터 시작 수치 | data-model 4번 | 시작값으로 두고 US5에서 측정 |
| 분담 | 위 표 | jy 확인 |

## Complexity Tracking

| 위반 | 필요한 이유 | 더 단순한 방법을 안 쓴 이유 |
|---|---|---|
| 원칙 VI: 003 T032·T034가 남은 채 시작 | 그림은 사람이 모으는 중이라 개발과 상관없이 늦어질 수 있다. 사용자가 다음 기능을 먼저 하기로 했다(2026-11-07) | 003을 기다리면 그림이 올 때까지 개발이 멈춘다. 그림이 없어도 이름 글자로 동작하므로(003 FR-025) 진행에 문제가 없다 |

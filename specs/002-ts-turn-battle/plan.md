# Implementation Plan: 턴 관리와 카드 전투 (ts-turn-battle)

**Branch**: `feature/ts-turn-battle-plan` | **Date**: 2026-10-28 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-ts-turn-battle/spec.md`

**설계 담당자**: ts (유태식)

## Summary

001에서 모두 준비 완료해 게임이 시작되면 바로 전투가 열리고, 들어온 순서대로 플레이어가 카드를 쓰고 몬스터가 행동하다가
승리 또는 패배로 끝나는 기능을 만든다.

설계의 핵심은 001 구조를 그대로 늘리는 것이다.

1. **전투 규칙은 서버의 순수 로직(`server/battle`)**: 소켓·스레드·시간을 모른다. 무작위는 생성자로 받아 시험에서 고정한다.
2. **카드 정의는 `common`에 데이터로, 효과 적용은 서버에만**: 클라이언트는 이름·설명을 보여주기만 한다(원칙 I).
3. **60초 타이머는 "게임 스레드 큐에 넣기"만 한다**: 상태는 여전히 게임 스레드 하나만 바꾼다(원칙 V). 턴 번호로 지난 타이머를 무시한다.
4. **통신 규약은 종류만 추가**(`PLAY`, `END_TURN`, `BATTLE_STATE`, `HAND`, `BATTLE_LOG`, `BATTLE_END`): 형식과 `version=1`은 그대로([contracts/battle-protocol.md](contracts/battle-protocol.md)).

전투 화면은 **콘솔 먼저**로 정했다(PR #14, [research.md](research.md) 10번). JavaFX로 옮기기 쉽도록 화면과 무관한 `BattleView`를 둔다.

## Technical Context

**Language/Version**: Java 21 (LTS) — 001과 같음

**Primary Dependencies**: 없음 (Java 표준 라이브러리만, `java.util.concurrent`의 `ScheduledExecutorService` 추가 사용). 시험에서만 JUnit 5.
JavaFX는 이번에 쓰지 않는다(콘솔 먼저, 별도 기능에서)

**Storage**: 없음 (전투 상태는 서버 메모리에만)

**Testing**: JUnit 5 — `Battle` 단위 시험(고정 시드), 타이머 시험(가짜 타이머), `MessageCodec` 시험, 실제 소켓 통합 시험

**Target Platform**: Windows 10/11, 같은 컴퓨터 또는 같은 네트워크 — 001과 같음

**Project Type**: 데스크톱 클라이언트–서버 게임 (Gradle 멀티 모듈 `common`, `server`, `client`) — 001과 같음

**Performance Goals**: 카드 사용·턴 종료 결과가 모든 화면에 1초 안에(SC-002), 시간 초과 후 1초 안에 다음 차례(SC-008)

**Constraints**: 통신 라이브러리 금지(원칙 II), 서버 권위(원칙 I), 한 줄 1024바이트(3인 `BATTLE_STATE` 약 300바이트로 여유 있음)

**Scale/Scope**: 방 1개, 플레이어 1~3명, 몬스터 1마리, 카드 13종, 전투 1판

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| 원칙 | 확인 | 근거 |
|---|---|---|
| I. 서버가 게임 상태의 유일한 기준 | ✅ 통과 | HP·기력·카드 효과·몬스터 행동·승패는 `server/battle`만 계산. 클라이언트는 `BATTLE_STATE`/`HAND`를 그대로 보여주고, `common`의 카드 정의는 이름·설명 표시에만 쓴다 |
| II. Java TCP 소켓 직접 구현 | ✅ 통과 | 001 소켓 세션을 그대로 쓴다. 새 메시지 종류는 `contracts/battle-protocol.md`에 문서화 |
| III. 서버의 턴 검증 | ✅ 통과 | 차례가 아닌 요청 `NOT_YOUR_TURN` 등 6개 거절 코드, 검사 순서를 data-model.md에 고정. 상태가 바뀌면 모두에게 전체 상태 |
| IV. 1~3인 모두 지원 | ✅ 통과 | 몬스터 HP를 인원별로(45/80/110), 쓰러진·끊긴 사람 차례는 건너뜀. SC-001이 1·2·3인을 모두 확인 |
| V. 동시성 안전 | ✅ 통과 | 전투 상태는 게임 스레드만 바꾼다. 타이머 스레드는 큐에 작업을 넣기만 하고, 턴 번호로 지난 타이머를 무시 |
| VI. 우선순위 순서대로 단계 개발 | ✅ 통과 (조건) | 001 확인(T047)이 끝난 뒤 구현을 시작한다. 다시 들어오기·몬스터 여러 마리·보상은 범위 밖 |
| 추가 제약: 화면과 로직 분리 | ✅ 통과 | 클라이언트에 화면과 무관한 `BattleView`. 화면은 그 위에 |
| 추가 제약: 외부 자료 | ✅ 통과 | 콘솔 먼저로 정해 새 외부 자료 없음. JavaFX 기능에서 라이선스(GPL + 클래스패스 예외)와 출처를 README에 기록한다 |
| 협업 규칙 | ✅ 통과 | 통신 규약 추가는 ts·jy 확인. 분담은 tasks.md에서 |

**설계 후 다시 확인 (Phase 1 이후)**: data-model.md, contracts/battle-protocol.md 작성 후에도 위 판단은 그대로다. 위반 없음.

## Project Structure

### Documentation (this feature)

```text
specs/002-ts-turn-battle/
├── spec.md                  # 명세
├── plan.md                  # 이 문서
├── research.md              # 기술 선택과 이유 (전투 화면: 콘솔 먼저)
├── data-model.md            # 카드·몬스터 정의, 전투 상태와 검사 순서
├── quickstart.md            # 확인 방법
├── contracts/
│   └── battle-protocol.md   # 통신 규약 v1 추가 (전투 메시지)
├── checklists/
│   └── requirements.md      # 명세 품질 검사
└── tasks.md                 # 다음 단계(/speckit-tasks)에서 생성
```

### Source Code (repository root)

새로 만들거나 고칠 파일만 적는다. 나머지는 001 그대로.

```text
common/src/main/java/chiikawa/common/
├── model/
│   ├── Character.java             # (수정) 최대 HP 추가
│   ├── TargetKind.java            # MONSTER, ALLY, ALL_ALLIES, SELF
│   ├── EffectKind.java            # DAMAGE, SHIELD, HEAL, BUFF, GAIN_ENERGY, LOSE_HP
│   ├── CardEffect.java            # record (종류, 양, 횟수, 자신에게인지)
│   ├── CardKind.java              # 카드 13종 정의 (이름, 비용, 대상, 효과 목록)
│   └── MonsterAction.java         # CLAW, SWEEP, HUNKER (이름, 설명)
└── protocol/
    ├── MessageType.java           # (수정) PLAY, END_TURN, BATTLE_STATE, HAND, BATTLE_LOG, BATTLE_END
    ├── MessageCodec.java          # (수정) 새 종류의 아는 키 목록
    ├── RejectCode.java            # (수정) 거절 코드 6개 추가
    ├── Message.java               # (수정) 전투 메시지 만드는 함수
    └── BattleEntries.java         # players/monster/cards/effects 목록 형식 변환

server/src/main/java/chiikawa/server/
├── battle/                        # 순수 로직 (소켓·스레드·시간 모름)
│   ├── Battle.java                # 전투 상태 기계: start, play, endTurn, timeout, leave
│   ├── BattlePlayer.java
│   ├── Monster.java
│   ├── Card.java                  # record (id, CardKind)
│   ├── CardPile.java              # 덱·손패·버린 더미, 뽑기·섞기
│   ├── EffectResolver.java        # 효과 적용 + 전투 기록 만들기
│   ├── StartingDecks.java         # 캐릭터별 시작 덱 10장
│   ├── BattleResult.java          # 거절 / 성공(기록, 모두에게, 본인에게)
│   └── BattleOutcome.java         # ONGOING, VICTORY, DEFEAT
├── TurnTimer.java                 # 인터페이스: schedule(turnSeq, 지연)
├── ScheduledTurnTimer.java        # ScheduledExecutorService로 구현 → GameLoop 큐에 시간 초과 작업
└── GameLoop.java                  # (수정) GAME_START 뒤 Battle 생성, PLAY/END_TURN/시간 초과/끊김 연결

server/src/test/java/chiikawa/server/
├── battle/BattleTest.java         # 고정 시드 단위 시험 (이야기별 묶음)
├── battle/CardPileTest.java
├── GameLoopBattleTest.java        # 가짜 연결 + 가짜 타이머
└── BattleIntegrationTest.java     # 실제 서버 + 소켓

client/src/main/java/chiikawa/client/
├── BattleView.java                # 받은 전투 상태 보관 (화면과 무관)
└── console/ConsoleClient.java     # (수정, 콘솔로 정하면) hand / play / end / status 명령, 남은 시간 표시
```

**Structure Decision**: 001의 3모듈 구조를 그대로 쓰고, 서버에 `battle` 패키지를 더한다.

- `server/battle`은 `room`처럼 소켓을 모른다. `GameLoop`가 `Room`의 게임 시작 결과를 보고 `Battle`을 만들고, 이후 요청을 넘긴다.
- 타이머는 `TurnTimer` 인터페이스 뒤에 두어, 시험에서는 가짜 타이머로 즉시 시간 초과를 일으킨다.
- 클라이언트는 `BattleView`(보관)와 화면을 나눈다. 화면 방식이 정해지면 `console` 또는 `javafx` 패키지만 늘어난다.

## 동작 흐름

```text
[클라이언트] PLAY / END_TURN ──줄──▶ ClientSession 읽기 스레드 ──▶ ┐
                                                                  ├─▶ 작업 큐 ──▶ GameLoop(게임 스레드)
[ScheduledTurnTimer] 60초 뒤 "시간 초과(turnSeq)" ───────────────▶ ┘            │
                                                                               ▼
                                                              Battle (순수 규칙, Random 주입)
                                                                               │ BattleResult
                     ◀── BATTLE_LOG → HAND(본인) → BATTLE_STATE → BATTLE_END ───┘
                         (각 세션의 보낼 큐 → 쓰기 스레드)
```

1. `Room`이 게임 시작 결과(`GAME_START`)를 내면, `GameLoop`가 같은 작업 안에서 방 플레이어(순서·캐릭터)로 `Battle`을 만들고 시작한다.
   첫 차례가 열리면 `TurnTimer`에 60초를 예약한다.
2. `PLAY`/`END_TURN`은 `Battle`에 넘긴다. 차례가 바뀌면(몬스터 차례를 거쳐도) 새 `turnSeq`로 타이머를 다시 예약한다.
3. 타이머가 터지면 "시간 초과(turnSeq)"가 큐에 들어오고, 게임 스레드가 지금 턴 번호와 같을 때만 자동 턴 종료한다.
4. 연결이 끊기면 001처럼 `Room.leave`와 함께 `Battle.leave`도 부른다.
5. 전투가 끝나면 이후 전투 요청은 `BATTLE_OVER`. 방은 `IN_GAME`으로 남고, 모두 나가면 001 규칙대로 처음 상태로 돌아간다.

## jy와 정한 것 (PR #14에서 추천안으로 확정)

| 결정 | 선택지 | ts 추천 |
|---|---|---|
| 전투 화면 | 콘솔 먼저 / JavaFX 바로 | **콘솔 먼저.** 전투 규칙 확인이 화면 작업에 막히지 않는다. JavaFX는 로비·전투 화면을 함께 만드는 별도 기능으로 |
| 통신 규약 추가 | [battle-protocol.md](contracts/battle-protocol.md) | 규칙상 jy 확인 필수 |
| 분담 | tasks.md에서 | 001처럼 ts 서버(`battle`, 타이머, `GameLoop`) / jy 공통 정의·메시지 변환·클라이언트·통합 시험 |

## Complexity Tracking

규칙 위반이 없어 기록할 내용이 없다.

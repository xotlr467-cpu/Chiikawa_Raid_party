---

description: "턴 관리와 카드 전투(002-ts-turn-battle) 구현 할 일 목록"
---

# Tasks: 턴 관리와 카드 전투 (ts-turn-battle)

**Input**: `specs/002-ts-turn-battle/`의 설계 문서

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/battle-protocol.md, quickstart.md

> ⛔ **구현 시작 조건**: 001의 **T047(quickstart 시나리오 A~D 함께 확인)이 끝나기 전에는 002 구현을 시작하지 않는다** (규칙 원칙 VI).
> 이 할 일 목록 문서는 미리 합쳐 두어도 되지만, 아래 T001부터는 001 T047이 끝난 뒤에 시작한다.

**Tests**: 포함한다. 시험을 먼저 쓰고, 실패하는 것을 확인한 뒤 구현한다.
명세 SC-003(잘못된 요청 20번씩), SC-004(같은 상황 같은 결과), SC-008(시간 제한), SC-009(연결 끊김 10번)와 quickstart.md 1번(자동 시험)이 시험을 요구한다.

**Organization**: 명세의 사용자 이야기(US1 턴 순서 → US2 카드 사용 → US3 몬스터·승패) 순서로 묶었다.

**정한 것 (PR #13 "jy와 정할 것"의 ts 추천안, PR #14에서 확정)**

- **전투 화면은 콘솔 먼저.** JavaFX 화면은 로비·전투를 함께 만드는 별도 기능으로 나눈다. 이번에는 `client`에 JavaFX를 넣지 않는다.
- **분담은 001처럼**: ts는 서버(`server/battle` 패키지, 타이머, `GameLoop` 연결), jy는 공통 정의(`CardKind` 등)·메시지 변환(`MessageCodec`, `BattleEntries`)·클라이언트(`BattleView`, 콘솔 명령)·통합 시험을 맡는다.
- jy가 이 PR을 검토하면서 위 두 가지를 바꾸고 싶으면 PR 댓글로 남긴다. 바꾸면 이 문서를 고친 뒤 시작한다.

각 할 일 끝에 `[@ts]`, `[@jy]`, `[@ts @jy]`로 담당을 표시한다.

## 분담과 진행 순서

### 0단계 — jy 먼저, PR 하나로 빨리 합치기 (가지 `feature/jy-battle-common`)

- T002~T014: 둘 다 쓰는 정의(카드·몬스터·대상·효과), 새 메시지 종류와 거절 코드, 메시지 만들기·목록 형식 변환
- ts의 `Battle`이 이 정의와 메시지를 쓰므로, 이게 `main`에 합쳐져야 ts가 US1을 시작할 수 있다.
- **그동안 ts는** T015~T017 턴 타이머(카드 정의와 상관없음)를 `feature/ts-battle-timer`에서 만든다.

### 1단계 — 동시에 작업

| | ts (서버, 가지 `feature/ts-battle-server`) | jy (클라이언트·통합 시험, 가지 `feature/jy-battle-client`) |
|---|---|---|
| 기반 | T015~T017 턴 타이머, T018~T021 전투 기본 틀 | T022·T023 `BattleView` |
| US1 턴 순서 | T024 시험, T026~T029 턴 순서·차례 검증·시간 초과·`GameLoop` 연결 | T030 전투 화면·`end`·`status`, T025 2인 턴 통합 시험 |
| US2 카드 | T031·T032 시험, T034~T036 덱·효과·`PLAY` | T037 `hand`·`play` 명령, T033 카드 통합 시험 |
| US3 몬스터·승패 | T038 시험, T040~T043 몬스터·쓰러짐·승패·끊김 | T044 몬스터 예고·결과 화면, T039 승패·끊김 통합 시험 |
| 마무리 | T045 서버 전투 로그 | T046 README |

- **ts는 `Battle`(소켓 없는 순수 규칙)부터** 만든다. 고정 시드 `Random`으로 시험한다.
- **통합 시험(T025·T033·T039)은 jy가 쓴다.** 001과 같은 이유다. 서버를 만들지 않은 사람이 `contracts/battle-protocol.md`만 보고 시험을 쓰면, 서버가 문서와 다르게 동작할 때 바로 드러난다.
- 이야기 하나(US1 → US2 → US3)가 끝날 때마다 각자 PR을 올리고 서로 검토한다.

### 2단계 — 같이

- T047 터미널 3개로 `quickstart.md` 시나리오 A~E를 함께 확인한다.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: 동시에 해도 됨 (다른 파일, 끝나지 않은 할 일에 의존하지 않음)
- **[Story]**: 어느 사용자 이야기의 할 일인지 (US1, US2, US3)
- 모든 경로는 저장소 루트 기준이다. 패키지 루트는 `chiikawa`이다.

## 공통 규칙 (모든 할 일에 적용)

- 통신은 001 세션(`ClientSession`, `ServerConnection`)을 그대로 쓴다. 통신 라이브러리 금지(규칙 원칙 II).
- 전투 상태는 서버의 게임 스레드(`GameLoop`)만 바꾼다. `battle` 패키지는 소켓·스레드·시간을 몰라야 한다. 타이머 스레드는 게임 스레드 큐에 작업을 넣기만 한다(규칙 원칙 I, V).
- 무작위는 `Battle` 생성자로 받은 `java.util.Random`만 쓴다. `Math.random()` 금지(SC-004).
- 메시지 형식과 거절 코드는 `specs/002-ts-turn-battle/contracts/battle-protocol.md`를 그대로 따른다. 바꿔야 하면 문서를 먼저 고치고 상대 확인을 받는다.
- 수치(HP, 비용, 피해량, 장수)는 spec.md "카드와 몬스터 기준값" 표와 같아야 한다. 코드에서는 `CardKind`·`Character`·`StartingDecks`·`Monster` 한 곳에만 둔다.
- `MessageCodec.decode`와 `GameLoop`의 `switch`는 모든 `MessageType`을 다뤄야 컴파일된다. 새 종류를 넣는 할 일에서 같이 고친다.

---

## Phase 1: Setup (시작 전 확인)

**Purpose**: 002를 시작해도 되는 상태인지 확인한다. 새 모듈이나 외부 의존성은 없다.

- [X] T001 001 `specs/001-ts-room-lobby/tasks.md`의 T047이 체크되어 있는지, `main`에서 `./gradlew test`가 모두 통과하는지 확인한다. 둘 중 하나라도 아니면 002 구현을 시작하지 않는다 [@ts @jy]

**Checkpoint**: 001 완료, `./gradlew test` 통과

---

## Phase 2: Foundational (모든 이야기의 기반)

**Purpose**: 둘 다 쓰는 카드·몬스터 정의, 새 메시지, 턴 타이머, 전투 상태의 기본 틀을 만든다.

**⚠️ CRITICAL**: 이 단계가 끝나야 사용자 이야기 작업을 시작할 수 있다.

### 0단계: 공통 정의와 메시지 (jy)

#### 시험 먼저

- [X] T002 [P] `common/src/test/java/chiikawa/common/model/CardKindTest.java`에 시험을 쓴다: 카드 13종의 이름·비용·대상·효과가 data-model.md "CardKind" 표와 같은지(예: `KONG` 콩/1/`MONSTER`/`DAMAGE 5×1`, `HALF_HALF` 반반/2/`MONSTER`/`DAMAGE 7×1` 다음 자신 `SHIELD 5`, `URA` 우라!/0/`SELF`/`GAIN_ENERGY 1` 다음 `LOSE_HP 2`), 효과 순서가 표에 적힌 순서인지, `Character` 최대 HP가 `CHIIKAWA` 40 / `HACHIWARE` 35 / `USAGI` 30인지, `MonsterAction`이 `CLAW`(할퀴기)·`SWEEP`(휩쓸기)·`HUNKER`(웅크리기)인지 [@jy]
- [X] T003 [P] `common/src/test/java/chiikawa/common/protocol/BattleEntriesTest.java`에 목록 형식 시험을 쓴다 (contracts/battle-protocol.md 그대로): 몬스터 `이름:HP:최대HP:보호막:강화:다음행동`(예: `큰괴물:80:80:0:0:CLAW`), 플레이어 한 명 `닉네임:캐릭터:HP:최대HP:보호막:강화:기력:손패장수:덱장수:버린장수:상태`를 `,`로 이은 목록, 손패 `번호:카드종류`(예: `c1:COMBO,c3:SCRATCH`), 효과 `대상:종류:양`(예: `@MONSTER:DAMAGE:3,태식:BLOCKED:6`)을 만들고 다시 해석했을 때 같은지, 빈 값이 빈 목록이 되는지, 칸 수가 틀리거나 숫자가 아닌 값은 오류인지 [@jy]
- [X] T004 [P] `common/src/test/java/chiikawa/common/protocol/MessageCodecTest.java`에 시험을 추가한다: contracts/battle-protocol.md의 예시 줄(`PLAY card=c7`, `PLAY card=c12|target=지용`, `END_TURN`, `HAND cards=c1:COMBO,c3:SCRATCH,c5:COMBO,c8:DODGE,c9:URA`, `HAND cards=`, `BATTLE_STATE round=1|turn=태식|timeLeftMs=60000|result=ONGOING|monster=큰괴물:80:80:0:0:CLAW|players=...`, `BATTLE_LOG actor=태식|action=COMBO|effects=@MONSTER:DAMAGE:3,@MONSTER:DAMAGE:3`, `BATTLE_END result=VICTORY`, `REJECT request=PLAY|code=NOT_YOUR_TURN|message=지금은 내 차례가 아닙니다`)을 해석→다시 문자열로 만들었을 때 같은지, 새 종류의 모르는 키를 무시하는지, 3인 `BATTLE_STATE`가 1024바이트 안에 드는지 [@jy]

#### 구현

- [X] T005 [P] `common/src/main/java/chiikawa/common/model/Character.java`에 최대 HP 필드 `maxHp`를 추가한다: `CHIIKAWA` 40, `HACHIWARE` 35, `USAGI` 30 [@jy]
- [X] T006 [P] `common/src/main/java/chiikawa/common/model/TargetKind.java`에 enum `MONSTER`(몬스터, `target` 생략하면 `@MONSTER`로 본다), `ALLY`(살아 있는 아군 한 명, 자기 포함, 닉네임 반드시 지정), `ALL_ALLIES`(살아 있는 아군 전원, 지정하지 않는다), `SELF`(자기 자신, 지정하지 않는다)를 만든다 [@jy]
- [X] T007 [P] `common/src/main/java/chiikawa/common/model/EffectKind.java`에 enum `DAMAGE`, `SHIELD`, `HEAL`, `BUFF`, `GAIN_ENERGY`, `LOSE_HP`를 만든다 [@jy]
- [X] T008 `common/src/main/java/chiikawa/common/model/CardEffect.java`에 record `(EffectKind kind, int amount, int hits, boolean onSelf)`를 만든다. `hits`는 `DAMAGE`에서만 의미가 있고 나머지는 1. `onSelf`가 참이면 카드 대상과 상관없이 사용자 자신에게 적용 (T007에 의존) [@jy]
- [X] T009 `common/src/main/java/chiikawa/common/model/CardKind.java`에 카드 13종 enum을 만든다: 화면 이름, 비용, `TargetKind`, `List<CardEffect>`(적힌 순서대로), 콘솔에 보여줄 짧은 설명(`description()`, 예: "피해 3 × 2번"). 값은 data-model.md "CardKind" 표 그대로 (T006, T008에 의존, T002 통과) [@jy]
- [X] T010 [P] `common/src/main/java/chiikawa/common/model/MonsterAction.java`에 enum `CLAW`(할퀴기, "한 명에게 피해 8"), `SWEEP`(휩쓸기, "모두에게 피해 5"), `HUNKER`(웅크리기, "보호막 10, 다음 공격 +3")을 만든다. 화면 이름과 설명만 두고, 처리는 서버가 한다 [@jy]
- [X] T011 `common/src/main/java/chiikawa/common/protocol/MessageType.java`에 클라이언트→서버 `PLAY`, `END_TURN`, 서버→클라이언트 `BATTLE_STATE`, `HAND`, `BATTLE_LOG`, `BATTLE_END`를 추가하고, 같은 할 일 안에서 `MessageCodec.decode`의 아는 키 목록(`PLAY`: `card`, `target` / `END_TURN`: 없음 / `BATTLE_STATE`: `round`, `turn`, `timeLeftMs`, `result`, `monster`, `players` / `HAND`: `cards` / `BATTLE_LOG`: `actor`, `action`, `effects` / `BATTLE_END`: `result`)과 `server/src/main/java/chiikawa/server/GameLoop.java`의 `switch`(이 단계에서는 `PLAY`·`END_TURN`을 `NOT_IN_BATTLE`로 거절, 서버→클라이언트 종류는 기존처럼 `UNKNOWN_COMMAND`)를 함께 고쳐 컴파일이 깨지지 않게 한다 [@jy]
- [X] T012 `common/src/main/java/chiikawa/common/protocol/RejectCode.java`에 거절 코드 6개와 기본 문구를 추가한다: `NOT_IN_BATTLE` "아직 전투 중이 아닙니다", `BATTLE_OVER` "전투가 끝났습니다", `NOT_YOUR_TURN` "지금은 내 차례가 아닙니다", `CARD_NOT_IN_HAND` "손패에 없는 카드입니다", `NOT_ENOUGH_ENERGY` "기력이 부족합니다", `TARGET_INVALID` "대상을 다시 고르세요". 모두 연결 유지 [@jy]
- [X] T013 `common/src/main/java/chiikawa/common/protocol/BattleEntries.java`에 목록 형식 변환을 만든다: record `MonsterEntry`, `BattlePlayerEntry`, `HandCard(id, CardKind)`, `EffectEntry(target, kind, amount)`와 각각의 `encode`/`decode`, 목록용 `encodeList`/`decodeList`(`,`로 구분, 빈 값은 빈 목록). 몬스터 표기 상수 `MONSTER_TARGET = "@MONSTER"`도 여기에 둔다 (T009, T010에 의존, T003 통과) [@jy]
- [X] T014 `common/src/main/java/chiikawa/common/protocol/Message.java`에 키 상수(`card`, `target`, `round`, `turn`, `timeLeftMs`, `result`, `monster`, `cards`, `actor`, `action`, `effects`)와 만들기 함수 `play(cardId)`, `play(cardId, target)`, `endTurn()`, `battleState(round, turn, timeLeftMs, result, monster, players)`, `hand(cards)`, `battleLog(actor, action, effects)`, `battleEnd(result)`를 추가한다. `players`는 001과 같은 키 이름이지만 값 형식은 `BattleEntries`를 쓴다 (T011~T013에 의존, T004 통과) [@jy]

**Checkpoint (0단계)**: T002~T004 통과, `./gradlew build` 성공 → PR → 합치기

### 턴 타이머 (ts, 0단계와 동시에)

- [X] T015 [P] `server/src/test/java/chiikawa/server/ScheduledTurnTimerTest.java`에 시험을 쓴다: 짧은 지연(예: 50ms)으로 예약하면 그 시간 뒤에 넘긴 작업이 `turnSeq`와 함께 한 번 불리는지, `cancel()` 뒤에는 불리지 않는지, `close()` 뒤 스레드가 정리되는지. 기다림은 최대 2초 [@ts]
- [X] T016 `server/src/main/java/chiikawa/server/TurnTimer.java`에 인터페이스 `schedule(long turnSeq, long delayMs)`, `cancel()`, `close()`를 만들고, 같은 패키지 시험용 `server/src/test/java/chiikawa/server/FakeTurnTimer.java`(예약 내용만 기억하고, 시험이 `fire()`로 바로 터뜨림)를 만든다 [@ts]
- [X] T017 `server/src/main/java/chiikawa/server/ScheduledTurnTimer.java`를 만든다: `ScheduledExecutorService` 스레드 하나, 터지면 생성자로 받은 `LongConsumer`(실제로는 `GameLoop.submitTimeout(turnSeq)`)만 부른다. 서로 먼저 만들어야 하는 문제를 피하려고 `GameLoop`는 타이머 대신 "타이머 만드는 함수"(`Function<LongConsumer, TurnTimer>`)를 받아 자기 `submitTimeout`을 넘긴다. 새로 예약하면 이전 예약은 취소. 상태는 만지지 않는다 (T016에 의존, T015 통과) [@ts]

### 전투 기본 틀 (ts, 0단계가 합쳐진 뒤)

- [X] T018 [P] `server/src/main/java/chiikawa/server/battle/BattleOutcome.java`에 enum `ONGOING`, `VICTORY`, `DEFEAT`, 같은 패키지 `Card.java`에 record `(String id, CardKind kind)`를 만든다 [@ts]
- [X] T019 `server/src/main/java/chiikawa/server/battle/BattlePlayer.java`와 `Monster.java`를 만든다: data-model.md "BattlePlayer"·"Monster" 표의 항목(`hp`는 `0 ≤ hp ≤ maxHp`, `shield`·`buff`·`energy`는 0 이상, `state`는 `ALIVE`/`DOWN`/`LEFT`이고 `DOWN`·`LEFT`는 되돌아가지 않음, 몬스터 이름 `큰괴물`)과 `toEntry()`로 `BattleEntries`의 항목을 돌려주는 함수. 이 단계에서는 상태 보관만 한다 (T018에 의존) [@ts]
- [X] T020 `server/src/main/java/chiikawa/server/battle/BattleResult.java`에 sealed 처리 결과를 만든다: `Rejected(RejectCode)` / `Accepted(List<Message> logs, List<Message> toAll, Map<String, Message> hands)`. `GameLoop`는 contracts 순서대로 `logs`(모두) → `hands`(닉네임별 본인) → `toAll`(`BATTLE_STATE`, 끝났으면 `BATTLE_END`) 순서로 보낸다 [@ts]
- [X] T021 `server/src/main/java/chiikawa/server/battle/Battle.java`의 기본 틀을 만든다: 생성자 `(List<PlayerEntry> 방 플레이어(들어온 순서), Random random)`, 항목 `players`, `monster`, `round`, `turn`, `turnSeq`, `result`, `nextCardId`, 지금 상태로 `BATTLE_STATE`를 만드는 `snapshot(long timeLeftMs)`, 지금 차례 닉네임(몬스터·끝났으면 없음)을 돌려주는 `currentTurn()`, `turnSeq()`. 요청 처리 메서드 `start()`, `play(nickname, cardId, target)`, `endTurn(nickname)`, `timeout(turnSeq)`, `leave(nickname)`는 선언만 하고 각 이야기에서 채운다 (T019, T020에 의존) [@ts]

### 클라이언트 전투 상태 보관 (jy, 0단계가 합쳐진 뒤)

- [X] T022 [P] `client/src/test/java/chiikawa/client/BattleViewTest.java`에 시험을 쓴다: contracts/battle-protocol.md 예시의 `BATTLE_STATE`를 넣으면 라운드·차례·결과·몬스터·플레이어 목록이 그대로 보관되는지, `timeLeftMs()`가 받은 시각부터 줄어들고 0 아래로 내려가지 않는지, `isMyTurn()`, `HAND`·`BATTLE_LOG`(최근 10줄만)·`BATTLE_END` 보관 [@jy]
- [X] T023 `client/src/main/java/chiikawa/client/BattleView.java`를 만든다 (화면과 무관, `RoomView`와 같은 방식): `BATTLE_STATE`를 `BattleEntries`로 해석해 보관, 받은 시각(`System.nanoTime`)과 `timeLeftMs`로 지금 남은 시간을 계산하는 `timeLeftMs()`, 내 차례인지 `isMyTurn()`, `HAND`는 내 손패, `BATTLE_LOG`는 최근 10줄, `BATTLE_END`는 결과. 클라이언트는 이 값만 보고 화면을 그린다(직접 계산 금지) (T022 통과) [@jy]

**Checkpoint**: `./gradlew test`에서 T002~T004·T015·T022 통과

---

## Phase 3: User Story 1 - 순서대로 돌아가는 턴 (Priority: P1) 🎯 MVP

**Goal**: 게임이 시작되면 전투가 열리고, 들어온 순서대로 차례가 돌아오며 몬스터 차례를 거쳐 다시 P1으로 간다. 차례가 아닌 요청은 거절되고, 60초가 지나면 자동으로 턴이 끝난다.

**Independent Test**: 2명이 게임을 시작한 뒤 P1 `end` → P2 `end` → 몬스터 차례 → 다시 P1 차례가 되는지, 그동안 P2가 P1 차례에 `end`를 보내면 거절되는지 두 화면에서 확인한다.

### 시험 먼저

- [X] T024 [P] [US1] `server/src/test/java/chiikawa/server/battle/BattleTest.java`에 턴 순서 시험을 쓴다 (고정 시드): `start()` 뒤 `round=1`·P1 차례·`result=ONGOING`·몬스터 HP가 1명 45 / 2명 80 / 3명 110·다음 행동 `CLAW`, P1 `endTurn` → P2 차례이고 `turnSeq` 1 증가, 마지막 플레이어 `endTurn` → 몬스터 차례를 거쳐 `round=2` P1 차례, 1인도 같은 흐름, 차례가 아닌 사람의 `endTurn` → `NOT_YOUR_TURN`이고 상태 그대로, 같은 사람이 `endTurn`을 두 번 → 두 번째는 `NOT_YOUR_TURN`, `timeout(지금 turnSeq)` → `endTurn`과 같은 결과와 `BATTLE_LOG action=TIMEOUT`, `timeout(지난 turnSeq)` → 아무 변화 없음, 성공 결과의 메시지 순서가 `BATTLE_LOG` → `HAND` → `BATTLE_STATE`인지 [@ts]
- [X] T025 [P] [US1] `server/src/test/java/chiikawa/server/BattleIntegrationTest.java`에 실제 소켓 시험을 쓴다: `new GameServer(0)`으로 띄우고 2명 접속·선택·준비 → 두 소켓 모두 `GAME_START` 다음 `BATTLE_STATE round=1|turn=<P1>`을 받고 P1만 `HAND`를 받음, P2가 `END_TURN` → P2만 `REJECT code=NOT_YOUR_TURN`, P1 `END_TURN` → 두 소켓 모두 `turn=<P2>`, P2 `END_TURN` → 두 소켓 모두 몬스터 `BATTLE_LOG` 다음 `round=2|turn=<P1>`, 게임 시작 전 `END_TURN` → `NOT_IN_BATTLE`. 차례가 아닌 `END_TURN` 20번 → 매번 거절, 상태 바뀌지 않음(SC-003). 응답 대기는 최대 2초 [@jy]

### 구현

- [X] T026 [US1] `server/src/main/java/chiikawa/server/battle/Battle.java`의 `start()`, `endTurn(nickname)`을 data-model.md "상태 전이"와 "요청별 검사 순서" 1~3대로 구현한다: 몬스터 HP 인원별 45/80/110, 첫 행동 예고 `CLAW`, P1 차례 시작. 차례가 바뀔 때마다 `turnSeq += 1`, 쓰러진(`DOWN`/`LEFT`) 사람은 건너뜀, 마지막 플레이어 다음은 몬스터 차례(이 단계에서는 몬스터가 아무것도 하지 않고 바로 `round += 1`, US3에서 행동을 채운다). 손패·기력은 US2에서 채운다 (T024 통과) [@ts]
- [X] T027 [US1] `server/src/main/java/chiikawa/server/battle/Battle.java`의 `timeout(turnSeq)`를 구현한다: `turnSeq`가 지금과 다르거나 전투가 끝났으면 변화 없는 `Accepted`, 같으면 `endTurn`과 같은 처리에 `BATTLE_LOG actor=<닉네임>|action=TIMEOUT|effects=`를 앞에 붙인다 (T024 통과) [@ts]
- [X] T028 [US1] `server/src/main/java/chiikawa/server/GameLoop.java`에 전투를 연결한다: `Room` 결과에 `GAME_START`가 있으면 같은 작업 안에서 방 플레이어로 `Battle`을 만들고 `start()` 결과를 보냄, `END_TURN`을 `Battle.endTurn`에 넘김(전투 전이면 `NOT_IN_BATTLE`), 결과 보내는 순서는 T020대로, `BATTLE_STATE`의 `timeLeftMs`는 플레이어 차례면 차례 시작 시각 기준 남은 밀리초(`System.nanoTime` 사용, 시작 때 60000), 몬스터 차례·끝났으면 0. 생성자에 타이머 만드는 함수(`Function<LongConsumer, TurnTimer>`, T017)와 `Random`을 받는 형태를 추가하고 기존 생성자는 `ScheduledTurnTimer::new`·시간 기반 `Random`을 쓴다. 입장하지 않은 연결의 `PLAY`·`END_TURN`은 `NOT_JOINED` [@ts]
- [X] T029 [US1] `server/src/main/java/chiikawa/server/GameLoop.java`에 시간 초과를 연결한다: `submitTimeout(long turnSeq)`(큐에 작업을 넣기만 함), 차례가 바뀌어 `turnSeq`가 달라질 때마다 플레이어 차례면 `TurnTimer.schedule(turnSeq, 60000)`, 전투가 끝나면 `cancel()`, `GameServer.stop()`에서 `close()`. `server/src/test/java/chiikawa/server/GameLoopBattleTest.java`에 가짜 연결 + `FakeTurnTimer`로 시험: 시간 초과 → 모두에게 `TIMEOUT` 기록과 다음 차례, 지난 턴 타이머는 무시 (T025 통과) [@ts]
- [X] T030 [US1] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 전투 화면을 만든다: `GAME_START` 뒤 "다음 기능에서 전투가 시작됩니다" 안내를 지우고, `BATTLE_STATE`를 받을 때마다 `라운드 1 | 차례: 태식 (남은 시간 52초)`, 몬스터 줄, 플레이어별 `P1 태식 [우사기] HP 30/30 보호막 0 기력 3 손패 5` 줄을 출력. 명령 `end`(턴 종료), `status`(상태 다시 보기, 남은 시간 다시 계산). 거절은 서버 `message`를 그대로 보여준다. `help`에 전투 명령 추가 (T023에 의존) [@jy]

**Checkpoint**: T024·T025·T029 시험 통과, quickstart.md 시나리오 B의 1~3번, D 확인

---

## Phase 4: User Story 2 - 카드 사용과 효과 (Priority: P2)

**Goal**: 자기 차례에 기력 3·손패 5장을 받아 카드를 쓰고, 효과가 바로 모두에게 보인다.

**Independent Test**: 우사기로 혼자 시작해 `연타`를 쓰면 기력이 1 줄고 몬스터 HP가 3씩 두 번 깎이는지, 기력 0에서 카드를 쓰면 거절되는지 확인한다. 2인에서 치이카와가 아군에게 `막기`를 쓰면 보호막 6이 보이는지 확인한다.

### 시험 먼저

- [X] T031 [P] [US2] `server/src/test/java/chiikawa/server/battle/CardPileTest.java`에 시험을 쓴다 (고정 시드): 처음 10장이 덱에, 5장 뽑기, 덱이 3장이면 3장 → 버린 더미를 섞어 덱으로 → 2장, 덱과 버린 더미가 모두 비면 있는 만큼만, 턴 끝에 손패 전부 버린 더미로, 같은 시드면 같은 순서. `StartingDecks` 장수가 spec 표와 같은지(치이카와 콩3·막기4·호호2·다 같이 막기1 / 하치와레 치기4·웅크리기3·북돋기2·반반1 / 우사기 연타4·할퀴기2·피하기2·난타1·우라!1) [@ts]
- [X] T032 [P] [US2] `server/src/test/java/chiikawa/server/battle/BattleTest.java`에 카드 시험을 추가한다 (data-model.md "요청별 검사 순서" `PLAY` 1~7 그대로): 차례 시작 때 기력 3·보호막 0·손패 5장, 차례가 아닌 사람 손패는 비어 있음, 차례 아님 `NOT_YOUR_TURN`, 없는 카드 번호·이미 쓴 번호 `CARD_NOT_IN_HAND`, 기력 부족 `NOT_ENOUGH_ENERGY`, 대상 필요 없는데 있음·필요한데 없음·없는 닉네임·쓰러진 아군 `TARGET_INVALID`(거절마다 상태 그대로). 카드 13종 효과 각각: 피해는 보호막 먼저(`BLOCKED` 기록) 남은 만큼 HP, 여러 번 피해는 타격마다 기록, 회복은 최대 HP까지(`HEAL`은 실제로 오른 양), 강화는 다음 공격 카드 한 장의 타격마다 +3 후 0, 강화 지속(`buffTurnsLeft`: 남이 준 강화 1, 자기 차례 중 받은 강화 2), `반반`은 피해 다음 자신 보호막, `우라!`는 기력 +1·HP 2 잃음(보호막 무시, 0 아래로 안 내려감). 같은 상황 같은 카드는 언제나 같은 결과(SC-004) [@ts]
- [X] T033 [P] [US2] `server/src/test/java/chiikawa/server/BattleIntegrationTest.java`에 카드 시험을 추가한다: 1인(우사기) 시작 → 받은 `HAND`에서 카드 하나를 `PLAY` → `BATTLE_LOG` → `HAND`(한 장 줄어듦) → `BATTLE_STATE`(기력 감소) 순서로 받음, 2인에서 한 사람이 쓴 카드의 결과 숫자가 두 소켓에서 같음(SC-005), 기력 부족·손패에 없는 카드를 각각 20번 보내도 상태가 바뀌지 않음(SC-003), `card` 없는 `PLAY` → `BAD_FORMAT` [@jy]

### 구현

- [X] T034 [US2] `server/src/main/java/chiikawa/server/battle/StartingDecks.java`(캐릭터별 10장, spec "시작 덱" 표 그대로)와 `CardPile.java`(덱·손패·버린 더미, `draw(n)`, 모자라면 버린 더미를 `Random`으로 섞어 덱으로, `discardHand()`, `discard(card)`)를 만든다. `Battle` 생성 때 모든 카드에 `c1`, `c2` … 번호를 붙인다 (T031 통과) [@ts]
- [X] T035 [US2] `server/src/main/java/chiikawa/server/battle/EffectResolver.java`를 만든다: data-model.md "EffectKind" 표대로 효과를 적힌 순서대로 적용하고, 일어난 변화를 `EffectEntry` 목록(`DAMAGE`는 실제로 깎인 HP, `BLOCKED`는 보호막이 막은 양, `SHIELD`, `HEAL`은 실제로 오른 HP, `BUFF`, `ENERGY`, `LOSE_HP`)으로 돌려준다. `DAMAGE`는 횟수만큼 (피해량 + 사용자 강화), 한 번마다 보호막 먼저, 대상 HP 0이면 남은 타격 버림. 공격 카드를 쓰면 사용자 강화 0 [@ts]
- [X] T036 [US2] `server/src/main/java/chiikawa/server/battle/Battle.java`에 카드 사용을 채운다: 차례 시작(`energy = 3`, `shield = 0`, 5장 뽑기), 차례 끝(손패 → 버린 더미, `energy = 0`, `buff`가 있으면 `buffTurnsLeft -= 1`, 0이면 `buff = 0`), `play(nickname, cardId, target)` 검사 순서 1~7, 통과하면 기력 차감 → `EffectResolver` → 카드를 버린 더미로 → 결과에 `BATTLE_LOG actor=<닉네임>|action=<카드 키>|effects=...`, 본인 `HAND`, 모두 `BATTLE_STATE`. 차례가 바뀌면 이전 사람에게 빈 `HAND`, 새 사람에게 새 손패. `GameLoop`에서 `PLAY`를 넘기고 `card`가 없으면 `BAD_FORMAT` (T032·T033 통과) [@ts]
- [X] T037 [US2] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 카드 명령을 추가한다: `hand`(내 손패를 `c7 연타 (기력 1) - 피해 3 × 2번` 형태로, 이름·설명은 `CardKind`에서), `play <번호>`, `play <번호> <닉네임>`(아군 한 명 카드). `BATTLE_LOG`를 받으면 `태식: 연타 → 큰괴물 피해 3, 3`처럼 한 줄로 출력하고, 내 차례가 되면 손패를 자동으로 보여준다. 클라이언트는 기력·대상을 미리 검사하지 않고 서버 거절을 그대로 보여준다(원칙 I) [@jy]

**Checkpoint**: T031~T033 통과, quickstart.md 시나리오 A의 1~3번, B의 4번, C의 1~3번 확인

---

## Phase 5: User Story 3 - 몬스터 행동과 승패 (Priority: P3)

**Goal**: 몬스터가 예고한 행동을 반복하고, 몬스터 HP 0이면 승리, 살아 있는 플레이어가 없으면 패배로 전투가 끝난다. 연결이 끊긴 사람은 쓰러짐으로 처리된다.

**Independent Test**: 혼자 시작해 `end`만 반복하면 몬스터가 예고대로 행동해 결국 "패배"가 나오는지, 공격 카드로 몬스터 HP를 0으로 만들면 즉시 "승리"가 나오는지 확인한다.

### 시험 먼저

- [X] T038 [P] [US3] `server/src/test/java/chiikawa/server/battle/BattleTest.java`에 몬스터·승패 시험을 추가한다 (고정 시드): 행동 순서 `CLAW` → `SWEEP` → `HUNKER` → `CLAW`, 예고(`intent`)대로 행동, `CLAW`는 살아 있는 사람 중 한 명에게 (8 + 몬스터 강화), `SWEEP`은 살아 있는 사람 모두에게 (5 + 몬스터 강화), `HUNKER`는 몬스터 보호막 10·강화 3, 몬스터 강화는 다음 공격 행동 한 번에 쓰이고 0, 몬스터 보호막은 몬스터 차례 시작 때 0, HP 0이 된 사람은 `DOWN`·차례 건너뜀·`CLAW` 대상 아님·아군 카드 대상이면 `TARGET_INVALID`, 여러 번 피해 도중 몬스터 HP 0 → 남은 타격 버리고 즉시 `VICTORY`, `우라!`로 자기 HP 0 → 쓰러지고 바로 다음 차례, `SWEEP`으로 모두 쓰러짐 → `DEFEAT`, 끝난 뒤 `PLAY`·`END_TURN` → `BATTLE_OVER`, 결과 메시지 끝에 `BATTLE_END`, `leave(nickname)` → `LEFT`와 `BATTLE_LOG action=LEFT`, 그 사람 차례였으면 바로 다음 차례, 마지막 한 명이 나가면 `DEFEAT`. 전투 한 판 끝까지(SC-001): 고정 시드 5개 × 1·2·3명으로, 차례마다 손패의 공격 카드를 기력이 허락하는 만큼 쓰고 `endTurn`하는 단순한 플레이로 200라운드 안에 `VICTORY` 또는 `DEFEAT`가 나는지 [@ts]
- [X] T039 [P] [US3] `server/src/test/java/chiikawa/server/BattleIntegrationTest.java`에 승패·끊김 시험을 추가한다: 1인으로 `END_TURN`만 반복 → 결국 `BATTLE_END result=DEFEAT`를 받고 이후 `PLAY`·`END_TURN`을 20번 보내도 매번 `BATTLE_OVER`이고 상태가 바뀌지 않음(SC-003), 3인 전투 중 P2 차례에 P2 소켓을 강제로 닫음 → 남은 두 소켓이 `action=LEFT` 기록과 P3 차례를 받고 이후 P2 차례는 건너뜀, 이것을 10번 반복해 매번 남은 사람이 전투를 끝까지 진행(SC-009). 응답 대기는 최대 2초 [@jy]

### 구현

- [X] T040 [US3] `server/src/main/java/chiikawa/server/battle/Monster.java`와 `Battle.java`에 몬스터 차례를 채운다: 차례 시작 때 보호막 0, `intent`대로 행동(`CLAW` 대상은 살아 있는 사람 중 `Random`), 결과에 `BATTLE_LOG actor=@MONSTER|action=<행동 키>|effects=...`, `patternIndex` 다음으로, 새 `intent` 예고, `round += 1`, 다음 살아 있는 P 차례 (T038 통과) [@ts]
- [X] T041 [US3] `server/src/main/java/chiikawa/server/battle/Battle.java`에 쓰러짐·승패 검사를 넣는다: 효과·몬스터 행동 뒤마다 HP 0인 사람을 `DOWN`으로 바꾸고 `BATTLE_LOG actor=<닉네임>|action=DOWN|effects=`, 몬스터 HP 0 → `VICTORY`, 살아 있는 사람 0 → `DEFEAT`, 끝나면 `turn` 빈 값·`timeLeftMs=0`·`BATTLE_END result=...`, 이후 모든 요청 `BATTLE_OVER`. 카드를 쓴 사람이 쓰러졌으면 바로 다음 차례 (T038 통과) [@ts]
- [X] T042 [US3] `server/src/main/java/chiikawa/server/battle/Battle.java`의 `leave(nickname)`을 구현한다: 그 사람을 `LEFT`로, `BATTLE_LOG action=LEFT`, 그 사람 차례였으면 다음 차례로, 승패 검사 (T038 통과) [@ts]
- [X] T043 [US3] `server/src/main/java/chiikawa/server/GameLoop.java`에서 전투 중 끊김·`LEAVE` 때 `Room.leave`와 함께 `Battle.leave`를 부르고 결과를 남은 사람에게 보낸다. 순서는 `ROOM_STATE`(001) 먼저, 그다음 전투 메시지(contracts "보내는 순서"). 전투가 끝나면 타이머 `cancel()`. 모두 나가 방이 처음 상태로 돌아가면 `Battle`도 버린다 (T039 통과) [@ts]
- [X] T044 [US3] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`에 몬스터 예고와 결과 화면을 추가한다: 몬스터 줄에 `큰괴물 HP 80/80 보호막 0 | 다음 행동: 할퀴기 (한 명에게 피해 8)`(이름·설명은 `MonsterAction`에서), 쓰러진 사람은 `쓰러짐`, 끊긴 사람은 `연결 끊김(쓰러짐)`으로 표시, `BATTLE_END`를 받으면 "승리!" 또는 "패배…"와 마지막 상태를 출력하고 전투 명령 대신 `leave`만 안내 [@jy]

**Checkpoint**: T038·T039 통과, quickstart.md 시나리오 A 전체, B의 5번, C의 4번, E 확인

---

## Phase 6: Polish & Cross-Cutting Concerns

**Purpose**: 여러 이야기에 걸친 마무리

- [X] T045 [P] 서버 전투 로그를 넣는다: `server/src/main/java/chiikawa/server/GameLoop.java`에서 전투 시작·카드 사용·턴 종료·시간 초과·몬스터 행동·쓰러짐·끝을 한 줄씩 001과 같은 형식으로 출력(예: `[전투 시작] 2명, 큰괴물 HP 80`, `[카드] 태식 연타 → @MONSTER`, `[시간 초과] 지용`, `[전투 끝] 승리 (라운드 6)`) [@ts]
- [X] T046 [P] 저장소 루트 `README.md`에 전투 내용을 추가한다: 콘솔 전투 명령(`hand`, `play`, `end`, `status`), `specs/002-ts-turn-battle/quickstart.md` 링크. 외부 자료는 그대로(JUnit 5만 시험용) [@jy]
- [X] T047 `./gradlew test`로 전체 시험이 통과하는지 확인하고, `specs/002-ts-turn-battle/quickstart.md`의 시나리오 A~E를 터미널 3개로 직접 따라 해 결과를 PR "확인 방법"에 적는다. 3인 전투 몇 번으로 라운드 수(SC-007, 5~10라운드)를 기록하고, 너무 짧거나 길면 spec 기준값 표와 코드를 함께 고친다 [@ts @jy]

---

**T047 확인 기록 (2026-11-04)**: [최종 검증](final-verification.md).
374개 자동 시험과 A~E 기능 검증은 통과했지만, 3인 10판 평균은 3.00라운드로
SC-007의 5~10라운드 기준에 미달했다. 서버 수치·명세는 변경하지 않았으며,
담당자 검토·조정 및 재측정 전까지 T047은 미완료로 유지한다.

**이관 (2026-11-07)**: 한 판의 구성이 004(지도 따라 토벌하기)에서 바뀌므로 SC-007의 밸런스 조정은 [004 US5](../004-ts-map-run/spec.md)(SC-006~SC-008)로 옮긴다. 004 US5가 끝나면 T047도 완료로 표시한다.

**004 US5에서 끝냄 (2026-11-10)**: 004에서 한 판을 지도 따라 여러 전투로 늘리고 몬스터 HP를 다시 맞췄다. 자동 플레이 20판 기준 3인 평균 23.0라운드·최종 승리 40%([004 research.md](../004-ts-map-run/research.md) 11번). 창 3개로 한 판을 직접 해 보고 체감이 괜찮음을 확인했다.
밸런스 조정과 재측정은 사용자 결정(2026-11-04)으로 003 그래픽 화면 뒤에 한다.

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: 001 T047 완료 후
- **Foundational (Phase 2)**: Setup 이후. 0단계(T002~T014)와 타이머(T015~T017)는 동시에. 전투 기본 틀(T018~T021)은 0단계가 합쳐진 뒤. 모든 사용자 이야기를 막는다
- **US1 (Phase 3)**: Foundational 이후
- **US2 (Phase 4)**: US1 이후 (차례 시작·끝 위에서 손패·기력이 돈다)
- **US3 (Phase 5)**: US1 이후. 피해 처리(`EffectResolver`)를 쓰므로 실제로는 US2 다음에 한다
- **Polish (Phase 6)**: 모든 이야기 이후

### 같은 파일을 고치는 할 일 (동시에 하면 안 됨)

- `Battle.java`: T021 → T026 → T027 → T036 → T040 → T041 → T042
- `GameLoop.java`: T011 → T028 → T029 → T036 → T043 → T045
- `ConsoleClient.java`: T030 → T037 → T044
- `BattleTest.java`: T024 → T032 → T038
- `BattleIntegrationTest.java`: T025 → T033 → T039
- `MessageCodecTest.java` / `MessageCodec.java`: T004, T011 (0단계 안에서)

### Within Each User Story

- 시험을 먼저 쓰고 실패하는 것을 확인한 뒤 구현한다
- 전투 규칙(`Battle`) → 서버 연결(`GameLoop`) → 콘솔 화면(`ConsoleClient`) 순서

---

## Parallel Example

```text
# Phase 2: jy의 0단계 시험·정의와 ts의 타이머는 동시에
T002 CardKindTest.java            [@jy]
T003 BattleEntriesTest.java       [@jy]
T004 MessageCodecTest.java        [@jy]
T005 Character.java               [@jy]
T006 TargetKind.java              [@jy]
T007 EffectKind.java              [@jy]
T010 MonsterAction.java           [@jy]
T015 ScheduledTurnTimerTest.java  [@ts]

# Phase 3 (US1): 단위 시험과 통합 시험은 동시에
T024 BattleTest.java (턴 순서)            [@ts]
T025 BattleIntegrationTest.java (2인 턴)  [@jy]

# Phase 4 (US2): 카드 더미 시험, 카드 효과 시험, 통합 시험은 동시에
T031 CardPileTest.java  [@ts]
T032 BattleTest.java    [@ts]
T033 BattleIntegrationTest.java  [@jy]
```

---

## Implementation Strategy

### MVP First (User Story 1만)

1. Phase 1 확인 → Phase 2 (0단계·타이머·기본 틀)
2. Phase 3 US1 (턴 순서·차례 검증·시간 초과)
3. **멈추고 확인**: 2인으로 `end`만 주고받아 차례가 돌고, 차례가 아닌 요청이 거절되고, 60초 뒤 자동으로 넘어가는지
4. 여기까지 커밋 → PR로 중간 검토

### 단계별 추가 (위 "분담과 진행 순서" 기준)

1. 0단계(jy 공통 정의) ∥ ts 타이머 → 각자 PR → 합치기
2. 1단계: ts·jy가 각자 가지에서 US1 → US2 → US3 순서로 진행, 이야기마다 PR → 서로 검토 → 합치기
3. 2단계: quickstart 전체 확인(ts·jy 함께)

### 커밋 단위 제안 (`<종류>: <내용>`)

- jy: `feat: 카드·몬스터 정의와 전투 메시지 추가` (0단계)
- ts: `feat: 턴 타이머` (T015~T017)
- ts: `feat: 전투 기본 틀` (T018~T021)
- ts / jy: `feat: 턴 순서와 차례 검증, 시간 초과` / `feat: 콘솔 전투 화면과 턴 통합 시험` (US1)
- ts / jy: `feat: 카드 사용과 효과 처리` / `feat: 카드 명령과 카드 통합 시험` (US2)
- ts / jy: `feat: 몬스터 행동과 승패 판정` / `feat: 결과 화면과 승패·끊김 시험` (US3)
- ts / jy: `chore: 서버 전투 로그` / `docs: README 전투 명령 추가` (마무리)

---

## Notes

- [P] = 다른 파일, 끝나지 않은 할 일에 의존하지 않음
- 모든 시험의 응답 대기는 시간 제한(최대 2초)을 둬서 시험이 멈추지 않게 한다. 60초 타이머는 통합 시험에서 기다리지 않는다(`FakeTurnTimer`로 단위 시험)
- 통신 규약(contracts/battle-protocol.md)과 다르게 구현해야 할 이유가 생기면, 구현을 멈추고 문서를 먼저 고친 뒤 상대 확인을 받는다
- JavaFX 화면은 이번 범위 밖이다. 별도 기능으로 명세부터 시작한다

---

description: "지도 따라 토벌하기(004-ts-map-run) 구현 할 일 목록"
---

# Tasks: 지도 따라 토벌하기 (ts-map-run)

**Input**: `specs/004-ts-map-run/`의 설계 문서

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/run-protocol.md, quickstart.md

**Tests**: 포함한다. 시험을 먼저 쓰고, 실패하는 것을 확인한 뒤 구현한다. 시험 대상은 `common` 정의, 서버 `run`·`battle` 로직, `RunView`·`RunLogText`, 콘솔 출력, 창 판단 클래스이다. JavaFX 화면 클래스는 quickstart 시나리오로 사람이 확인한다.

**Organization**: 기반(규약 v2와 공통 정의) → US1 지도·투표·전투 칸 → US2 보상 → US3 휴식·강화 → US4 창 화면 → US5 밸런스 순서이다. plan.md "PR 나누기"의 PR 1~6과 Phase 2~7이 하나씩 맞는다.

**분담 (plan.md, jy 확인함 #42)**: ts는 규약·`common`·서버·`RunView`·콘솔·측정 도구. jy는 창 화면. 각 할 일 끝에 `[@ts]`, `[@jy]`, `[@ts @jy]`로 담당을 표시한다.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: 동시에 해도 됨 (다른 파일, 끝나지 않은 할 일에 의존하지 않음)
- **[Story]**: 어느 사용자 이야기의 할 일인지 (US1~US5)
- 모든 경로는 저장소 루트 기준이다.

## 공통 규칙 (모든 할 일에 적용)

- 메시지 형식, 보내는 순서, 거절 코드는 `contracts/run-protocol.md`를 따른다. 바꿔야 하면 멈추고 상대와 상의한 뒤 문서부터 고친다(협업 규칙).
- 지도·투표 결과·보상 후보·강화·회복은 서버의 `Run`만 정한다. 클라이언트는 받은 값만 보관하고 보여 준다(원칙 I, FR-030).
- `Run`과 `Battle`은 순수 로직이다. 소켓·스레드·시간은 `GameLoop`만 안다(원칙 V). 시험에서는 `Random`에 시드를 넣는다.
- 수치(몬스터 HP·행동, 카드 효과, 마감 시간, 회복 비율)는 data-model.md의 시작값을 쓰고, 한 곳에 상수로 둔다. US5에서 바꾼다.
- 판단 클래스(`RunView`, `RunLogText`, `MapLayout`, 003의 판단 클래스들)는 `javafx`를 import하지 않는다. `WindowRulesTest`가 확인한다.
- 메시지 한 줄은 1024바이트를 넘지 않는다. 지도처럼 긴 메시지는 칸 11개 기준으로 길이를 시험한다.
- 기존 시험(001~003)은 바뀐 규칙에 맞춘 것 말고는 그대로 통과해야 한다(SC-010).

---

## Phase 1: Setup (시작 전 확인)

- [x] T001 `main`에서 `./gradlew.bat test`가 모두 통과하는지 확인하고, `specs/002-ts-turn-battle/tasks.md` T047과 `specs/003-ts-graphic-screens/tasks.md` T035에 "004 US5로 옮김"이 적혀 있는지 확인한다 [@ts]

---

## Phase 2: Foundational — 규약 v2와 공통 정의 (PR 1, jy 승인 필수)

**목표**: 모든 이야기가 쓰는 공통 정의(카드 19종과 강화, 몬스터 4종, 칸 종류, 새 메시지·거절 코드, 버전 2)를 만든다. 서버·클라이언트 동작은 아직 바꾸지 않는다(컴파일이 되도록 쓰는 곳만 맞춘다).

**⚠️ 이 Phase가 끝나고 합쳐져야 US1~US4를 시작할 수 있다.**

### 시험 (먼저 쓰고 실패 확인)

- [x] T002 [P] `common/src/test/java/chiikawa/common/model/CardRefTest.java`: `CardRef(kind, upgraded)`가 `"KONG"`↔`KONG`, `"KONG+"`↔`KONG` 강화로 읽고 쓰는지, 모르는 키·`"KONG++"`·빈 값은 `IllegalArgumentException`인지, 강화된 카드의 `displayName()`이 `"콩+"`인지, `upgrade()`가 이미 강화된 카드에서 `IllegalStateException`인지 시험한다 [@ts]
- [x] T003 [P] `common/src/test/java/chiikawa/common/model/CardKindTest.java`에 더한다: 19종이 data-model 3번 표의 비용·대상·효과와 같은지, 새 6종(`TEARY_PUNCH`, `CHEER_SONG`, `BIG_HIT`, `RALLY`, `YAHA`, `RAMPAGE`), 강화 효과가 규칙("피해·보호막·회복 +3, 여러 번 때리는 피해는 한 번에 +1, 강화(BUFF) +2, 기력 +1, HP 잃기는 그대로", 비용 그대로)과 표의 "강화 효과" 열에 맞는지, `CardKind.pool(Character)`가 표의 캐릭터 행(치이카와·하치와레 6종, 우사기 7종)이고 겹치지 않는지 시험한다 [@ts]
- [x] T004 [P] `common/src/test/java/chiikawa/common/model/MonsterKindTest.java`: 4종의 이름(`고블린`, `키메라`, `데카츠요`, `아노코`, 공백·`:`·`,` 없음), 단계, 인원별 최대 HP(20/32/44, 24/38/52, 50/85/120, 90/150/210), 행동 순서, 그림 파일 이름이 종류 키(`GOBLIN` 등)와 같다는 것을 전제로 하고, FR-013(같은 인원에서 최대 HP와 가장 센 한 번의 공격이 일반 < 중간보스 < 최종보스, 최종보스만 가진 행동이 하나 이상)을 시험한다. `MonsterAction` 10종의 효과 종류·수치와 설명 글자(예: `SMASH` → "한 명에게 피해 14")도 확인한다 [@ts]
- [x] T005 [P] `common/src/test/java/chiikawa/common/protocol/RunEntriesTest.java`: 지도 칸(`1-1:BATTLE:GOBLIN`, `2-1:REST:-`), 길(`1-1:2-1`), 투표(`태식:2-1`), 선택지(`r1:KONG`, `c7:GUARD+`), 칸 번호 목록을 읽고 쓰는지, 빈 목록, 형식 오류 때 `IllegalArgumentException`인지(`BattleEntries`와 같은 규칙) 시험한다 [@ts]
- [x] T006 [P] `common/src/test/java/chiikawa/common/protocol/RunMessageTest.java`: `VOTE`, `CHOOSE`, `RUN_MAP`, `RUN_STATE`, `CHOICES`, `RUN_LOG`를 만들고 `MessageCodec`으로 한 줄로 바꿨다가 되읽어 같은지, 칸 11개 지도의 `RUN_MAP`이 1024바이트 안인지, `BATTLE_STATE` 끝에 `monsterKind`가 붙는지, `HAND`에 `c3:KONG+`가 오는지 시험한다. contracts의 예시 줄을 그대로 쓴다 [@ts]
- [x] T007 [P] `common/src/test/java/chiikawa/common/protocol/ProtocolTest.java`를 바꾼다: `Protocol.VERSION == 2`, 새 거절 코드 5개(`NOT_VOTING`, `NODE_INVALID`, `NOT_CHOOSING`, `ALREADY_CHOSEN`, `OPTION_INVALID`)가 있고 안내 문구가 contracts 표와 같은지 [@ts]

### 구현

- [x] T008 [P] `common/src/main/java/chiikawa/common/model/CardKind.java`: 새 6종을 data-model 3번 표대로 더하고, 강화 효과(`upgradedEffects()`, `upgradedDescription()`)를 규칙 하나로 계산하는 메서드와 캐릭터별 카드 묶음 `pool(Character)`(시작 덱의 카드 종류 + 새 2종)을 더한다. 기존 13종의 기본 수치는 바꾸지 않는다 [@ts]
- [x] T009 [P] `common/src/main/java/chiikawa/common/model/CardRef.java`(새로): record `CardRef(CardKind kind, boolean upgraded)`, `parse(String)`/`key()`("KONG+"), `displayName()`, `cost()`, `target()`, `effects()`, `description()`(강화면 강화 값), `upgrade()` [@ts]
- [x] T010 [P] `common/src/main/java/chiikawa/common/model/NodeKind.java`(새로): `BATTLE`, `REST`, `UPGRADE`, `MID_BOSS`, `FINAL_BOSS`와 화면 이름(일반 전투, 휴식, 강화, 중간보스, 최종보스) [@ts]
- [x] T011 `common/src/main/java/chiikawa/common/model/MonsterAction.java`: 행동 10종(`CLUB`, `CACKLE`, `POUNCE`, `HARDEN`, `PUNCH`, `SWING`, `CHARGE`, `ROAR`, `SMASH`, `QUAKE`)을 효과(한 명 피해 / 모두 피해 / 보호막 / 다음 공격 강화, 둘 이상 가능)와 수치로 정의하고 `description()`을 수치로 만든다. 기존 `PUNCH`·`SWING`·`CHARGE`의 설명 글자는 그대로 나와야 한다 [@ts]
- [x] T012 `common/src/main/java/chiikawa/common/model/MonsterKind.java`(새로): `GOBLIN`, `CHIMERA`, `DEKATSUYO`, `ANOKO`와 이름, 단계(`NORMAL`/`MID_BOSS`/`FINAL_BOSS`), `maxHp(int playerCount)`(1~3 밖이면 예외), 행동 순서 `pattern()`, `normals()`(일반 몬스터 목록). 그림 경로는 클라이언트 `ImagePaths`가 종류 키로 만든다 [@ts]
- [x] T013 [P] `common/src/main/java/chiikawa/common/protocol/RejectCode.java`와 `Protocol.java`: 새 거절 코드 5개와 문구, `VERSION = 2` [@ts]
- [x] T014 `common/src/main/java/chiikawa/common/protocol/MessageType.java`와 `Message.java`: 새 종류 6개, 키 상수(`node`, `option`, `nodes`, `edges`, `phase`, `floor`, `path`, `options`, `votes`, `waiting`, `totalRounds`, `kind`, `event`, `target`, `value`, `monsterKind`), 만들기 메서드 `vote`, `choose`, `runMap`, `runState`, `choices`, `runLog`. `battleState`에 `monsterKind`를 끝 항목으로 더한다 [@ts]
- [x] T015 `common/src/main/java/chiikawa/common/protocol/RunEntries.java`(새로): `MapNode(id, floor, kind, monster)`, `MapEdge(from, to)`, `Vote(nickname, node)`, `ChoiceOption(id, CardRef)` record와 목록 읽기·쓰기. `BattleEntries.HandCard`는 `CardKind` 대신 `CardRef`를 쓰게 바꾼다(`common/src/main/java/chiikawa/common/protocol/BattleEntries.java`) [@ts]
- [x] T016 서버·클라이언트가 그대로 동작하게 맞춘다: `HandCard`는 `(id, kind)` 생성자를 남겨 기존 코드를 바꾸지 않고, `server/src/main/java/chiikawa/server/GameLoop.java`는 판이 없는 동안 `VOTE`→`NOT_VOTING`, `CHOOSE`→`NOT_CHOOSING`(입장 전이면 `NOT_JOINED`), 새 서버 메시지 종류→`UNKNOWN_COMMAND`로 답한다(`GameLoopTest`). 기존 시험의 `HELLO version=1`은 2로 바꾼다. `Battle`의 `monsterKind`와 몬스터 종류는 US1(T028·T029)에서 바꾼다 [@ts]
- [x] T017 `./gradlew.bat test`가 모두 통과하는지 확인하고 PR 1을 연다. PR 본문에 jy가 볼 것(규약 v2 문서와 실제 형식이 같은지, 새 카드 이름)을 적는다 [@ts]
- [x] T018 PR 1을 검토하고 승인한다. 형식을 바꾸고 싶으면 이 PR에서 정한다 [@jy]

**Checkpoint**: 공통 정의와 버전 2가 준비됨. 게임은 아직 002처럼 전투 한 번이다.

---

## Phase 3: User Story 1 — 지도를 보고 투표로 길을 골라 최종보스까지 (Priority: P1) 🎯 MVP (PR 2)

**목표**: 게임이 시작되면 지도가 오고, 투표로 칸을 골라 전투 칸·보스 칸을 차례로 싸워 최종 승리 또는 패배로 끝난다. HP는 전투 사이에 이어진다. 보상·휴식·강화는 아직 없다(휴식·강화 칸은 지나가기만 함).

**Independent Test**: 콘솔 2개로 시작해 같은 지도(`map`)가 보이고, 서로 다른 칸에 투표하면 FR-007대로 한 칸으로 가며, 전투를 이기면 다음 층 투표로, 3층·5층은 투표 없이 보스로 가고, 최종보스를 이기면 최종 승리로 끝나는지 본다.

### 시험 (먼저 쓰고 실패 확인)

- [x] T019 [P] [US1] `server/src/test/java/chiikawa/server/run/RunMapTest.java`: 시드 100개로 만든 지도가 모두 data-model 2번을 지키는지 시험한다 — 층별 칸 수("1층 2~3, 2층 2~3, 3층 1, 4층 2~3, 5층 1"), 칸 종류("2층·4층은 `BATTLE` 1개 이상, `REST`·`UPGRADE` 중 1개 이상"), 길("1층 각 칸 → 2층 1~2칸, 2층 모든 칸은 들어오는 길 1개 이상, 2층 전부 → `3-1`, `3-1` → 4층 전부, 4층 전부 → `5-1`"), 일반 전투 칸만 일반 몬스터, 보스 칸 몬스터, 모든 칸이 시작에서 닿고 `5-1`까지 이어짐(SC-002) [@ts]
- [x] T020 [P] [US1] `server/src/test/java/chiikawa/server/battle/BattleSeatTest.java`: `Battle(List<Seat>, MonsterKind, Random)`이 시작 HP를 그대로 쓰고(최대 HP가 아님), 보호막·강화 0, 받은 덱 전체를 섞어 쓰며 카드 번호를 그대로 쓰는지, 끊긴 자리는 `LEFT`로 시작해 차례를 받지 않는지, 몬스터 HP가 `MonsterKind.maxHp(인원)`인지, 몬스터 종류별 행동(`CLUB` 6, `CACKLE` 다음 공격 +3, `HARDEN` 보호막 8, `ROAR`, `SMASH` 14, `QUAKE` 모두 8)이 처리되는지, 끝난 뒤 `seats()`로 남은 HP와 쓰러짐을 돌려주는지 시험한다 [@ts]
- [x] T021 [P] [US1] `server/src/test/java/chiikawa/server/run/RunVoteTest.java`: FR-007/SC-003 — 모두 투표하면 바로 결정, 최다 득표 칸, 동점이면 P1의 칸, P1이 동점 칸에 안 찍었으면 `options` 순서상 첫 동점 칸, 아무도 안 고르면 첫 칸, 마감 전 투표 바꾸기, 끊긴 사람 표는 버리고 남은 사람이 다 찍었으면 바로 결정, `NOT_VOTING`(전투 중 투표), `NODE_INVALID`(이어지지 않은 칸·지난 층 칸), 늦게 온 `timeout(seq)`는 무시 [@ts]
- [x] T022 [P] [US1] `server/src/test/java/chiikawa/server/run/RunFlowTest.java`: 게임 시작 때 `RUN_MAP` → `RUN_STATE(VOTE, floor=0, node=START)` 순서, 칸 결정 때 `RUN_LOG(MOVE)` → `HAND` → `BATTLE_STATE` → `RUN_STATE(BATTLE)` 순서, 전투 승리 뒤 다음 층이 여럿이면 `VOTE`·하나면 투표 없이 보스 전투(FR-009), HP가 다음 전투로 이어짐(FR-014), 최종보스 승리 → `VICTORY`, 전원 쓰러짐 → `DEFEAT`(진 층 남음), 지도 중 `PLAY`·`END_TURN` → `NOT_IN_BATTLE`, 연결된 사람이 없으면 `DEFEAT`, `totalRounds` 합, 휴식·강화 칸은 `RUN_LOG(MOVE)`만 보내고 다음으로(US3 전 임시) [@ts]
- [x] T023 [P] [US1] `server/src/test/java/chiikawa/server/GameLoopBattleTest.java`(새 파일 대신 기존 시험을 투표 → 전투 흐름으로 고침): `FakeTurnTimer`로 투표 20초·차례 60초 마감이 `run.timerSeq()`가 바뀔 때마다 다시 맞춰지는지, 지난 번호의 시간 초과는 버리는지, `VOTE` 요청이 `Run`에 넘어가 거절이 본인에게만 가는지, 끊김 때 `ROOM_STATE`를 먼저 보내는지 시험한다. 기존 `GameLoopBattleTest`는 새 흐름(투표 뒤 전투)에 맞게 고친다 [@ts]
- [x] T024 [P] [US1] `client/src/test/java/chiikawa/client/RunViewTest.java`: `RUN_MAP`·`RUN_STATE`·`RUN_LOG`를 받으면 지도, 단계, 층, 칸, 지나온 길, 고를 칸, 투표, 남은 시간(받은 때부터 줄어듦), 총 라운드, 최근 기록 10개가 맞게 보관되는지 [@ts]
- [x] T025 [P] [US1] `client/src/test/java/chiikawa/client/RunLogTextTest.java`: `MOVE`("2-1 휴식 칸으로 갑니다"), `HEAL`, `REVIVE`, `GAIN`, `UPGRADE`, `SKIP` 문장과, 강화 카드 이름("콩+") [@ts]
- [x] T026 [P] [US1] `client/src/test/java/chiikawa/client/ConsoleRunTest.java`: `map`이 층별 칸·종류·길·지금 위치·고를 칸을 글자로 보이는지, `vote 1-2`가 `VOTE node=1-2`를 보내는지, 투표 현황·남은 시간 출력, 전투 상태에 "1층 · 일반 · 고블린"가 보이는지, `BATTLE_END` 뒤 게임이 끝나지 않고 `VICTORY`/`DEFEAT`에서 결과(최종 승리 또는 진 층, 지나온 길, 총 라운드)를 보이는지 [@ts]

### 구현

- [x] T027 [P] [US1] `server/src/main/java/chiikawa/server/battle/Seat.java`(새로): record `Seat(String nickname, Character character, int hp, int maxHp, List<Card> deck, boolean connected)` [@ts]
- [x] T028 [US1] `server/src/main/java/chiikawa/server/battle/Monster.java`: `MonsterKind`로 만들고(`Monster.of(kind, playerCount)`), 상수 대신 `MonsterAction`의 효과·수치로 행동한다. `toEntry()`는 종류의 이름을 쓴다 [@ts]
- [x] T029 [US1] `server/src/main/java/chiikawa/server/battle/Battle.java`·`BattlePlayer.java`·`Card.java`: 생성자 `Battle(List<Seat>, MonsterKind, Random)`을 더하고, 기존 `Battle(List<PlayerEntry>, Random)`은 "시작 덱, 최대 HP, `DEKATSUYO`"으로 새 생성자를 부르게 남긴다(research 2번). `seats()`로 전투 뒤 HP·쓰러짐을 돌려준다. 몬스터 행동 처리를 `Monster`의 정의로 바꾼다. `snapshot`에 `monsterKind` [@ts]
- [x] T030 [P] [US1] `server/src/main/java/chiikawa/server/run/RunMap.java`(새로): `generate(Random)`, 칸·길 조회(`node(id)`, `next(id)`, `firstFloor()`), `toMessage()`(`RUN_MAP`) [@ts]
- [x] T031 [P] [US1] `server/src/main/java/chiikawa/server/run/RunPlayer.java`(새로): 닉네임, 캐릭터, `hp`, `maxHp`, 덱(판 안에서 겹치지 않는 `c1`… 번호, 판 끝까지 같은 번호), `connected`, `down`, `toSeat()` [@ts]
- [x] T032 [P] [US1] `server/src/main/java/chiikawa/server/run/RunResult.java`(새로): sealed `Accepted(List<Outgoing> messages)` / `Rejected(RejectCode)`. `Outgoing`은 "모두에게" 또는 "한 사람에게" 보낼 메시지를 보낼 순서대로 담는다 [@ts]
- [x] T033 [US1] `server/src/main/java/chiikawa/server/run/Run.java`(새로): `start()`, `vote(nick, node)`, `play`/`endTurn`(전투에 넘김), `leave(nick)`, `timeout(seq)`, `timerSeq()`, `timerLimitMs()`, `snapshot(timeLeftMs)`. 단계 `VOTE`/`BATTLE`/`VICTORY`/`DEFEAT`, 투표 결정(data-model 1번 "투표 결정"), 칸 처리, 다음 칸이 하나면 바로 처리, 전투 끝나면 HP를 `RunPlayer`로 돌려받기, 휴식·강화 칸은 `MOVE`만 보내고 지나가기(US3에서 채움). 마감 상수 `VOTE_LIMIT_MS = 20000` [@ts]
- [x] T034 [US1] `server/src/main/java/chiikawa/server/GameLoop.java`: `battle` 대신 `run`을 갖고, `GAME_START` 뒤 `Run`을 만들고, `VOTE`·`PLAY`·`END_TURN`·`LEAVE`·끊김을 `Run`에 넘기고, `RunResult.Accepted`의 메시지를 순서대로 보낸다. 타이머는 `run.timerSeq()`가 바뀌면 `run.timerLimitMs()`로 다시 맞춘다(research 4번). 게임이 끝나는 기준을 `BATTLE_END`에서 `RUN_STATE`의 `VICTORY`/`DEFEAT`로 바꾼다 [@ts]
- [x] T035 [P] [US1] `client/src/main/java/chiikawa/client/RunView.java`(새로)와 `RunLogText.java`(새로): data-model 7번 [@ts]
- [x] T036 [US1] `client/src/main/java/chiikawa/client/BattleView.java`: `monsterKind`를 보관하고, 새 전투의 첫 `BATTLE_STATE`(라운드 1)를 받으면 지난 전투 기록을 비운다 [@ts]
- [x] T037 [US1] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`: `RunView`를 쓰고, `map`·`vote <칸>` 명령, 투표 현황·이동 기록 출력, 전투 상태 머리에 층·칸 종류·몬스터 이름, `BATTLE_END`에서 끝내지 않고 `VICTORY`/`DEFEAT`에서 결과 출력, 도움말 갱신 [@ts]
- [x] T038 [US1] 창이 깨지지 않게 최소한만 맞춘다: `client/src/main/java/chiikawa/client/window/GameSession.java`가 `RunView`를 갖고, `RESULT` 화면 기준을 `RUN_STATE`의 `VICTORY`/`DEFEAT`로 바꾸고, 투표 중에는 전투 화면 대신 "지도 화면 준비 중" 알림을 둔다(지도 화면은 US4). `client/src/test/java/chiikawa/client/window/GameSessionBattleTest.java`를 맞춘다 [@ts]
- [x] T039 [US1] `./gradlew.bat test` 통과, 서버 + 콘솔 2개로 quickstart 시나리오 E의 지도·투표·전투 부분과 시나리오 D 1번(이어지지 않은 칸 투표 거절)을 직접 확인하고 PR 2를 연다 [@ts]

**Checkpoint**: 콘솔로 지도를 따라 최종보스까지 한 판을 끝낼 수 있다(MVP). 창은 투표를 못 해 20초마다 첫 칸으로 간다.

**US1 확인 기록 (2026-11-09)**: `./gradlew.bat test` 모두 통과. 실제 서버에 자동 플레이 1·2·3명으로 지도 → 투표 → 전투 → 판 끝까지 진행(보상이 없어 4~5층에서 패배, 총 7~9라운드 — 길이는 US5에서 맞춘다). 콘솔로 `map`, `vote 9-9`(→ "갈 수 없는 칸입니다"), `vote 1-1`, 전투 머리말 "[1층 · 일반 전투] 키메라"을 확인했다.

---

## Phase 4: User Story 2 — 전투 승리 보상으로 덱 강화 (Priority: P1) (PR 3)

**목표**: 일반 전투·중간보스를 이기면 쓰러진 사람이 살아나고, 각자 카드 3장 중 하나를 덱에 넣거나 건너뛴다.

**Independent Test**: 혼자 1층 전투를 이기면 카드 3장이 보이고, `pick 1` 뒤 다음 전투 덱이 11장, `pick skip`이면 10장인지 본다. 2명일 때 한 명이 고르기 전에는 지도로 넘어가지 않는지 본다.

### 시험 (먼저 쓰고 실패 확인)

- [x] T040 [P] [US2] `server/src/test/java/chiikawa/server/run/RewardsTest.java`: 후보가 그 캐릭터의 카드 묶음 중 서로 다른 3종인지, 번호가 `r1`~`r3`인지, 중간보스 보상은 정확히 한 장이 강화된 카드인지(FR-018), 일반 전투 보상은 강화 카드가 없는지, 사람마다 따로 정해지는지(시드 여러 개) [@ts]
- [x] T041 [P] [US2] `server/src/test/java/chiikawa/server/run/RunRewardTest.java`: 전투 승리 뒤 `RUN_LOG(REVIVE)`(쓰러진 연결된 사람만, `maxHp × 20%` 내림·최소 1) → `RUN_STATE(REWARD, waiting=모두)` → 사람별 `CHOICES` 순서, `CHOOSE option=r2` → 덱에 카드 추가와 `RUN_LOG(GAIN)`·`waiting` 갱신, `SKIP` → 덱 그대로와 `RUN_LOG(SKIP)`, 모두 고르면 다음(투표 또는 보스), 30초 마감 때 안 고른 사람은 `SKIP`, 끊긴 사람은 건너뜀, 끊긴 사람은 살아나지 않음, 거절 `NOT_CHOOSING`(투표 중), `ALREADY_CHOSEN`, `OPTION_INVALID`(`r4`, 남의 번호), 보상 중 `PLAY` → `NOT_IN_BATTLE`, 최종보스 승리 뒤에는 보상 없이 `VICTORY` [@ts]
- [x] T042 [P] [US2] `client/src/test/java/chiikawa/client/RunViewTest.java`에 더한다: `CHOICES`를 보관하고 단계가 바뀐 `RUN_STATE`에서 비우는지, `waiting` 보관 [@ts]
- [x] T043 [P] [US2] `client/src/test/java/chiikawa/client/ConsoleRunTest.java`에 더한다: 보상 후보 출력("1. 콩 (피해 5)", 강화면 "콩+ (피해 8)"), `pick 2` → `CHOOSE option=r2`, `pick skip` → `CHOOSE option=SKIP`, 기다리는 사람 출력, 범위 밖 번호는 보내지 않고 안내 [@ts]

### 구현

- [x] T044 [P] [US2] `server/src/main/java/chiikawa/server/run/Rewards.java`(새로): 후보 3장 고르기(일반·중간보스) [@ts]
- [x] T045 [US2] `server/src/main/java/chiikawa/server/run/Run.java`: 단계 `REWARD`, 승리 뒤 부활, `choose(nick, option)`, 사람별 선택지·`picked`, 마감 상수 `CHOICE_LIMIT_MS = 30000`, 모두 고르면 다음 칸으로. `RunPlayer`에 카드 더하기(새 번호) [@ts]
- [x] T046 [US2] `server/src/main/java/chiikawa/server/GameLoop.java`: `CHOOSE` 요청을 `Run`에 넘긴다 [@ts]
- [x] T047 [US2] `client/src/main/java/chiikawa/client/RunView.java`·`console/ConsoleClient.java`: 선택지 보관과 `pick <번호|skip>` 명령, 보상 출력 [@ts]
- [x] T048 [US2] `./gradlew.bat test` 통과, 콘솔 2개로 quickstart 시나리오 B 4·5번(보상 기다리기, 쓰러진 사람 부활)과 시나리오 D 2·3번을 확인하고 PR 3을 연다 [@ts]

**Checkpoint**: 콘솔로 덱을 키우며 한 판을 끝낼 수 있다.

**US2 확인 기록 (2026-11-09)**: `./gradlew.bat test` 모두 통과. 실제 서버에 자동 플레이 1·2·3명(투표 첫 칸, 보상 첫 후보)으로 판 끝까지 진행해 전투마다 보상 기록(`GAIN`)과 중간보스 강화 카드(예: `FLURRY+`)를 확인했다. 창은 아직 고르지 못해 30초 뒤 건너뛴다("보상 화면은 준비 중" 알림, US4에서 바꿈).

---

## Phase 5: User Story 3 — 휴식 칸과 강화 칸 (Priority: P2) (PR 4)

**목표**: 휴식 칸에서 모두 회복하고, 강화 칸에서 각자 카드 한 장을 강화한다. 강화한 카드는 다음 전투에서 강화 효과로 처리된다.

**Independent Test**: 휴식 칸에서 HP가 `maxHp × 30%`(내림)만큼 오르고, 강화 칸에서 고른 카드가 다음 전투 손패에 "콩+"로 나오고 피해 8로 처리되는지 본다.

### 시험 (먼저 쓰고 실패 확인)

- [x] T049 [P] [US3] `server/src/test/java/chiikawa/server/battle/EffectResolverUpgradeTest.java`(새 파일): 강화된 카드가 강화 효과로 처리되는지(`KONG+` 피해 8, `COMBO+` 4 × 2, `URA+` 기력 +2·HP 2 잃음, `TEARY_PUNCH+` 피해 7·자신 보호막 6), `BATTLE_LOG`의 `action`이 `KONG+`인지 [@ts]
- [x] T050 [P] [US3] `server/src/test/java/chiikawa/server/run/RunRestUpgradeTest.java`: 휴식 — 연결된 사람만 `maxHp × 30%`(내림) 회복, 최대 HP를 넘지 않음, 사람마다 `RUN_LOG(HEAL, 실제 오른 값)`, 기다리지 않고 다음으로(다음 칸이 하나면 바로 처리). 강화 — `RUN_STATE(UPGRADE)` → 사람별 `CHOICES(kind=UPGRADE, 강화 안 된 내 카드 번호)`, `CHOOSE option=c7` → 그 카드 강화와 `RUN_LOG(UPGRADE, KONG+)`, 강화할 카드가 없으면 빈 선택지와 `SKIP`만 받음, 이미 강화된 카드·남의 카드 번호는 `OPTION_INVALID`, 30초 마감, 휴식·강화 중 `PLAY` → `NOT_IN_BATTLE` [@ts]
- [x] T051 [P] [US3] `client/src/test/java/chiikawa/client/ConsoleRunTest.java`에 더한다: 휴식 결과 출력, 강화 후보 출력(내 덱 카드 번호와 강화 뒤 효과), `pick c7`, 손패에 "콩+"와 강화 효과 표시 [@ts]

### 구현

- [x] T052 [US3] `server/src/main/java/chiikawa/server/battle/EffectResolver.java`·`Card.java`: 카드의 `CardRef.effects()`(강화면 강화 효과)로 처리하고, 기록의 `action`은 `CardRef.key()`로 쓴다 [@ts] — US1(T029)에서 함께 함. 확인은 `BattleSeatTest`의 강화 카드 시험
- [x] T053 [US3] `server/src/main/java/chiikawa/server/run/Run.java`: 휴식 처리(상수 `REST_HEAL_PERCENT = 30`), 단계 `UPGRADE`와 강화 선택(보상과 같은 선택 흐름을 함께 쓴다). 임시로 지나가던 휴식·강화 칸 처리를 바꾼다 [@ts]
- [x] T054 [US3] `client/src/main/java/chiikawa/client/console/ConsoleClient.java`: 휴식·강화 출력과 `pick c<번호>` [@ts]
- [x] T055 [US3] `./gradlew.bat test` 통과, 콘솔로 quickstart 시나리오 A 4번(휴식·강화)을 확인하고 PR 4를 연다 [@ts]

**Checkpoint**: 콘솔로 모든 칸 종류를 포함한 한 판을 끝낼 수 있다(US1~US3).

**US3 확인 기록 (2026-11-09)**: `./gradlew.bat test` 모두 통과. 실제 서버에 자동 플레이 1·2·3명(휴식·강화 칸 우선 투표)으로 판 끝까지 진행해 휴식 회복(`HEAL ts 9`)과 강화(`UPGRADE COMBO+`)를 확인했다. 세 판 모두 최종보스에서 패배, 총 7~9라운드 — US5에서 맞춘다.

---

## Phase 6: User Story 4 — 창에서 지도·투표·보상 보기 (Priority: P2) (PR 5)

**목표**: 창에 지도 화면과 보상·강화 화면을 더하고, 전투·결과 화면에 판 정보를 보인다.

**Independent Test**: 창 2개로 시작해 지도에서 칸을 눌러 투표하고, 상대 투표가 1초 안에 보이고, 전투 뒤 보상 카드를 눌러 고르면 지도로 돌아오는지 본다.

**시작 조건**: `MapLayout`(T056·T060)은 PR 1이 합쳐진 뒤 `RunView` 모양만 보고 먼저 시작할 수 있다. 나머지는 PR 2~4가 합쳐진 뒤.

### 시험 (먼저 쓰고 실패 확인)

- [x] T056 [P] [US4] `client/src/test/java/chiikawa/client/window/MapLayoutTest.java`: 층마다 칸의 가로 위치(칸 수에 맞게 가운데 정렬), 아래(1층)에서 위(5층)로 쌓기, 칸별 표시 상태(지나옴 / 지금 위치 / 고를 수 있음 / 못 감), 칸별 투표한 닉네임 목록, 길의 양 끝 좌표 [@jy]
- [x] T057 [P] [US4] `client/src/test/java/chiikawa/client/window/GameSessionRunTest.java`: 화면 상태가 data-model 8번대로 바뀌는지(`RUN_STATE VOTE` → `MAP`, 첫 `BATTLE_STATE` → `BATTLE`, `REWARD`/`UPGRADE` → `CHOICE`, `VICTORY`/`DEFEAT` → `RESULT`, `BATTLE_END`는 화면을 안 바꿈), `vote(node)`·`choose(option)`·`skip()`이 맞는 메시지를 보내는지, 고른 뒤 "다른 사람을 기다리는 중" 상태, 거절 문구 [@jy]
- [x] T058 [P] [US4] `client/src/test/java/chiikawa/client/window/ImagePathsTest.java`·`WindowRulesTest.java`에 더한다: 몬스터 종류별 그림 경로(`images/monster/GOBLIN.png` …), `MapLayout`이 `javafx`를 import하지 않음 [@jy]

### 구현

- [x] T059 [US4] `client/src/main/java/chiikawa/client/window/ScreenState.java`·`GameSession.java`: `MAP`, `CHOICE` 추가, T038의 임시 알림을 없애고 `vote`, `choose`, `skip` 조작 [@jy]
- [x] T060 [P] [US4] `client/src/main/java/chiikawa/client/window/MapLayout.java`(새로): 판단 클래스 [@jy]
- [x] T061 [US4] `client/src/main/java/chiikawa/client/window/MapPane.java`(새로): 칸을 종류별 모양·이름으로, 길, 지나온 칸·지금 위치·고를 칸 강조, 칸 위 투표한 사람, 남은 시간, 최근 판 기록(휴식 결과 포함). 고를 수 있는 칸을 누르면 투표 [@jy]
- [x] T062 [US4] `client/src/main/java/chiikawa/client/window/ChoicePane.java`(새로): 보상·강화 후보 카드(이름, 비용, 효과, 강화면 "+"), 건너뛰기 버튼, 고른 뒤 기다리는 사람 목록, 남은 시간. 버튼에 접근 가능한 이름을 붙인다 [@jy]
- [x] T063 [US4] `client/src/main/java/chiikawa/client/window/BattlePane.java`·`ImagePaths.java`: 위쪽에 "1층 · 일반 / 중간보스 / 최종보스"와 몬스터 이름, 종류별 그림(없으면 이름 글자, 이름이 잘리지 않게) [@jy]
- [x] T064 [US4] `client/src/main/java/chiikawa/client/window/ResultPane.java`: 최종 승리 또는 "N층에서 패배", 지나온 길, 총 라운드 [@jy]
- [x] T065 [US4] `client/src/main/java/chiikawa/client/window/GameWindow.java`와 `client/src/main/resources/window/game.css`: 새 화면 연결, 칸 종류별 색, 003 화면들과 같은 모양 [@jy]
- [x] T066 [US4] `./gradlew.bat test` 통과, 창 2개로 quickstart 시나리오 A·B를 확인하고 PR 5를 연다 [@jy]

**Checkpoint**: 창으로도 한 판을 끝까지 할 수 있다.

---

## Phase 7: User Story 5 — 알맞은 길이와 난이도 (Priority: P3) (PR 6)

**목표**: 자동 플레이로 1·2·3인을 재고, SC-006~SC-008에 들도록 수치를 맞춘다. 002 T047과 003 T035를 함께 끝낸다.

**Independent Test**: `RunBalance 3 20`의 결과가 "3인 20판 총 라운드 평균 15~30, 최종 승리 30~80%, 중간보스 전 패배 30% 이하", `RunBalance 1 20`·`RunBalance 2 20`의 최종 승리가 20~90%이다.

- [x] T067 [US5] `tools/verification/RunBalance.java`(새로): 서버 로직만으로 한 판을 자동으로 돌린다 — 투표는 무작위, 보상은 첫 후보, 강화는 첫 카드, 카드는 쓸 수 있는 것부터, 대상은 몬스터 또는 HP가 가장 낮은 아군. 인원과 판 수를 받아 총 라운드 평균, 최종 승리 비율, 진 층 분포를 출력한다. 실행 방법은 quickstart "밸런스 측정" [@ts]
- [x] T068 [US5] 시작값으로 1·2·3인 20판씩 재고 결과를 `specs/004-ts-map-run/research.md`에 "11. 밸런스 측정" 절로 적는다 [@ts]
- [x] T069 [US5] 기준을 못 맞추면 몬스터 수치(`common/src/main/java/chiikawa/common/model/MonsterKind.java`, `MonsterAction.java`)를 먼저, 그다음 마감·회복 비율(`server/src/main/java/chiikawa/server/run/Run.java`)을 바꾸고 다시 잰다. 바꾼 값은 `data-model.md` 표에 반영하고, 숫자를 고정한 시험(T004, T020 등)을 함께 고친다 [@ts @jy]
- [x] T070 [US5] 맞춘 수치로 창 3개 한 판을 직접 해 보고 체감이 괜찮은지 확인한다. `specs/002-ts-turn-battle/tasks.md` T047과 `specs/003-ts-graphic-screens/tasks.md` T035를 "004 US5에서 끝냄"으로 체크하고 PR 6을 연다 [@ts @jy]

**US5 측정 기록 (2026-11-09)**: `RunBalance`로 시작값을 재니 1인 승리 5%, 3인 승리 95%·평균 14.0라운드로 기준 밖이었다. 몬스터 HP만 바꿔(3인 크게 올림, 1인 보스 내림) 20판 기준 1인 40%, 2인 65%, 3인 40%·평균 23.0라운드로 맞췄다(research.md 11번). 숫자를 고정한 시험(MonsterKindTest, MonsterTest, BattleTest)을 고쳤고 `./gradlew.bat test` 모두 통과. T070(창 3개로 직접 해 보기)은 US4 뒤에 한다.

**창 직접 확인 기록 (2026-11-10)**: #50·#51이 합쳐진 main으로 서버와 창 3개를 띄워 ts가 한 판을 직접 했다. 지도 투표, 전투, 보상·강화, 결과 화면까지 진행했고 체감이 괜찮았다(T066·T070). 002 T047과 003 T035를 "004 US5에서 끝냄"으로 체크했다.

**Checkpoint**: 한 판 길이와 난이도가 성공 기준 안에 든다.

---

## Phase 8: Polish & Cross-Cutting

- [x] T071 [P] `README.md`: 게임 진행(지도, 투표, 보상, 휴식, 강화), 콘솔 명령(`map`, `vote`, `pick`), 몬스터 4종을 적는다 [@ts]
- [x] T072 [P] `client/src/main/resources/images/SOURCES.md`에 몬스터 그림 4종의 출처를 채운다(그림이 모였을 때, 003 T032와 함께) [@ts]
  - **확인 기록 (2026-11-11)**: 몬스터 그림 4종(`GOBLIN`, `CHIMERA`, `DEKATSUYO`, `ANOKO`)의 출처를 SOURCES.md에 적었다(003 T032 기록 참고).
- [ ] T073 quickstart 시나리오 A~E를 창·콘솔로 모두 확인하고, SC-004(투표·이동이 1초 안에, 20번)와 SC-009(지도 화면 10초 안에 이해, 3명)를 잰다. 003 T034(최종 확인)도 이때 함께 하고 체크한다 [@ts @jy]
- [ ] T074 `./gradlew.bat test` 최종 통과 확인(SC-010) [@ts]

---

## Dependencies & Execution Order

### Phase 순서

- **Phase 1 → Phase 2(PR 1)**: 기반이 합쳐져야 모든 이야기를 시작한다.
- **US1(PR 2)**: Phase 2 뒤. 다른 이야기에 의존하지 않는다. MVP.
- **US2(PR 3)**: US1의 `Run` 위에 쌓는다.
- **US3(PR 4)**: US2의 선택 흐름(`CHOOSE`, `CHOICES`)을 함께 쓴다.
- **US4(PR 5)**: `MapLayout`은 Phase 2 뒤 바로, 화면 연결은 US1~US3 뒤.
- **US5(PR 6)**: US1~US3 뒤(측정은 서버 로직만 필요). 창 체감 확인은 US4 뒤.
- **Polish**: 모두 끝난 뒤. T072는 그림이 모이는 대로.

### 이야기 안의 순서

- 시험 → (실패 확인) → 공통 값 → `battle` 수정 → `run` → `GameLoop` → 클라이언트 → 직접 확인.

### 동시에 할 수 있는 것

- Phase 2: T002~T007(시험)끼리, T008·T009·T010·T013끼리.
- US1: T019~T026(시험)끼리, T027·T030·T031·T032·T035끼리.
- US2·US3: 시험끼리.
- **ts와 jy**: ts가 US1~US3(서버·콘솔)을 하는 동안 jy는 T056·T060(`MapLayout`)을 먼저 한다.

## Parallel Example: User Story 1

```text
# 시험 먼저 (서로 다른 파일)
T019 RunMapTest       T020 BattleSeatTest    T021 RunVoteTest
T022 RunFlowTest      T023 GameLoopRunTest   T024 RunViewTest
T025 RunLogTextTest   T026 ConsoleRunTest

# 그다음 서로 의존하지 않는 새 클래스
T027 Seat   T030 RunMap   T031 RunPlayer   T032 RunResult   T035 RunView·RunLogText
```

## Implementation Strategy

### MVP 먼저 (PR 1 + PR 2)

1. Phase 2로 규약과 공통 정의를 합의하고 합친다.
2. US1로 지도·투표·전투 칸을 콘솔에서 끝까지 되게 한다.
3. **멈추고 확인**: 콘솔 2개로 한 판을 끝까지 해 본다.

### 하나씩 더하기

- PR 3(보상) → PR 4(휴식·강화) → PR 5(창) → PR 6(밸런스). PR마다 시험이 모두 통과하고 그때까지의 기능으로 한 판을 끝낼 수 있어야 한다.

## Notes

- PR마다 jy가 검토한다. 규약 문서(`contracts/run-protocol.md`)를 바꾸는 PR은 둘 다 확인한다.
- 커밋은 할 일 하나 또는 묶음마다 `종류: 내용`으로 한다.
- 수치는 시작값이다. US5 전에는 수치를 바꾸지 않는다(시험이 흔들리지 않게).

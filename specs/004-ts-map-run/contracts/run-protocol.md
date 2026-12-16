# 통신 규약 v2: 지도 따라 토벌하기

[001 규약](../../001-ts-room-lobby/contracts/protocol.md)과 [002 전투 규약](../../002-ts-turn-battle/contracts/battle-protocol.md)을 그대로 두고 **더한다**.
기본 규칙(UTF-8, 한 줄에 하나, 1024바이트, `종류 키=값|키=값`)은 같다.
**이 문서를 바꾸면 ts·jy 둘 다 확인해야 한다** (규칙 원칙 II, 협업 규칙).

## 버전

- `version`을 **2**로 올린다. 버전 1 클라이언트의 `HELLO`는 001 규칙대로 `VERSION_MISMATCH`로 거절하고 연결을 닫는다(research 3번).
- 콘솔과 창은 함께 버전 2를 따른다.

## 공통 표기

- **칸 번호**: `층-순서` (1~10층, 예: `1-2`, `10-1`). 시작 위치는 `START`.
- **칸 종류**: `BATTLE` / `REST` / `UPGRADE` / `MID_BOSS` / `FINAL_BOSS`.
- **몬스터 종류**: `MonsterKind` 키 (`GOBLIN`, `CHIMERA`, `DEKATSUYO`, `ANOKO`).
- **카드**: 종류 키, 강화되었으면 뒤에 `+` (예: `KONG`, `KONG+`). 002의 `HAND`·`BATTLE_LOG`의 카드 종류 자리에도 같은 표기를 쓴다.
- **판 단계**: `VOTE` / `BATTLE` / `REWARD` / `UPGRADE` / `VICTORY` / `DEFEAT`.

## 클라이언트 → 서버 (새로)

| 종류 | 항목 | 설명 |
|---|---|---|
| `VOTE` | `node=<칸 번호>` | 다음 칸 투표. 마감 전에는 다시 보내 바꿀 수 있다 |
| `CHOOSE` | `option=<후보 번호 \| SKIP>` | 보상(`r1`~`r3`) 또는 강화(내 덱 카드 번호 `c7` 등) 선택, 또는 건너뛰기. 한 번 고르면 바꿀 수 없다 |

```text
VOTE node=2-1
CHOOSE option=r2
CHOOSE option=c7
CHOOSE option=SKIP
```

## 서버 → 클라이언트 (새로)

| 종류 | 받는 대상 | 보내는 때 |
|---|---|---|
| `RUN_MAP` | 모두 | 게임 시작 때 한 번 (`GAME_START` 바로 뒤) |
| `RUN_STATE` | 모두 | 판 단계·위치가 바뀔 때, 투표가 바뀔 때 |
| `CHOICES` | 본인만 | 보상·강화가 시작될 때 |
| `RUN_LOG` | 모두 | 칸 이동, 회복, 부활, 카드 얻기, 강화, 건너뛰기마다 한 줄 |

### `RUN_MAP`

| 키 | 값 |
|---|---|
| `nodes` | `칸번호:칸종류:몬스터`를 `,`로 구분. 몬스터는 일반 전투 칸만, 나머지는 `-`. 보스 칸도 몬스터 키를 적는다 |
| `edges` | `아래칸:위칸`을 `,`로 구분. 시작 → 1층 길은 적지 않는다(1층은 모두 갈 수 있음) |

```text
RUN_MAP nodes=1-1:BATTLE:GOBLIN,1-2:BATTLE:CHIMERA,1-3:BATTLE:GOBLIN,2-1:REST:-,2-2:BATTLE:CHIMERA,3-1:MID_BOSS:DEKATSUYO,4-1:BATTLE:GOBLIN,4-2:UPGRADE:-,5-1:FINAL_BOSS:ANOKO|edges=1-1:2-1,1-2:2-1,1-2:2-2,1-3:2-2,2-1:3-1,2-2:3-1,3-1:4-1,3-1:4-2,4-1:5-1,4-2:5-1
```

(칸 11개 기준 약 400바이트)

### `RUN_STATE`

| 키 | 값 |
|---|---|
| `phase` | 판 단계 |
| `floor` | 지금 층 (시작 전 `0`) |
| `node` | 지금 칸 번호 (시작 전 `START`) |
| `path` | 지나온 칸 번호를 `,`로. 없으면 빈 값 |
| `options` | 고를 수 있는 칸 번호를 `,`로. `VOTE`가 아니면 빈 값 |
| `votes` | `닉네임:칸번호`를 `,`로. 투표한 사람만. `VOTE`가 아니면 빈 값 |
| `waiting` | `REWARD`·`UPGRADE`에서 아직 안 고른 닉네임을 `,`로. 아니면 빈 값 |
| `timeLeftMs` | 지금 마감(투표 20초, 선택 30초)까지 남은 시간. 마감이 없으면(`BATTLE`, 끝) `0` |
| `totalRounds` | 지금까지 전투 라운드 합 |

```text
RUN_STATE phase=VOTE|floor=1|node=1-2|path=1-2|options=2-1,2-2|votes=태식:2-1|waiting=|timeLeftMs=17350|totalRounds=4
```

### `CHOICES`

| 키 | 값 |
|---|---|
| `kind` | `REWARD` / `UPGRADE` |
| `options` | `번호:카드`를 `,`로. 보상은 `r1:KONG,r2:TEARY_PUNCH+,r3:CHEER`, 강화는 `c3:KONG,c7:GUARD`. 강화할 카드가 없으면 빈 값 |

### `RUN_LOG`

| 키 | 값 |
|---|---|
| `event` | `MOVE`(칸 이동) / `HEAL`(휴식 회복) / `REVIVE`(승리 뒤 부활) / `GAIN`(카드 얻음) / `UPGRADE`(카드 강화) / `SKIP`(건너뜀) |
| `target` | 닉네임. `MOVE`는 칸 번호 |
| `value` | `HEAL`·`REVIVE`는 실제로 오른 HP, `GAIN`·`UPGRADE`는 카드(`KONG+`), `MOVE`는 칸 종류, `SKIP`은 빈 값 |

```text
RUN_LOG event=MOVE|target=2-1|value=REST
RUN_LOG event=HEAL|target=지용|value=9
RUN_LOG event=GAIN|target=태식|value=RAMPAGE
```

## 기존 메시지에 더하는 것

| 메시지 | 바뀌는 것 |
|---|---|
| `BATTLE_STATE` | 항목 `monsterKind=<몬스터 종류>`를 끝에 더한다. `monster` 항목의 이름은 그 종류의 이름 |
| `HAND` | 카드 종류 자리에 강화 표기 `+`를 쓸 수 있다 (`c3:KONG+`) |
| `BATTLE_LOG` | `action`에 강화 카드(`KONG+`)와 새 몬스터 행동 키가 올 수 있다 |
| `BATTLE_END` | 뜻이 "전투 하나의 끝"으로 바뀐다. 판의 끝은 `RUN_STATE`의 `VICTORY`/`DEFEAT`로 안다 |

- `round`는 전투마다 1부터 다시 센다.
- 카드 번호(`c1`…)는 판 안에서 겹치지 않고, 같은 카드는 판이 끝날 때까지 같은 번호이다.

## 거절 코드 (새로)

| 코드 | 요청 | 안내 문구(예) | 연결 |
|---|---|---|---|
| `NOT_VOTING` | `VOTE` | 지금은 길을 고를 때가 아닙니다 | 유지 |
| `NODE_INVALID` | `VOTE` | 갈 수 없는 칸입니다 | 유지 |
| `NOT_CHOOSING` | `CHOOSE` | 지금은 고를 것이 없습니다 | 유지 |
| `ALREADY_CHOSEN` | `CHOOSE` | 이미 골랐습니다 | 유지 |
| `OPTION_INVALID` | `CHOOSE` | 고를 수 없는 항목입니다 | 유지 |

- 지도·보상·강화 중의 `PLAY`·`END_TURN`은 002의 `NOT_IN_BATTLE`이다.
- 입장 전 요청은 `NOT_JOINED`, 형식 오류(`node` 없음 등)는 `BAD_FORMAT`이다(001).
- 끊긴 사람은 요청을 보낼 수 없으므로 따로 코드가 없다.

## 보내는 순서

1. **게임 시작**: `GAME_START` → `RUN_MAP` → `RUN_STATE`(VOTE, 1층).
2. **투표가 바뀜**: `RUN_STATE`(모두).
3. **칸 결정**: `RUN_LOG`(MOVE) → 칸에 따라
   - 전투: `HAND`(첫 차례 본인) → `BATTLE_STATE` → `RUN_STATE`(BATTLE)
   - 휴식: `RUN_LOG`(HEAL, 사람마다) → 다음 칸이 하나면 3번을 이어서, 여럿이면 `RUN_STATE`(VOTE)
   - 강화: `RUN_STATE`(UPGRADE) → `CHOICES`(사람마다)
4. **전투 승리(보스 아님·중간보스)**: 002 순서(`BATTLE_LOG` → `HAND` → `BATTLE_STATE` → `BATTLE_END`) → `RUN_LOG`(REVIVE, 있으면) → `RUN_STATE`(REWARD) → `CHOICES`(사람마다).
5. **선택**: `RUN_LOG`(GAIN/UPGRADE/SKIP) → `RUN_STATE`(남은 사람 갱신). 모두 고르면 3번처럼 다음으로.
6. **끝**: 최종보스 승리·전원 쓰러짐은 002 순서 뒤 `RUN_STATE`(VICTORY/DEFEAT).

- 연결 끊김·`LEAVE`는 001 규칙대로 `ROOM_STATE`를 먼저 보내고 위 순서를 잇는다.

## 흐름 예시 (2명, 태식=우사기, 지용=치이카와)

```text
A,B ← GAME_START players=태식:USAGI:READY,지용:CHIIKAWA:READY
A,B ← RUN_MAP nodes=1-1:BATTLE:GOBLIN,1-2:BATTLE:CHIMERA,2-1:REST:-,2-2:BATTLE:GOBLIN,3-1:MID_BOSS:DEKATSUYO,...|edges=1-1:2-1,1-2:2-1,1-2:2-2,...
A,B ← RUN_STATE phase=VOTE|floor=0|node=START|path=|options=1-1,1-2|votes=|waiting=|timeLeftMs=20000|totalRounds=0
A   → VOTE node=1-2
A,B ← RUN_STATE phase=VOTE|...|votes=태식:1-2|timeLeftMs=15210|...
B   → VOTE node=1-2
A,B ← RUN_LOG event=MOVE|target=1-2|value=BATTLE
A   ← HAND cards=c1:COMBO,c3:SCRATCH,c5:COMBO,c8:DODGE,c9:URA
A,B ← BATTLE_STATE round=1|turn=태식|timeLeftMs=60000|result=ONGOING|monster=키메라:38:38:0:0:POUNCE|players=...|monsterKind=CHIMERA
A,B ← RUN_STATE phase=BATTLE|floor=1|node=1-2|path=1-2|options=|votes=|waiting=|timeLeftMs=0|totalRounds=0
... (002 전투) ...
A,B ← BATTLE_END result=VICTORY
A,B ← RUN_STATE phase=REWARD|floor=1|node=1-2|path=1-2|options=|votes=|waiting=태식,지용|timeLeftMs=30000|totalRounds=3
A   ← CHOICES kind=REWARD|options=r1:FLURRY,r2:YAHA,r3:DODGE
B   ← CHOICES kind=REWARD|options=r1:GUARD,r2:CHEER_SONG,r3:KONG
A   → CHOOSE option=r2
A,B ← RUN_LOG event=GAIN|target=태식|value=YAHA
A,B ← RUN_STATE phase=REWARD|...|waiting=지용|...
B   → CHOOSE option=SKIP
A,B ← RUN_LOG event=SKIP|target=지용|value=
A,B ← RUN_STATE phase=VOTE|floor=1|node=1-2|path=1-2|options=2-1,2-2|votes=|waiting=|timeLeftMs=20000|totalRounds=3
```

- 보물상자 칸은 `CHEST`이며 카드와 회복은 기존 기록을 사용한다. 유물은 `RUN_LOG event=CHEST_RELIC`로 칸 번호와 TeamOffer 유물 키를 전송한다.

- 상점은 칸과 단계 모두 `SHOP`이다. 개인 `CHOICES kind=SHOP`에는 `gold` 잔액과 후보 순서의 쉼표 구분 `prices`가 추가된다. 기존 CHOOSE와 SKIP을 사용하며 잔액 부족은 `NOT_ENOUGH_GOLD`로 거절한다. RUN_LOG는 GOLD(지급량)와 BUY(카드키:가격)를 사용한다.

### v10 개인 골드와 상점

개인 DECK에 gold가 포함된다. SHOP의 CHOICES에는 구매 가능한 팀 유물 relic과 새로고침 사용 시 refreshed=true가 추가된다. CHOOSE option으로 SHOP_HEAL, SHOP_REMOVE_카드번호, SHOP_RELIC, SHOP_REFRESH를 보낼 수 있다. 새로고침은 한 번만 허용하며 나머지 행동은 구매를 확정한다. 재접속하면 아직 선택하지 않은 사람만 현재 후보를 받는다.

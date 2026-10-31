# Data Model: 턴 관리와 카드 전투 (002-ts-turn-battle)

모든 전투 상태는 서버의 게임 스레드만 바꾼다. 클라이언트는 받은 `BATTLE_STATE`·`HAND`를 그대로 보여준다.
수치는 [spec.md](spec.md)의 "카드와 몬스터 기준값" 표를 따른다.

## 공통 (`common` 모듈) — 서버·클라이언트가 같이 쓰는 정의

### CharacterStats (캐릭터 기준값)

001의 `Character` enum에 최대 HP를 추가한다.

| 캐릭터 | 최대 HP |
|---|---|
| `CHIIKAWA` | 40 |
| `HACHIWARE` | 35 |
| `USAGI` | 30 |

### TargetKind (카드 대상 종류)

| 값 | 뜻 | `PLAY`의 `target` |
|---|---|---|
| `MONSTER` | 몬스터 | `@MONSTER` (생략하면 `@MONSTER`로 본다) |
| `ALLY` | 살아 있는 아군 한 명(자기 포함) | 아군 닉네임, 반드시 지정 |
| `ALL_ALLIES` | 살아 있는 아군 전원 | 지정하지 않는다 |
| `SELF` | 자기 자신 | 지정하지 않는다 |

### EffectKind (효과 종류)

| 값 | 인자 | 처리 |
|---|---|---|
| `DAMAGE` | 피해량, 횟수 | 횟수만큼 (피해량 + 사용자 강화)을 대상에게. 한 번마다 보호막 먼저, 남은 만큼 HP. 대상 HP 0이면 남은 타격 버림 |
| `SHIELD` | 양 | 대상 보호막 += 양 |
| `HEAL` | 양 | 대상 HP += 양, 최대 HP까지 |
| `BUFF` | 양 | 대상 강화 = 양 (이미 있으면 큰 값) |
| `GAIN_ENERGY` | 양 | 사용자 기력 += 양 |
| `LOSE_HP` | 양 | 사용자 HP -= 양 (보호막 무시), 0 아래로 내려가지 않음 |

- 효과는 카드에 적힌 순서대로 적용한다. 예: `반반` = `DAMAGE 7×1`(몬스터) → `SHIELD 5`(자신)
- 효과마다 적용 대상이 정해진다: 카드의 대상(`MONSTER`/`ALLY`/`ALL_ALLIES`) 또는 사용자 자신(`SELF` 효과는 항상 사용자).

### CardKind (카드 정의)

| 키 | 이름 | 비용 | 대상 | 효과 |
|---|---|---|---|---|
| `KONG` | 콩 | 1 | MONSTER | DAMAGE 5×1 |
| `GUARD` | 막기 | 1 | ALLY | SHIELD 6 |
| `CHEER` | 호호 | 1 | ALLY | HEAL 4 |
| `GUARD_ALL` | 다 같이 막기 | 2 | ALL_ALLIES | SHIELD 5 |
| `HIT` | 치기 | 1 | MONSTER | DAMAGE 6×1 |
| `CROUCH` | 웅크리기 | 1 | SELF | SHIELD 5 |
| `BOOST` | 북돋기 | 1 | ALLY | BUFF 3 |
| `HALF_HALF` | 반반 | 2 | MONSTER | DAMAGE 7×1, 자신 SHIELD 5 |
| `COMBO` | 연타 | 1 | MONSTER | DAMAGE 3×2 |
| `SCRATCH` | 할퀴기 | 1 | MONSTER | DAMAGE 6×1 |
| `DODGE` | 피하기 | 1 | SELF | SHIELD 4 |
| `FLURRY` | 난타 | 2 | MONSTER | DAMAGE 4×3 |
| `URA` | 우라! | 0 | SELF | GAIN_ENERGY 1, LOSE_HP 2 |

### MonsterAction (몬스터 행동)

| 키 | 이름 | 처리 |
|---|---|---|
| `CLAW` | 할퀴기 | 살아 있는 플레이어 중 무작위 한 명에게 DAMAGE (8 + 몬스터 강화)×1 |
| `SWEEP` | 휩쓸기 | 살아 있는 플레이어 모두에게 DAMAGE (5 + 몬스터 강화)×1 |
| `HUNKER` | 웅크리기 | 몬스터 SHIELD 10, 몬스터 BUFF 3 |

- 순서: `CLAW` → `SWEEP` → `HUNKER` → `CLAW` …
- 몬스터 강화는 몬스터의 다음 공격 행동(`CLAW`/`SWEEP`) 한 번에 쓰이고 사라진다. `SWEEP`은 대상마다 같은 값을 더한다.

## 서버 (`chiikawa.server.battle`) — 순수 로직

### Battle (전투)

| 항목 | 설명 |
|---|---|
| `players` | 들어온 순서대로의 `BattlePlayer` 목록 (1~3명) |
| `monster` | `Monster` 하나 |
| `round` | 1부터. 몬스터 차례가 끝날 때 1 늘어난다 |
| `turn` | 지금 차례: 플레이어 인덱스 또는 몬스터 |
| `turnSeq` | 차례가 바뀔 때마다 1 늘어나는 번호. 타이머가 지난 턴인지 확인할 때 쓴다 |
| `result` | `ONGOING` / `VICTORY` / `DEFEAT` |
| `random` | 덱 섞기·몬스터 대상용. 생성자로 받는다 |
| `nextCardId` | 카드 번호(`c1`, `c2`…) 발급용 |

**상태 전이**

```text
           start()                         마지막 살아 있는 플레이어 턴 종료
 (생성) ────────▶ P차례(i) ──턴 종료/시간 초과──▶ 다음 살아 있는 플레이어 차례 ─ ... ─▶ 몬스터 차례
                    ▲                                                                   │ 행동 후
                    └──────────────────────── round+1, 첫 살아 있는 플레이어 차례 ◀────────┘

 어느 상태에서든: 몬스터 HP 0 → VICTORY / 살아 있는 플레이어 0명 → DEFEAT  (즉시, 이후 모든 요청 거절)
```

**요청별 검사 순서** (처음 걸리는 코드로 거절, 코드는 [battle-protocol.md](contracts/battle-protocol.md))

`PLAY card=<id> [target=<대상>]`

0. 입장하지 않은 연결 → `NOT_JOINED` (001 규칙 그대로)
1. 전투가 없음(게임 시작 전) → `NOT_IN_BATTLE`
2. 전투가 끝남 → `BATTLE_OVER`
3. 요청자 차례가 아님(쓰러진 사람 포함) → `NOT_YOUR_TURN`
4. 손패에 그 번호의 카드가 없음 → `CARD_NOT_IN_HAND`
5. 기력 < 비용 → `NOT_ENOUGH_ENERGY`
6. 대상이 카드 대상 종류와 맞지 않음(필요한데 없음, 필요 없는데 있음, 없는 닉네임, 쓰러진 아군) → `TARGET_INVALID`
7. 통과 → 기력 차감 → 효과 순서대로 적용 → 카드를 버린 더미로 → 쓰러짐·승패 검사 → (사용자가 쓰러졌으면 다음 차례로)

`END_TURN`

0~3. 위 0~3과 같음
4. 통과 → 턴 끝 처리 → 다음 차례 (마지막이면 몬스터 행동 → 다음 라운드)

`시간 초과(turnSeq)` (타이머가 넣는 내부 작업)

- `turnSeq`가 지금 턴과 다르거나 전투가 끝났으면 무시. 같으면 `END_TURN`과 같이 처리한다.

`연결 끊김(닉네임)`

- 그 플레이어를 `LEFT`(쓰러짐과 같은 처리)로. 그 사람 차례였으면 다음 차례로. 승패 검사.

### BattlePlayer (전투 플레이어)

| 항목 | 규칙 |
|---|---|
| `nickname`, `character` | 001 방에서 가져온다 |
| `hp`, `maxHp` | 시작 HP = 캐릭터 최대 HP. 0 ≤ hp ≤ maxHp |
| `shield` | 0 이상. 자기 차례 시작 때 0 |
| `buff` | 0 이상. 공격 카드 한 장에 쓰이면 0 |
| `buffTurnsLeft` | 강화가 남는 "자기 차례 끝" 횟수. 남이 준 강화는 1(다음 자기 차례 끝에 사라짐), 자기 차례 중에 받은 강화는 2(이번 차례가 아니라 다음 차례 끝에 사라짐). spec의 "그 대상의 다음 차례가 끝날 때"를 따른다 |
| `energy` | 처음 0. 자기 차례 시작 때 3, 차례 끝에 0. 0 아래로 내려가지 않음 |
| `deck`, `hand`, `discard` | 카드(`id` + `CardKind`) 목록. 처음엔 시작 덱 10장을 섞어 `deck`에 |
| `state` | `ALIVE` / `DOWN`(HP 0) / `LEFT`(연결 끊김). `DOWN`·`LEFT`는 되돌아가지 않는다 |

**턴 시작**: `energy = 3`, `shield = 0`, 5장 뽑기 (덱이 모자라면 남은 것 → 버린 더미를 섞어 덱으로 → 나머지)
**턴 끝**: 손패 전부 → 버린 더미, `energy = 0`(남은 기력은 넘어가지 않음, FR-010), `buff`가 있으면 `buffTurnsLeft -= 1`, 0이 되면 `buff = 0`

### Monster (몬스터)

| 항목 | 규칙 |
|---|---|
| `name` | `큰괴물` (메시지에 쓰므로 공백·`:`·`,` 없음) |
| `hp`, `maxHp` | 인원별 45 / 80 / 110 |
| `shield` | 몬스터 차례 시작 때 0 |
| `buff` | 다음 공격 행동 한 번에 쓰이고 0 |
| `patternIndex` | 다음 행동 위치. 행동할 때마다 다음으로 |
| `intent` | 다음 행동(`MonsterAction`). 전투 시작 때와 몬스터 차례 끝에 정해지고 모두에게 예고 |

### BattleResult (처리 결과)

001의 `RoomResult`와 같은 모양.

- `Rejected(code)` — 요청자에게만 `REJECT`
- `Accepted(logs, toAll, toEach)` — `BATTLE_LOG` 목록(모두), `BATTLE_STATE`/`BATTLE_END`(모두), `HAND`(닉네임별 본인에게)
- 변화가 없으면 목록이 모두 비어 있다

## 클라이언트 (`chiikawa.client`) — 화면과 무관

### BattleView

`RoomView`처럼 받은 메시지만 보관한다.

- `BATTLE_STATE` → 라운드, 차례, 남은 시간(받은 시각 기준), 결과, 몬스터, 플레이어 목록
- `HAND` → 내 손패(`id`, `CardKind`)
- `BATTLE_LOG` → 최근 기록 몇 줄
- `BATTLE_END` → 결과

화면(콘솔 또는 JavaFX)은 `BattleView`만 보고 그린다. 카드 이름·설명은 `common`의 `CardKind`에서 가져온다.

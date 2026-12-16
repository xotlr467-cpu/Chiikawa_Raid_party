# 통신 규약 v1 추가: 턴 관리와 카드 전투

[001 통신 규약 v1](../../001-ts-room-lobby/contracts/protocol.md)에 **종류만 추가**한다. 기본 규칙(UTF-8, 한 줄에 하나, 1024바이트, `종류 키=값|키=값`)은 그대로이고 `version`은 1이다.
**이 문서를 바꾸면 ts·jy 둘 다 확인해야 한다** (규칙 원칙 II, 협업 규칙).

예전 클라이언트는 모르는 종류를 건너뛰므로(001 PR #9) 이 추가로 끊기지 않는다.

## 공통 표기

- **몬스터**는 `@MONSTER`로 쓴다. 닉네임에는 `@`를 쓸 수 없으므로 겹치지 않는다.
- **카드 번호**(`id`)는 전투 안에서 겹치지 않는 `c1`, `c2` … 형식이다.
- **카드 종류**는 `CardKind` 키(`KONG`, `HIT`, `COMBO` …), **몬스터 행동**은 `MonsterAction` 키(`CLAW`, `SWEEP`, `HUNKER`)이다. 목록은 [data-model.md](../data-model.md).

## 클라이언트 → 서버

| 종류 | 항목 | 설명 |
|---|---|---|
| `PLAY` | `card=<카드 번호>`, `target=<대상>` (선택) | 카드 사용. 대상: 몬스터 카드는 `@MONSTER`(생략 가능), 아군 한 명 카드는 닉네임(필수), 전원·자신 카드는 생략 |
| `END_TURN` | 없음 | 턴 종료 |

예시:

```text
PLAY card=c7
PLAY card=c12|target=지용
END_TURN
```

## 서버 → 클라이언트

| 종류 | 항목 | 받는 대상 | 보내는 때 |
|---|---|---|---|
| `BATTLE_STATE` | 아래 참고 | 방의 모두 | 전투 시작, 그리고 전투 상태가 바뀔 때마다 (전체 상태) |
| `HAND` | `cards=<손패 목록>` | 본인만 | 본인 손패가 바뀔 때마다 (턴 시작, 카드 사용, 턴 끝) |
| `BATTLE_LOG` | 아래 참고 | 방의 모두 | 카드 사용·몬스터 행동·쓰러짐·연결 끊김마다 한 줄 |
| `BATTLE_END` | `result=<VICTORY\|DEFEAT>` | 방의 모두 | 전투가 끝난 순간 한 번 |

### `BATTLE_STATE` 항목

| 키 | 값 |
|---|---|
| `round` | 라운드 번호 (1부터) |
| `turn` | 지금 차례: 닉네임, `@MONSTER`, 끝났으면 빈 값 |
| `timeLeftMs` | 지금 차례의 남은 시간(밀리초). 몬스터 차례·끝났으면 `0`. 클라이언트는 받은 때부터 줄여 가며 보여준다 |
| `result` | `ONGOING` / `VICTORY` / `DEFEAT` |
| `monster` | `이름:HP:최대HP:보호막:강화:다음행동` |
| `players` | 들어온 순서대로 `,`로 구분. 한 명은 `닉네임:캐릭터:HP:최대HP:보호막:강화:기력:손패장수:덱장수:버린장수:상태` |

- 상태: `ALIVE` / `DOWN`(쓰러짐) / `LEFT`(연결이 끊겨 쓰러짐)

### `HAND` 항목

- `cards`: `번호:카드종류`를 `,`로 구분. 손패가 비면 빈 값.

### `BATTLE_LOG` 항목

| 키 | 값 |
|---|---|
| `actor` | 행동한 쪽: 닉네임 또는 `@MONSTER` |
| `action` | 카드 종류 키, 몬스터 행동 키, `DOWN`(쓰러짐), `LEFT`(연결 끊김), `TIMEOUT`(시간 초과로 턴 종료) 중 하나 |
| `effects` | 일어난 변화를 `,`로 구분. 하나는 `대상:종류:양`. 종류는 `DAMAGE`(실제로 깎인 HP), `BLOCKED`(보호막이 막은 양), `SHIELD`, `HEAL`(실제로 오른 HP), `BUFF`, `ENERGY`, `LOSE_HP`. 없으면 빈 값 |

- 한 카드의 여러 번 피해는 타격마다 `DAMAGE`/`BLOCKED` 항목이 따로 들어간다.

## 거절 코드 (추가)

| 코드 | 요청 | 안내 문구(예) | 연결 |
|---|---|---|---|
| `NOT_IN_BATTLE` | `PLAY`, `END_TURN` | 아직 전투 중이 아닙니다 | 유지 |
| `BATTLE_OVER` | `PLAY`, `END_TURN` | 전투가 끝났습니다 | 유지 |
| `NOT_YOUR_TURN` | `PLAY`, `END_TURN` | 지금은 내 차례가 아닙니다 | 유지 |
| `CARD_NOT_IN_HAND` | `PLAY` | 손패에 없는 카드입니다 | 유지 |
| `NOT_ENOUGH_ENERGY` | `PLAY` | 기력이 부족합니다 | 유지 |
| `TARGET_INVALID` | `PLAY` | 대상을 다시 고르세요 | 유지 |

- 검사 순서는 [data-model.md](../data-model.md) "요청별 검사 순서"를 따른다.
- 형식 오류(`card` 없음 등)는 001 규칙대로 `BAD_FORMAT`이다.

## 보내는 순서

한 요청을 처리한 뒤 서버는 다음 순서로 보낸다.

1. `BATTLE_LOG` (일어난 일, 여러 줄일 수 있음 — 카드 → 쓰러짐 → 몬스터 행동 순)
2. `HAND` (손패가 바뀐 사람에게만)
3. `BATTLE_STATE` (모두)
4. `BATTLE_END` (끝났을 때만, 모두)

- 전투 중 연결 끊김·`LEAVE`는 001 규칙대로 `ROOM_STATE`(모두)를 **먼저** 보내고, 이어서 위 1~4를 보낸다.
- 입장하지 않은 연결의 `PLAY`·`END_TURN`은 001 규칙대로 `NOT_JOINED`이다.

- 전투 시작도 같은 순서이다: 001의 `GAME_START` 바로 다음에 `HAND`(P1 본인에게만) → `BATTLE_STATE`(모두).
- 손패는 자기 차례에만 있다. 차례가 아닌 사람의 손패는 비어 있다(턴 끝에 모두 버린 더미로 가므로).
- `BATTLE_STATE` 한 줄은 3인 기준 약 300바이트로 1024바이트 제한 안에 든다.

## 흐름 예시 (2명, 태식=우사기, 지용=치이카와)

```text
A,B ← GAME_START players=태식:USAGI:READY,지용:CHIIKAWA:READY
A   ← HAND cards=c1:COMBO,c3:SCRATCH,c5:COMBO,c8:DODGE,c9:URA
A,B ← BATTLE_STATE round=1|turn=태식|timeLeftMs=60000|result=ONGOING|monster=큰괴물:80:80:0:0:CLAW|players=태식:USAGI:30:30:0:0:3:5:5:0:ALIVE,지용:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE

B   → PLAY card=c11
B   ← REJECT request=PLAY|code=NOT_YOUR_TURN|message=지금은 내 차례가 아닙니다

A   → PLAY card=c1
A,B ← BATTLE_LOG actor=태식|action=COMBO|effects=@MONSTER:DAMAGE:3,@MONSTER:DAMAGE:3
A   ← HAND cards=c3:SCRATCH,c5:COMBO,c8:DODGE,c9:URA
A,B ← BATTLE_STATE round=1|turn=태식|timeLeftMs=52310|...|monster=큰괴물:74:80:0:0:CLAW|players=태식:USAGI:30:30:0:0:2:4:5:1:ALIVE,...

A   → END_TURN
A   ← HAND cards=
B   ← HAND cards=c11:GUARD,c13:KONG,c14:GUARD,c17:CHEER,c20:KONG
A,B ← BATTLE_STATE round=1|turn=지용|timeLeftMs=60000|...

B   → PLAY card=c11|target=태식
A,B ← BATTLE_LOG actor=지용|action=GUARD|effects=태식:SHIELD:6
...
B   → END_TURN
A,B ← BATTLE_LOG actor=@MONSTER|action=CLAW|effects=태식:BLOCKED:6,태식:DAMAGE:2
B   ← HAND cards=
A   ← HAND cards=...
A,B ← BATTLE_STATE round=2|turn=태식|timeLeftMs=60000|...|monster=큰괴물:74:80:0:0:SWEEP|...
```

(예시의 카드 번호와 손패 내용은 섞기 결과에 따라 달라진다.)

## 2026-12-16 전투 확장

- 서버는 `BATTLE_STATE`의 기존 필드 뒤에 해당하는 선택 필드를 순서대로 덧붙인다. 단일 공격이면 `intentTarget=<생존자 닉네임>`, 팀 구조 기회와 쓰러진 동료가 있으면 `rescueAvailable=true`를 보낸다. 필드가 없으면 각각 대상 미지정, 구조 불가로 처리한다.
- 내 턴에 `PLAY card=RESCUE|target=<닉네임>`으로 쓰러진 팀원 한 명을 구조한다. 한 판에 팀 1회, 기력 2가 필요하며 턴은 유지된다. 서버는 `BATTLE_LOG actor=<시전자>|action=RESCUE|effects=<대상>:HEAL:<회복량>` 다음에 갱신한 `BATTLE_STATE`를 보낸다.
- 일반 몬스터 키에 `ACORN`과 `SPORE`, 행동 키에 `ROLL`과 `SPORE_CLOUD`가 추가됐다. 새 키를 해석할 수 있도록 서버와 클라이언트를 함께 갱신한다.

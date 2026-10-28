# Data Model: 접속·방 관리 (001-ts-room-lobby)

모든 상태는 서버의 게임 스레드만 바꾼다(research.md 4번). 클라이언트는 서버가 보내준 `ROOM_STATE`를 그대로 보여준다.

## Character (캐릭터)

고정된 세 가지 값. `common` 모듈에 두어 서버와 클라이언트가 같이 쓴다.

| 값 | 화면 이름 | 유형 |
|---|---|---|
| `CHIIKAWA` | 치이카와 | 방어 · 회복 |
| `HACHIWARE` | 하치와레 | 균형 · 강화 |
| `USAGI` | 우사기 | 공격 · 연타 |

- 메시지에는 위 영문 값으로 쓴다. 대소문자는 구분하지 않고 받아서 대문자로 바꾼다.

## Player (플레이어) — 서버 쪽

| 항목 | 설명 | 규칙 |
|---|---|---|
| `nickname` | 방 안에서 플레이어를 구분하는 이름 | 1~12자, 한글·영문·숫자·`_`만. 방 안에서 중복 불가(FR-002, FR-006) |
| `character` | 고른 캐릭터 | 없을 수 있음. 방 안에서 중복 불가(FR-011) |
| `ready` | 준비 완료 여부 | `character`가 있을 때만 `true`가 될 수 있음(FR-013) |
| `joinOrder` | 들어온 순서 (1, 2, 3) | 목록 표시 순서이자 다음 기능의 턴 순서(P1→P2→P3) 기준 |

- 닉네임이 사실상 플레이어 ID 역할을 한다(방 하나, 중복 불가이므로).
- 연결(소켓, 보낼 큐)은 `ClientSession`이 따로 가지고, `Player`는 순수한 게임 상태만 가진다.

## Room (방) — 서버 쪽

| 항목 | 설명 |
|---|---|
| `phase` | `WAITING`(대기 중) 또는 `IN_GAME`(게임 시작됨) |
| `players` | 들어온 순서대로 정렬된 플레이어 목록, 최대 3명 |

### 상태 전이

```text
          모든 플레이어 준비 완료 (1~3명)
WAITING ─────────────────────────────────▶ IN_GAME
   ▲                                          │
   └──────────── 마지막 플레이어가 나감 ────────┘
                 (방을 처음 상태로 초기화)
```

- `WAITING`일 때만 입장·캐릭터 선택·준비 변경이 가능하다.
- `IN_GAME`에서 새 입장은 `GAME_IN_PROGRESS`로 거절한다(FR-007).
- `IN_GAME`에서 플레이어가 나가면 목록에서 빠진다. 전투 중 나간 플레이어 처리는 다음 기능에서 정한다.
- 방이 비면 `phase`를 `WAITING`으로 되돌린다(FR-009).

### 규칙 (요청별 검사 순서)

요청은 아래 순서로 검사하고, 처음 걸리는 규칙의 거절 코드를 돌려준다. 코드는 [contracts/protocol.md](contracts/protocol.md) 참고.

**입장 (`HELLO`)**

1. 이미 입장한 연결 → `ALREADY_JOINED`
2. 프로토콜 버전이 다름 → `VERSION_MISMATCH`
3. 닉네임 규칙 위반 → `NICKNAME_INVALID`
4. `phase == IN_GAME` → `GAME_IN_PROGRESS`
5. 플레이어 3명 → `ROOM_FULL`
6. 같은 닉네임 있음 → `NICKNAME_TAKEN`
7. 통과 → 목록 맨 뒤에 추가, `joinOrder` 부여

**캐릭터 선택 (`SELECT`)**

1. 입장 전 → `NOT_JOINED`
2. `phase == IN_GAME` → `GAME_IN_PROGRESS`
3. 없는 캐릭터 이름 → `CHARACTER_INVALID`
4. 준비 완료 상태 → `ALREADY_READY`
5. 다른 플레이어가 이미 고름 → `CHARACTER_TAKEN`
6. 통과 → 캐릭터 설정(이전 캐릭터는 자동으로 풀림). 같은 캐릭터를 다시 고르면 변화 없이 성공

**준비 완료 (`READY`) / 준비 취소 (`UNREADY`)**

1. 입장 전 → `NOT_JOINED`
2. `phase == IN_GAME` → `GAME_IN_PROGRESS`
3. `READY`인데 캐릭터 없음 → `NO_CHARACTER`
4. 통과 → `ready` 변경. 이미 같은 상태면 변화 없이 성공

**나가기 (`LEAVE` 또는 연결 끊김)**

- 플레이어를 목록에서 빼고(캐릭터·준비도 함께 사라짐), 남은 플레이어의 `joinOrder`를 1부터 다시 매긴다.

### 게임 시작 조건

상태가 바뀔 때마다(입장, 선택, 준비, 나가기 뒤) 검사한다.

- `phase == WAITING` 이고
- 플레이어가 1명 이상이고
- 모든 플레이어가 `ready == true`

→ `phase = IN_GAME`, 모두에게 `ROOM_STATE`와 `GAME_START`를 보낸다(FR-015, FR-016).

나가기 뒤에도 검사하므로, "준비 안 한 사람이 나가서 남은 사람이 모두 준비 완료" 상황에서도 시작된다(명세 예외 상황).

## ClientSession (연결) — 서버 쪽

게임 상태가 아니라 연결 관리용이다.

| 항목 | 설명 |
|---|---|
| `socket` | 클라이언트 소켓 |
| `outbox` | 보낼 메시지 큐. 쓰기 스레드가 꺼내서 보낸다 |
| `nickname` | 입장에 성공하면 설정, 그 전에는 없음 |

## RoomView (방 상태 알림) — 클라이언트 쪽

서버가 보낸 `ROOM_STATE`를 해석한 값. 클라이언트는 이것만 보고 화면을 그린다.

- `phase`
- 플레이어 목록: 닉네임, 캐릭터(없으면 비어 있음), 준비 여부, 순서
- 내 닉네임(입장 성공 시 `WELCOME`으로 받음)

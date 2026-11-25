# 통신 규약 v1: 접속·방 관리

서버와 클라이언트가 TCP 소켓으로 주고받는 메시지 형식이다.
**이 문서를 바꾸면 ts·jy 둘 다 확인해야 한다** (규칙 원칙 II, 협업 규칙).

## 기본 규칙

- 인코딩: UTF-8
- 메시지 하나 = 한 줄. 줄 끝은 `\n` (`\r\n`도 받는다)
- 한 줄 최대 1024바이트. 넘으면 서버는 `BAD_FORMAT`으로 거절하고 그 줄을 버린다
- 형식: `종류` 또는 `종류 키=값|키=값|...`
  - `종류`는 대문자 영어
  - `종류`와 첫 항목 사이는 공백 한 칸
  - 항목끼리는 `|`, 키와 값은 첫 번째 `=`로 나눈다
  - 모르는 키는 무시한다(나중에 항목을 추가해도 깨지지 않게)
  - 값에는 `|`, 줄바꿈을 쓸 수 없다
- 기본 포트: `5000`

## 클라이언트 → 서버

| 종류 | 항목 | 설명 |
|---|---|---|
| `HELLO` | `version=1`, `nickname=<닉네임>` | 방 입장 요청. 연결 후 가장 먼저 보낸다 |
| `SELECT` | `character=<CHIIKAWA\|HACHIWARE\|USAGI>` | 캐릭터 선택·변경 |
| `READY` | 없음 | 준비 완료 |
| `UNREADY` | 없음 | 준비 취소 |
| `LEAVE` | 없음 | 방에서 나가기. 서버는 처리 후 연결을 닫는다 |

예시:

```text
HELLO version=1|nickname=태식
SELECT character=USAGI
READY
```

## 서버 → 클라이언트

| 종류 | 항목 | 받는 대상 | 설명 |
|---|---|---|---|
| `WELCOME` | `nickname=<닉네임>` | 입장한 본인 | 입장 성공. 이어서 `ROOM_STATE`가 온다 |
| `ROOM_STATE` | `phase=<WAITING\|IN_GAME>`, `players=<목록>` | 방의 모두 | 방 상태가 바뀔 때마다 전체 상태를 보낸다 |
| `GAME_START` | `players=<목록>` | 방의 모두 | 모든 플레이어가 준비 완료해 게임 시작 |
| `REJECT` | `request=<요청 종류>`, `code=<거절 코드>`, `message=<안내 문구>` | 요청한 본인 | 요청 거절 |

### `players` 목록 형식

- 플레이어는 `,`로 구분하고, 들어온 순서(P1, P2, P3)대로 쓴다
- 한 플레이어는 `닉네임:캐릭터:준비` 형식
  - 캐릭터가 없으면 `-`
  - 준비는 `READY` 또는 `WAIT`
- 방이 비어 있으면 빈 값(`players=`)

예시:

```text
WELCOME nickname=태식
ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:-:WAIT
GAME_START players=태식:USAGI:READY,지용:CHIIKAWA:READY
REJECT request=SELECT|code=CHARACTER_TAKEN|message=이미 선택된 캐릭터입니다
```

## 거절 코드

| 코드 | 요청 | 안내 문구(예) | 연결 |
|---|---|---|---|
| `BAD_FORMAT` | 아무거나 | 메시지 형식이 올바르지 않습니다 | 유지 |
| `UNKNOWN_COMMAND` | 아무거나 | 알 수 없는 요청입니다 | 유지 |
| `VERSION_MISMATCH` | `HELLO` | 서버와 버전이 다릅니다 | **닫음** |
| `ALREADY_JOINED` | `HELLO` | 이미 방에 들어와 있습니다 | 유지 |
| `NICKNAME_INVALID` | `HELLO` | 닉네임은 1~12자의 한글·영문·숫자·_만 쓸 수 있습니다 | 유지 |
| `NICKNAME_TAKEN` | `HELLO` | 이미 사용 중인 닉네임입니다 | 유지 |
| `ROOM_FULL` | `HELLO` | 방이 가득 찼습니다 | **닫음** |
| `GAME_IN_PROGRESS` | `HELLO`, `SELECT`, `READY`, `UNREADY` | 게임이 진행 중입니다 | `HELLO`면 **닫음**, 나머지는 유지 |
| `NOT_JOINED` | `SELECT`, `READY`, `UNREADY` | 먼저 방에 들어와야 합니다 | 유지 |
| `CHARACTER_INVALID` | `SELECT` | 없는 캐릭터입니다 | 유지 |
| `CHARACTER_TAKEN` | `SELECT` | 이미 선택된 캐릭터입니다 | 유지 |
| `ALREADY_READY` | `SELECT` | 준비를 취소한 뒤 캐릭터를 바꿀 수 있습니다 | 유지 |
| `NO_CHARACTER` | `READY` | 캐릭터를 먼저 선택하세요 | 유지 |

- 클라이언트는 `code`로 판단하고, `message`는 화면에 보여주기만 한다.
- "닫음"은 서버가 `REJECT`를 보낸 직후 연결을 닫는다는 뜻이다.
- `BAD_FORMAT`, `UNKNOWN_COMMAND`의 `request`에는 받은 줄의 맨 앞 단어를 넣는다. 단, 응답이 UTF-8 1024바이트를 넘으면 맨 앞 단어의 뒤를 잘라 넣는다.
  그 단어가 대문자 영어(`[A-Z][A-Z_]*`)가 아니거나 줄이 너무 길어 버렸으면 `request=UNKNOWN`이다.
  - 예: `PING` → `REJECT request=PING|code=UNKNOWN_COMMAND|...`, `hello` → `REJECT request=UNKNOWN|code=BAD_FORMAT|...`

## 흐름 예시 (2명)

```text
A → HELLO version=1|nickname=태식
A ← WELCOME nickname=태식
A ← ROOM_STATE phase=WAITING|players=태식:-:WAIT
B → HELLO version=1|nickname=지용
B ← WELCOME nickname=지용
A,B ← ROOM_STATE phase=WAITING|players=태식:-:WAIT,지용:-:WAIT
A → SELECT character=USAGI
A,B ← ROOM_STATE phase=WAITING|players=태식:USAGI:WAIT,지용:-:WAIT
B → SELECT character=USAGI
B ← REJECT request=SELECT|code=CHARACTER_TAKEN|message=이미 선택된 캐릭터입니다
B → SELECT character=CHIIKAWA
A,B ← ROOM_STATE phase=WAITING|players=태식:USAGI:WAIT,지용:CHIIKAWA:WAIT
A → READY
A,B ← ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:CHIIKAWA:WAIT
B → READY
A,B ← ROOM_STATE phase=IN_GAME|players=태식:USAGI:READY,지용:CHIIKAWA:READY
A,B ← GAME_START players=태식:USAGI:READY,지용:CHIIKAWA:READY
```

## 다음 기능에서 확장할 것

- 전투 메시지(턴 알림, 카드 사용, HP 변화 등)는 같은 형식에 `종류`를 추가한다.
- 형식 자체를 바꿔야 하면 `version`을 2로 올린다.


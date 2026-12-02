# 통신 규약 v5: 방장 시작

**이 문서를 바꾸면 ts·jy 둘 다 확인해야 한다.**

001의 UTF-8·한 줄 하나·CRLF 허용·최대 1024바이트·모르는 키 무시·REJECT 규칙과 002/004/005/006/008/010의
게임 메시지 형식은 그대로다. `VERSION=5`로 올린다. v4 이하는 HELLO 때 `VERSION_MISMATCH`를 받고 닫힌다.
옛 클라이언트는 `START`를 모르므로 모두 준비해도 판을 시작할 수 없어 호환되지 않는다.

## 바뀐 점

1. **준비만으로 시작하지 않는다.** 마지막 사람이 `READY`해도 서버는 `ROOM_STATE phase=WAITING`만 보낸다.
   준비가 바뀐 뒤 또는 사람이 나간 뒤에도 저절로 시작하지 않는다(다시 하기 뒤 로비도 같다).
2. **방장.** 지금 방에 있는 사람 중 들어온 순서가 가장 빠른 사람이 방장이다. 방장이 나가거나 끊기면
   남은 사람 중 다음으로 먼저 들어온 사람이 물려받는다. 다시 하기로 로비에 돌아와도 순서는 그대로라 방장도 그대로다.
3. **`START` 요청.** 방장이 확인 창(콘솔은 y/n)에서 예를 고른 뒤에만 보낸다.
4. **`ROOM_STATE`에 `leader` 항목 추가.**

## 메시지

| 방향 | 형식 | 설명 |
|---|---|---|
| 클라이언트→서버 | `START` | 항목 없음. 모르는 키는 무시 |
| 서버→클라이언트 | `ROOM_STATE phase=<WAITING\|IN_GAME>\|players=<목록>\|leader=<닉네임>` | 방이 비면 `leader=`(빈 값). 그 밖에는 반드시 `players`에 있는 닉네임 |

`players` 목록 형식과 순서(들어온 순서)는 001 그대로이며, 첫 칸이 방장이다.
클라이언트는 `leader`가 없거나 목록에 없는 `ROOM_STATE`를 읽을 수 없는 서버 메시지로 보고 연결을 닫는다.

## 서버 검사 순서 (`START`)

모든 검사는 게임 스레드(GameLoop) 한 작업 안에서 한다. 같은 작업 안에서 `ROOM_STATE`·`GAME_START`를 보내고 판을 만든다.

| 순서 | 조건 | 거절 코드 | 안내 문구 | 연결 |
|---|---|---|---|---|
| 1 | 입장 전 | `NOT_JOINED` | 먼저 방에 들어와야 합니다 | 유지 |
| 2 | 대기 중이 아님(이미 시작함, 두 번째 START 포함) | `GAME_IN_PROGRESS` | 게임이 진행 중입니다 | 유지 |
| 3 | 요청자가 방장이 아님 | `NOT_LEADER` | 방장만 게임을 시작할 수 있습니다 | 유지 |
| 4 | 지금 방의 1~3명 중 캐릭터가 없거나 준비 안 된 사람이 있음, 또는 캐릭터가 겹침 | `NOT_ALL_READY` | 모든 참가자가 캐릭터를 고르고 준비해야 시작할 수 있습니다 | 유지 |

거절은 요청자에게만 보내고 방 상태는 바뀌지 않는다. 통과하면 모두에게 아래 순서로 보낸다.

```text
ROOM_STATE phase=IN_GAME|players=...|leader=<방장>
GAME_START players=...
RUN_MAP ...            (004 그대로)
RUN_STATE phase=VOTE|floor=0|node=START|...
```

## 예시 (2명)

```text
A → HELLO version=5|nickname=태식
A ← WELCOME nickname=태식
A ← ROOM_STATE phase=WAITING|players=태식:-:WAIT|leader=태식
B → HELLO version=5|nickname=지용
A,B ← ROOM_STATE phase=WAITING|players=태식:-:WAIT,지용:-:WAIT|leader=태식
...                                  (SELECT·READY는 001 그대로)
B → READY
A,B ← ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:CHIIKAWA:READY|leader=태식
B → START
B ← REJECT request=START|code=NOT_LEADER|message=방장만 게임을 시작할 수 있습니다
A → START
A,B ← ROOM_STATE phase=IN_GAME|players=태식:USAGI:READY,지용:CHIIKAWA:READY|leader=태식
A,B ← GAME_START players=태식:USAGI:READY,지용:CHIIKAWA:READY
A → START
A ← REJECT request=START|code=GAME_IN_PROGRESS|message=게임이 진행 중입니다
```

방장이 대기실에서 나가면:

```text
A → LEAVE
B,C ← ROOM_STATE phase=WAITING|players=지용:CHIIKAWA:READY,손님:HACHIWARE:READY|leader=지용
```

## 클라이언트 규칙

- **창**: 방장에게만 로비 아래쪽에 **시작** 단추가 보인다. 지금 방의 모두가 준비하기 전에는 눌리지 않는다.
  누르면 확인 창 "게임을 시작하시겠습니까?"가 뜨고 단추는 **예**/**아니요**다. 기본 단추와 처음 초점은 아니요라서
  Enter·Esc·창 닫기(X)는 아무것도 보내지 않는다. 예를 고른 순간에 다시 조건을 확인하고 맞을 때만 `START`를 보낸다.
  확인 창이 열린 사이 방장이 바뀌거나 누가 준비를 풀거나 들어오고 나가 조건이 깨지면 확인 창을 닫는다(아니요와 같다).
  보낸 `START`의 답(`ROOM_STATE` 또는 `REJECT`)이 오기 전에는 다시 보내지 않는다. 참가자 목록에서 방장은 "(방장)"으로 표시한다.
- **콘솔**: 로비에서 `start`를 입력하면 방장이고 모두 준비했을 때만 "게임을 시작하시겠습니까? 예: y / 아니요: n"을 묻는다.
  `y`·`yes`·`예`만 시작이고, 그 밖의 답(빈 줄 포함)은 취소한다. 묻는 사이 받은 `ROOM_STATE`로 조건이 깨지면
  확인을 취소하고 알린다. 방장이 아니면 방장 이름을, 준비가 덜 됐으면 이유를 알리고 아무것도 보내지 않는다.
- 어느 쪽이든 화면의 판단은 안내일 뿐이며 시작 여부는 서버 검사로만 정해진다.

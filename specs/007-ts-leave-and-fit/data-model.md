# Data Model: 나가기 확인과 화면 비율 맞추기

창 메모리에만 있는 값이다. 서버·통신 형식은 바뀌지 않는다.

## 1. LeaveConfirm (나가기 확인 안내)

| 필드 | 뜻 |
|---|---|
| title | 확인 창 제목 |
| message | 나가면 생기는 일 |

`LeaveConfirm.of(ScreenState)`:

| 화면 | 제목 | 안내에 꼭 들어갈 내용 |
|---|---|---|
| CONNECT | 없음(묻지 않음) | — |
| LOBBY | 방에서 나갈까요? | 접속 화면으로 돌아감, 고른 캐릭터와 준비가 사라짐 |
| MAP, BATTLE, CHOICE | 게임에서 나갈까요? | 이번 판에 다시 들어올 수 없음, 내 캐릭터는 쓰러짐 처리됨, 남은 사람이 없으면 판이 끝남 |
| RESULT | 결과 화면에서 나갈까요? | 접속 화면으로 돌아감, 같은 사람들과 다시 하려면 취소 후 다시 하기 |

## 2. WindowFit (화면 배율)

| 값 | 뜻 |
|---|---|
| BASE_WIDTH, BASE_HEIGHT | 1280, 720 |
| MIN_WIDTH, MIN_HEIGHT | 960, 540 (창 안쪽 가장 작은 크기) |
| scale(w, h) | `min(w/1280, h/720)`. w·h가 0 이하이면 1 |
| offset(w, h) | 판을 가운데 놓을 때 왼쪽·위쪽 여백 `((w − 1280·s)/2, (h − 720·s)/2)` |

## 3. ChatFold (채팅 접힘 상태)

| 필드 | 뜻 |
|---|---|
| expanded | 글 목록을 펼쳤는지. 처음 false |
| unread | 접힌 동안 받은 다른 사람의 글 수 |
| fresh | 접힌 동안 받은 새 글(최대 3개). 있으면 채팅 줄의 최근 글 칸을 강조한다. 강조 시간(4초)이 끝나면 비운다 |
| lastReceived | 지난번에 본 GameSession 받은 글 수 |

상태 바뀜:

- `sync(joined, received, entries, me)`:
  - joined가 false(접속 화면)면 expanded=false, unread=0, fresh=[], lastReceived=received.
  - 새로 받은 수 n = received − lastReceived(목록 길이를 넘으면 목록 길이까지). 새 글은 entries의 마지막 n개.
  - 받은 수가 지난번보다 작으면(접속 화면을 거치지 않은 새 기록) 처음부터 다시 센다.
  - 펼친 상태면 unread=0. 접힌 상태면 unread += 새 글 중 me가 아닌 글 수, fresh에 새 글을 더해 마지막 3개만 둔다. 이때 강조 시간을 다시 센다.
- `clearFresh()`: 강조 시간이 끝남. fresh=[] (unread는 그대로).
- `expand()`: expanded=true, unread=0, fresh=[]. `collapse()`: expanded=false.

## 4. GameSession 추가 값

- `chatReceived()`: 이 방에서 받아 기록에 넣은 CHAT_MESSAGE 수. 100개 상한과 관계없이 계속 늘고, 접속 화면으로 돌아가면 0.

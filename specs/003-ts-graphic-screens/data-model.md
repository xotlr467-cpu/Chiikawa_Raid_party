# Data Model: 그래픽 화면 (003-ts-graphic-screens)

서버 상태는 001·002의 `RoomView`·`BattleView`가 보관하고, 화면은 그 값을 그리기만 한다.
이 문서는 화면 쪽에 새로 생기는 상태만 다룬다. 모두 `client` 모듈에 있고, 표시된 것 말고는 JavaFX를 모른다.

## 1. ScreenState (지금 보이는 화면)

| 값 | 보이는 화면 | 들어가는 때 |
|---|---|---|
| `CONNECT` | 접속 | 처음, 나가기, 연결 끊김, 입장 거절 후 연결 종료 |
| `LOBBY` | 로비 | `WELCOME`을 받음 |
| `BATTLE` | 전투 | 첫 `BATTLE_STATE`를 받음 |
| `RESULT` | 결과 | `BATTLE_END`를 받음 |

```text
CONNECT ──WELCOME──▶ LOBBY ──첫 BATTLE_STATE──▶ BATTLE ──BATTLE_END──▶ RESULT
   ▲                   │                          │                      │
   └──── 나가기 / 연결 끊김 / 입장 거절로 연결 종료 ──┴──────────────────────┘
```

- `GAME_START`만으로는 바꾸지 않는다. 002 규약상 `GAME_START` 바로 뒤에 `BATTLE_STATE`가 온다.
- `CONNECT`로 돌아갈 때는 `RoomView`·`BattleView`·대상 고르기·알림을 모두 새로 만든다(SC-009).

## 2. CardChoice (손패 카드 한 장의 표시)

`BattleView.hand()`의 카드 하나와 내 상태로 정한다. 화면은 이 값대로만 그린다.

| 항목 | 값 |
|---|---|
| `id`, `kind` | 서버가 보낸 카드 번호와 종류 |
| `name`, `cost`, `description` | `CardKind`에서 가져온다 |
| `dimmed` | 내 기력 < 비용. 안내일 뿐이며 누르는 것은 막지 않는다(FR-014) |
| `usable` | 내 차례이고, 내가 `ALIVE`이고, 전투가 `ONGOING`(FR-016). 거짓이면 눌러도 요청을 보내지 않는다 |
| `needsTarget` | `kind.target() == ALLY` |

- API: `CardChoice.from(HandCard, BattleView)`. 표시 문구는 접근할 때 `CardKind`에서 가져온다.

## 3. TargetSelection (아군 대상 고르기)

| 항목 | 값 |
|---|---|
| `cardId` | 고른 카드 |
| `candidates` | `BattleView.players()` 중 `state == ALIVE`인 닉네임, 들어온 순서 |

- **시작**: `needsTarget`인 카드를 누름.
- **끝**: 대상을 고름(→ `PLAY card=<id>|target=<닉네임>` 보냄), 취소, 또는 아래 중 하나가 일어남.
- **자동으로 닫힘**: 내 차례가 끝남, 그 카드가 손패에서 사라짐, 전투가 끝남, 화면이 바뀜.
- **다시 계산**: `BATTLE_STATE`를 받을 때마다 `candidates`를 다시 만든다. 비면 닫는다.

- API: `TargetSelection.start(cardId, battle)`와 `refresh(battle, screen)`은
  `Optional<TargetSelection>`을 돌려준다. 빈 값이면 닫는다. `refresh(battle)`은 전투 화면용이다.
- 후보 목록은 불변이다. 취소와 선택한 대상의 요청 전송은 호출자가 처리한다.

## 4. Notice (잠깐 보이는 알림)

| 항목 | 값 |
|---|---|
| `text` | 한국어 문장. 거절이면 서버가 보낸 `message`, 없으면 거절 코드의 기본 문구 |
| `kind` | `REJECT` / `DISCONNECTED` / `INFO` |

- 한 번에 하나만 보인다. 새 알림이 오면 바뀐다.
- `REJECT`·`INFO`는 4초 뒤 또는 다음 행동 때 사라진다(FR-015). `DISCONNECTED`는 접속 화면으로 갈 때까지 남는다.

## 5. StateChange (움직임에 쓰는 변화)

이전 `BATTLE_STATE`와 새 `BATTLE_STATE`를 비교해 만든다. 화면은 이 목록대로 움직임만 보여 준다.

| 종류 | 조건 | 움직임 |
|---|---|---|
| `HP_DOWN(대상, 양)` | 대상 HP가 줄었음 | 빨간 숫자 `-양`, 흔들림, HP 막대 줄어듦 |
| `HP_UP(대상, 양)` | 대상 HP가 늘었음 | 초록 숫자 `+양`, HP 막대 늘어남 |
| `SHIELD_UP(대상, 양)` | 대상 보호막이 늘었음 | 파란 숫자 `+양` |
| `MY_TURN` | 차례가 다른 사람에서 나로 바뀜 | 내 칸과 턴 종료 버튼 강조 |

- 대상은 닉네임 또는 `@MONSTER`이다. 첫 `BATTLE_STATE`에서는 비교할 이전 상태가 없어 변화가 없다.
- 계산은 순수 함수로, 같은 두 상태면 언제나 같은 목록이다.

- API: 상태 갱신 전후에 `StateChange.Snapshot.capture(BattleView)`로 값을 보관하고,
  `StateChange.between(previous, current, nickname)`으로 불변 변화 목록을 얻는다.
  전투 상태를 받기 전의 스냅샷은 `null`이다.
- 순서는 몬스터, 현재 플레이어 순서, `MY_TURN`이다. 각 대상은 HP 변화 다음 보호막 증가 순서다.
  플레이어는 닉네임으로 비교한다. 1인 전투에서 내 차례가 유지돼도 라운드가 바뀌면 `MY_TURN`이다.

## 6. ImageCatalog (그림 찾기)

| 키 | 파일 | 없을 때 |
|---|---|---|
| 캐릭터 `CHIIKAWA`·`HACHIWARE`·`USAGI` | `images/characters/<키>.png` | 캐릭터 이름과 캐릭터 색 칸 |
| 몬스터 | `images/monster/BIG_MONSTER.png` | 몬스터 이름 칸 |
| 카드 13종 `KONG` … `URA` | `images/cards/<키>.png` | 카드 이름 칸 |

- 한 번 읽은 그림은 다시 읽지 않는다. 못 읽은 결과도 기억해 매번 다시 시도하지 않는다.
- 이 클래스만 JavaFX의 `Image`를 쓴다. 키에서 파일 경로를 만드는 부분은 JavaFX 없이 시험한다.

## 7. BattleLogText (전투 기록 문장)

`BATTLE_LOG` 하나를 한국어 한 줄로 바꾼다. 콘솔과 창이 함께 쓴다.

- API: `BattleLogText.format(Message log, String monsterName)`. 몬스터 정보를 받기 전에는
  `monsterName`에 `null`을 넘기면 "몬스터"로 표시한다. 메시지나 게임 상태는 변경하지 않는다.

- 예: `태식: 연타 → 큰괴물 피해 3, 3`, `큰괴물: 할퀴기 → 지용 보호막 흡수 6, 지용 피해 2`, `지용: 시간 초과`
- 행동 이름은 `CardKind`·`MonsterAction`의 이름, `DOWN` "쓰러짐", `LEFT` "연결 끊김(쓰러짐)", `TIMEOUT` "시간 초과".
- 효과 목록이 비면 기존 콘솔처럼 효과 접미부를 생략해 빈 `→`를 남기지 않는다.
  서버가 `HEAL:0`처럼 실제 변화량 0을 보냈다면 `회복 0`으로 그대로 표시한다.

## 8. GameSession 전투 연결 API

- `canAct()`는 전투 화면·진행 중·내 차례·내 상태 `ALIVE`를 모두 확인한다.
  `endTurn()`과 `playCard(cardId)`는 이 조건이 거짓이면 안내만 보이고 보내지 않는다.
- `playCard(cardId)`는 대상이 필요하면 `targetSelection()`을 열고, 그 외에는
  `PLAY card=<id>`를 보낸다. 기력 부족은 보내기를 막지 않는다.
- `chooseTarget(nickname)`은 최신 후보를 확인해 요청을 보내고 선택을 닫는다.
  `cancelTarget()`은 요청 없이 닫는다. 상태·손패·화면 변경 시 선택을 다시 검증한다.
- `takeChanges()`는 마지막 상태 변화 목록을 한 번만 소비한다. 알림이나 손패 갱신으로
  다시 그릴 때 같은 움직임을 반복하지 않는다. 접속 화면으로 돌아가면 비운다.
- `battleLogLines()`는 `BattleLogText`를 적용한 최근 10줄이다. 결과 화면에서도 쓸 수 있다.

## 구현 검증 기록 (2026-11-07, jy)

- 전체 `gradlew.bat build :client:installDist` 성공, 테스트 429개 통과.
- 별도 테스트용 상태로 1280×720 창을 렌더링했다. 긴 닉네임 3명, 손패 10장,
  알림, 대상 선택, 피해 숫자를 동시에 표시해 겹침 없이 보이는 것을 이미지로 확인했다.
- 실제 창도 실행했으나 창 제어 도구의 전면 활성화/입력 오류로 마우스 조작 확인은
  완료하지 못했다. 가짜 `Outbox`로 요청·취소·거절·자동 닫힘을 자동 검증했다.
- quickstart A~E의 실제 서버·여러 창 플레이 및 성능 측정은 T034에서 별도로 진행한다.

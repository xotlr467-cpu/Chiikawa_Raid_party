# 지도 동료 HP 확인 기록

규약: [map-party-protocol.md](contracts/map-party-protocol.md). 2026-12-05, Windows 11, JDK 21, JavaFX 21.0.5.

## 자동 시험 (`gradlew build`)

| 시험 | 확인 내용 |
|---|---|
| `PartyProtocolTest` (common) | 예전 줄 끝에 `party`가 붙음, 옛 서버 줄엔 항목 없음, 옛 클라이언트처럼 모르는 키를 버리면 예전 상태와 같음, 잘못된 HP·상태 거절, 가장 긴 판 상태 700바이트 미만 |
| `RunPartyTest` (server) | 첫 지도부터 모두 최대 HP, 투표 밖 단계엔 항목 없음, 전투로 깎인 HP, 휴식 30%(내림) 뒤 HP = HEAL 기록, 쓰러졌다 20%로 살아난 HP, 투표 중·전투 중 끊긴 사람은 마지막 HP와 LEFT |
| `RunFlowTest` (server) | 판 시작 RUN_STATE에 들어온 순서의 `party` |
| `RunViewTest` (client) | 받은 값 그대로 보관, 항목 없는 상태가 오면 이전 값을 지움, 잘못된 값은 상태를 바꾸지 않음 |

## 실제 TCP (`tools/verification/MapPartyTcpSmoke.java`)

실제 GameServer와 창 세션(GameSession) 1~3개가 판을 끝까지 진행한다(휴식·강화 칸 우선 투표). 각 창이 서버의 다른 메시지
(`GAME_START` 최대 HP, `BATTLE_STATE` HP·LEFT, `RUN_LOG` REVIVE·HEAL)만으로 기대 HP를 따로 모아 투표 RUN_STATE마다 비교한다.

```
PASS[1p]  voteStates=3 battles=3 rests=1 restAfterCombat=1 maxRunStateBytes=148
PASS[2p]  voteStates=4 battles=4 rests=2 restAfterCombat=2 maxRunStateBytes=178
PASS[3p]  voteStates=9 battles=3 rests=3 restAfterCombat=3 maxRunStateBytes=208
PASS[3p,drop=smoke2]  두 번째 지도에서 한 명 연결 끊음 → 남은 두 창 모두 LEFT로 봄, 판 끝까지 같은 값
```

지도는 판마다 무작위라 휴식 횟수는 실행마다 다르다(다시 실행했을 때 1p·3p는 휴식 0번, 3p 끊김은 4번). 휴식이 나온 실행에서는 모두 전투 뒤 휴식이었다.
모든 창이 같은 지도 상태일 때 `party`가 같았고, 휴식 회복은 모두 `min(내림(최대×30%), 최대−현재)`였다. 투표 밖 단계 줄엔 `party`가 없었다.

## 창 화면 (`tools/verification/MapPartySmoke.java`, 960×540, 화면 없이 실제 GameWindow.View)

그림 모드 세 가지(art: 실제 그림 폴더, static: PNG만, missing: 그림 없음) × 1~3명.

- 옛 서버 상태: 동료 줄 없이 "HP 정보 없음 (예전 서버)".
- 새 서버 상태: 들어온 순서의 28px 초상화(그림 없으면 캐릭터 첫 글자), 닉네임, HP 막대, `HP 현재/최대`, 내 줄 `(나)`,
  `· 쓰러짐`, `· 연결 끊김`(흐리게). 오른쪽 패널과 모든 칸이 960×540 안.
- 휴식 칸: "최대 HP의 30% 회복"이 보이고, 세 명 투표 표시와 함께 200×88 칸 안.
- HP만 바뀐 갱신: 칸·투표 대기 모션 노드를 다시 만들지 않고 키보드 초점 유지. 같은 값이 다시 오면 동료 줄도 그대로.
- 기존 `MapVoteMotionSmoke` art/static/missing 모두 그대로 통과(대기 GIF 진행, 초점, Space 투표, 떠나면 멈춤).

| 3명 | 쓰러짐·끊김 | 옛 서버 |
|---|---|---|
| ![3명](screenshots/map-party-3p.png) | ![쓰러짐](screenshots/map-party-missing-down.png) | ![옛 서버](screenshots/map-party-old-server.png) |

화면 사진은 저장소에 그림을 넣지 않는 규칙에 따라 그림 없음(missing) 모드로 찍었다.

## 한계

- 실제 TCP 판에서 "쓰러졌다 살아남"은 무작위 진행이라 나오지 않았다(단위 시험 `RunPartyTest`로 확인).
- 사람이 직접 창을 띄워 눈으로 보는 확인은 하지 않았다(화면 없는 JavaFX 스냅숏으로 대신).

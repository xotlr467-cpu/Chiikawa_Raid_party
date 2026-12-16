# 랜덤 이벤트·팀 유물·아노코 2페이즈 (규약 v10)

서버와 클라이언트는 `HELLO version=10`을 사용한다. 난이도, 상점 행동과 재접속이 추가되므로 v9 이하는 `VERSION_MISMATCH`로 거절한다. UTF-8 한 줄, 최대 1024바이트 및 단계 타이머를 유지한다.

## 로비와 재접속

방장이 로비에서 `DIFFICULTY difficulty=EASY|NORMAL|HARD|EXTREME` 중 한 값을 요청한다. ROOM_STATE에서 difficulty를 생략하면 NORMAL이다.

창은 HELLO에 `resume=1`을 추가해 WELCOME의 개인 session 값을 받는다. 게임 중 단절 후 60초 이내 같은 nickname과 session으로 HELLO를 보내면 공개 상태와 본인 손패·덱·선택 정보를 다시 받는다. 타이머는 계속 진행한다. 기존 연결 정리 중에는 RESUME_BUSY, 만료 또는 불일치에는 RESUME_INVALID를 반환한다. LEAVE는 즉시 자리를 지운다.

## 팀 투표

서버는 2~4층과 6~9층에 총 3~4종을 중복 없이 놓는다. 해당 칸에 도착하면 `RUN_STATE phase=EVENT`에 `options`, `votes`, `party`를 보낸다. 중간보스 보상 선택을 마친 뒤에도 같은 단계에서 팀 유물을 투표한다.

| 투표 | 첫 번째 선택지 | 두 번째 선택지 |
|---|---|---|
| 숲속 상인 | `HERBS` | `UPGRADE` |
| 숲속 쉼터 | `CAMP_SKIP` | `REMOVE` |
| 갈림길 매복 | `AMBUSH_SKIP` | `AMBUSH_FIGHT` |
| 중간보스 유물 | 무작위 유물 | 첫 후보와 다른 무작위 유물 |

`VOTE node=<선택지>`로 보내며, 20초 안에 바꿀 수 있다. 연결된 사람 전원이 투표하면 즉시 확정하고, 동점은 현재 방장의 표가 동점 선택지에 있을 때 그 표를 따른다. 그 외 동점이나 무투표는 첫 번째 선택지가 기본이다. 이벤트에서 제공하지 않은 선택지는 `OPTION_INVALID`다. 선택은 기존 `RUN_LOG event=EVENT_RESULT`에 기록한다.

`REMOVE`는 모든 연결된 참가자가 최대 HP의 5%(내림, 최소 1)를 지불한 뒤 생존하고, 덱에 카드가 6장 이상일 때만 제공한다. 확정 후 `RUN_STATE phase=REMOVE`와 각자에게 `CHOICES kind=REMOVE`, `DECK`이 온다. `CHOOSE option=<카드번호>`는 그 카드를 해당 플레이어의 판 덱에서 제거하고 새 `DECK`을 본인에게 보낸다. 다른 카드나 중복 선택은 거절한다. 건너뛰거나 30초가 지나도 이미 지불한 HP는 돌아오지 않는다.

`AMBUSH_FIGHT`는 같은 칸에서 고블린 전투를 연다. 전투 초기화와 화면 갱신에 사용되는 `MOVE` 기록은 보낸다. 경로에는 이 칸을 한 번만 기록한다. 승리 시 일반 전투 보상을 지급한다.

## 유물과 결전

선택된 유물 하나는 해당 판의 `RUN_STATE relic` 필드로 동기화한다. 보물상자에서 먼저 얻으면 유물 투표는 생략한다. 나무 방패는 이후 전투 시작과 각 생존 팀원 첫 차례에 기본 보호막 3을 적용한다. 따뜻한 모닥불은 이후 휴식 칸의 회복을 최대 HP의 40%로 올린다. 결과 뒤 재대결하면 새 판에서 다시 선택한다.

아노코는 살아 있는 상태에서 HP가 절반 이하에 처음 도달하면 `BATTLE_STATE bossPhase=2`를 보낸다. 전환 자체는 플레이어 시간이나 턴을 바꾸지 않는다. 아노코의 실제 다음 차례부터 포효, 땅울림, 내려치기, 땅울림을 반복한다. HP가 0이 되면 기존 승리 처리가 우선한다. 다른 몬스터는 `bossPhase`를 보내지 않는다.

## 유물 키와 효과

- `RELIC_SHIELD` 나무 방패 — 이후 각 전투의 첫 라운드에 생존 팀원 모두 보호막 3
- `RELIC_REST` 따뜻한 모닥불 — 이후 휴식 칸 회복량이 최대 HP의 30%에서 40%로 증가
- `RELIC_HERB_POUCH` 약초 주머니 — 이후 전투에서 이기면 살아 있는 팀원 모두 최대 HP의 10% 회복
- `RELIC_BELL` 부활 방울 — 이후 전투 승리 뒤 쓰러진 팀원이 최대 HP의 20% 대신 50%로 일어남
- `RELIC_HERB_MAP` 약초 지도 — 이후 숲속 상인의 약초 회복량이 최대 HP의 15%에서 30%로 증가
- `RELIC_WHETSTONE` 튼튼한 숫돌 — 이후 카드 강화하기·덱 정리하기에서 HP를 지불하지 않음
- `RELIC_DETOUR` 지름길 지도 — 이후 매복을 우회하면 살아 있는 팀원 모두 최대 HP의 15% 회복
- `RELIC_TENT` 휴대 텐트 — 이후 숲속 쉼터에서 그대로 떠나면 살아 있는 팀원 모두 최대 HP의 15% 회복
- `RELIC_BANNER` 토벌 깃발 — 이후 보스 전투의 첫 라운드에 생존 팀원 모두 보호막 8
- `RELIC_ACORN` 단단한 도토리 — 팀원 모두 최대 HP +10, 얻는 즉시 HP 10 회복

## 추가 이벤트의 칸과 투표 키

- 맑은 샘 `SPRING` — `SPRING_DRINK` / `SPRING_BATHE`
- 오래된 제단 `SHRINE` — `SHRINE_PRAY` / `SHRINE_OFFER`
- 도토리 둥지 `ACORN_NEST` — `NEST_GATHER` / `NEST_RAID`
- 보라 버섯 동굴 `SPORE_CAVE` — `CAVE_SNEAK` / `CAVE_EXPLORE`
- 키메라 굴 `CHIMERA_LAIR` — `LAIR_BAIT` / `LAIR_FIGHT`
- 숲속 수련장 `TRAINING` — `TRAINING_FOCUS` / `TRAINING_SPAR`
- 숲속 서고 `LIBRARY` — `LIBRARY_STUDY` / `LIBRARY_COPY`
- 수상한 상자 `MYSTERY_BOX` — `BOX_PRY` / `BOX_OPEN`
- 숲의 장로 `ELDER` — `ELDER_TEA` / `ELDER_ADVICE`

### 강화 선택지 잠금과 무료 통과

`OPTIONS`에는 연결된 팀원 모두가 실행할 수 있는 선택지만 담기며, 없는 키로 온 `VOTE`는 `OPTION_INVALID`로 거절한다.

- `SPRING_BATHE` — 연결된 팀원 모두 강화 가능 카드 1장 이상
- `TRAINING_FOCUS` — 연결된 팀원 모두 강화 가능 카드 1장 이상
- `TRAINING_SPAR` — 연결된 팀원 모두 서로 다른 강화 가능 카드 2장 이상

두 선택지가 모두 막히면 `OPTIONS`는 `EVENT_PASS` 하나만 담는다. `EVENT_PASS`는 HP·덱을 바꾸지 않고 다음 칸으로 간다(`EVENT_RESULT` 값도 `EVENT_PASS`).
이때 클라이언트는 화면 폭을 넘지 않도록 통과 버튼 하나만 보이고, 막힌 이유는 잠금 안내 문구로 알린다.
투표 마감에도 같은 결과다. 팀원이 나가 조건이 풀리면 `OPTIONS`를 다시 정하고, 사라진 선택지에 걸린 표는 버린다.

## 신규 카드와 전투 기록

기존 카드 키 인코딩과 강화 단계를 유지한다. 추가 카드 키는 아래와 같다.
전투 기록의 `DRAW`는 실제로 뽑은 장수, `NEXT_ATTACK`은 다음 공격의 타격당 추가 피해, `ENERGY_NEXT`는 다음 차례에 받을 기력이다.
플레이어 상태의 buff에는 다음 공격 보너스를 합산하여 클라이언트가 피해를 미리 표시할 수 있게 한다.

- `RICE_BALL` 주먹밥
- `COURAGE` 용기 내기
- `TEARS` 눈물의 응원
- `PROTECT` 친구 지키기
- `HEART` 모두의 마음
- `PLAN` 작전 회의
- `STRIKE` 힘찬 일격
- `SONG` 신나는 노래
- `FOCUS` 집중 공격
- `FRIENDSHIP` 우정의 힘
- `CARROT` 당근 먹기
- `URYAYA` 우랴랴!
- `SPIN` 빙글빙글
- `FRENZY` 폭주
- `FINISH` 초필살 야하!

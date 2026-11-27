# UI / Asset Contract
기존 TCP 메시지와 Protocol 버전을 유지한다.

경로: `client/src/main/resources/images/characters/<CHIIKAWA|HACHIWARE|USAGI>/<idle|attack|hit|support|victory>.gif`.
우사기 support.gif는 필요 없다. 기존 PNG/JPG는 그대로 둔다.

| 상황 | 모션 |
|---|---|
| 로비·전투 기본 | idle 반복 |
| 서버 준비 승인 | victory 한 번 → idle |
| 승인 공격 카드 | 사용자 attack 한 번 → idle |
| 승인 HEAL/BUFF 카드 | 사용자 support 한 번 → idle |
| 양수 DAMAGE | 아군 피해 대상 hit 한 번 → idle |
| 방어·LOSE_HP·거절 | 추가 모션 없음 |
| 보상·최종 승리 | 생존자 victory 한 번 → idle |

갱신은 행동 재실행 없음. 누락·손상: 행동 → 대기 → PNG/JPG → 이름 칸. 기존 서버 승인 선택 테두리와 중복 선택 거절 흐름 유지. 화면 이탈 시 재생 중지.

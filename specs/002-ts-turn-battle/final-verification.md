# 최종 검증 기록 — T047 미완료

- 날짜: 2026-11-04
- 기준: `4e6b466` (PR #29까지 병합)
- 실행: jy의 실행 확인 위임에 따라 Codex가 별도 서버·콘솔 JVM으로 수행
- 판정: **A~E 기능 검증 통과, SC-007 측정 미달. T047은 미완료로 유지한다.**

사람 두 명의 수동 공동 확인으로 기록하지 않는다. 실제 `ServerMain`과 1~3개의
`ClientMain`에 콘솔 명령을 입력하고 출력을 확인했다. 서버·화면 대역을 사용하지 않았다.

## 자동 시험

`./gradlew.bat test --rerun-tasks --console=plain` 성공.
캐시 없이 전체 **374개 시험**, 실패 0개. 실제 소켓의 차례 아닌 요청 20회,
기력 부족·손패 없는 카드 각 20회, 전투 종료 후 두 종류 요청 각 20회 거절 및
3인 P2 소켓 강제 종료 후 진행 10회를 포함한다.

## 실제 콘솔 시나리오 A~E

| 항목 | 결과와 근거 |
|---|---|
| A 1~2: 시작·연타 | 통과. 자동 손패, 피해 3+3·몬스터 HP 6 감소·기력 3→2·손패 5→4 |
| A 3: 몬스터 차례 | 통과. 첫 할퀴기 피해 8과 다음 행동 휩쓸기 예고 확인 |
| A 4: 전투 종료 | 통과. 공격 진행 시 승리(관찰 3라운드), 종료만 반복 시 패배(관찰 7라운드) |
| B 1~3: 상태·차례 | 통과. 1·2·3인 턴 진행, 2인 차례 아닌 종료·카드 사용 거절, 상태 유지·다음 사람 차례 |
| B 4: 아군 보호막 | 통과. 대상 생략 거절 후 막기 사용 시 두 화면에 아군 보호막 6 |
| B 5: 보호막과 피해 | 통과. 첫 할퀴기 전에 양쪽에 각각 막기를 사용해 무작위 대상과 무관하게 보호막 흡수 6 → HP 피해 2를 양쪽 기록에서 확인. 전체 HP 70→68 |
| C 1~3: 잘못된 카드 | 통과. 기력 0에서 카드·대상 누락·사용한 카드 재사용을 거절하고 상태 유지 |
| C 4: 종료 후 명령 | 통과. 종료 안내와 leave만 허용. 원시 소켓 요청은 서버가 BATTLE_OVER로 거절 |
| D: 실제 60초 | 통과. 두 화면의 status가 함께 59초로 줄었고, 60,013ms 후 시간 초과와 P2 전환. 가짜 타이머가 아닌 실제 대기 |
| E: 강제 종료 | 통과. P2 차례에 해당 콘솔 프로세스 강제 종료, 양쪽에 끊김·P3 차례 표시, 이후 P2 건너뛰고 같은 최종 상태로 종료 |

B5는 막기 두 장이 든 시작 손패가 나올 때까지 새 전투를 실행한다(최대 20판).
수치를 바꾸지 않으며, 두 대상에 보호막을 줘 무작위 공격 대상에 의존하지 않는다.

## SC-007 — 3인 10판 평균 미달

명세는 3인 전투 **10번의 평균 5~10라운드**를 요구한다.
실제 서버와 콘솔 3개를 매 판 새로 띄워 **10판 모두 승리·3라운드**, 평균 **3.00**을 관찰했다.
원자료: [판별 라운드·결과 CSV](verification/three-player-rounds-2026-11-04.csv).

측정한 자동 행동 기준:

- p1 우사기 → p2 치이카와 → p3 하치와레, 시작 덱 그대로 사용.
- 서버 손패·HP·기력을 보고 비용이 가능한 카드를 고른다.
- 우라!(HP 2 초과) → 부상 아군 회복 → 공격 → 강화·방어 순서, 같은 순위는 손패 순서.
- 아군 회복은 HP가 가장 낮은 부상자, 강화는 살아 있는 p1 우선,
  그 외 아군 대상은 살아 있는 사람 중 HP가 가장 낮은 사람을 선택한다.
- 사용할 카드가 없으면 턴을 종료한다. 모든 변화는 서버 응답으로 확인한다.

사람의 일반적인 플레이 평균을 측정한 것은 아니다. 위 재현 가능한 전략에서는 목표보다
짧다는 결과다. 다른 행동 기준을 쓰려면 그 기준도 합의·기록하고 다시 10판 측정해야 한다.

## 남은 조치

- 현재 기준값을 유지한 채 SC-007 미달을 기록한다. 서버·카드 수치와 명세는 변경하지 않았다.
- 서버 담당 ts와 기준값 또는 측정 행동 기준을 검토해야 한다.
- 수치를 조정한다면 명세 기준값 표와 해당 코드·시험을 함께 바꾸고 1~3인 기능과
  3인 10판 평균을 다시 확인한다. 평균 목표를 충족하기 전에는 T047을 체크하지 않는다.

## 재현 명령

PowerShell, 저장소 루트:

```powershell
./gradlew.bat test --rerun-tasks --console=plain
New-Item -ItemType Directory -Force build/verification | Out-Null
javac -encoding UTF-8 -cp common/build/classes/java/main -d build/verification tools/verification/LobbySmoke.java tools/verification/BattleTurnSmoke.java tools/verification/BattleCardSmoke.java tools/verification/BattleResultSmoke.java tools/verification/BattleBalanceSmoke.java tools/verification/ShieldInteractionSmoke.java
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp build/verification BattleCardSmoke
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp build/verification BattleResultSmoke
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp build/verification ShieldInteractionSmoke
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp build/verification BattleTurnSmoke
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp 'build/verification;common/build/classes/java/main' BattleBalanceSmoke
```

`BattleBalanceSmoke`는 측정 도구이며 출력의 `SC-007 ... status=PASS/FAIL`을 판정으로 사용한다.
각 도구의 상세 콘솔 기록과 측정 CSV는 `build/`에 저장한다.

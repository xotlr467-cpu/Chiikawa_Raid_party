# 콘솔 턴 진행 확인 (T025·T030)

- 날짜: 2026-11-04
- 최종 기반: `85125c9` (서버 몬스터·승패 PR #25까지 병합)
- 범위: 턴 진행 통합 시험과 콘솔의 전투 상태·`end`·`status`·`help`

## 자동 시험

`./gradlew.bat build --console=plain` 성공: 전체 348개 시험, 실패 0개.
PR #24 기반에서 317개 통과 후, PR #25를 합치고 전체 빌드와 실제 실행 검증을 다시 수행했다.

- `BattleIntegrationTest`: 실제 서버와 소켓 2개. `GAME_START` 후 P1만 `HAND`,
  두 사람에게 같은 상태, 차례 아닌 `END_TURN` 20회 거절 뒤에도 정상 진행,
  P1 → P2 → 몬스터 기록 → 라운드 2의 P1 순서와 손패 전송 순서를 확인한다.
- `ConsoleBattleTest`: 실제 TCP 연결에서 서버 메시지와 키보드 입력을 제어한다.
  서버 상태 출력, 차례가 아닌 `end`도 요청 전송, 거절 사유 표시,
  `status` 재출력, 도움말, 잘못된 명령 차단, 첫 상태 전의 대기를 확인한다.
  구현 전에는 새 콘솔 시험 3개가 실패했고 연결 후 통과했다.

## 실제 프로그램 실행

`ServerMain`과 `ClientMain`을 각각 별도 JVM으로 실행한다. 화면·서버 대역을 쓰지 않는다.
1·2·3인 각각 시작 → `status` → 턴 종료 → 다음 라운드를 확인한다.
2인에서는 차례 아닌 사람의 `end` 거절을 확인하고 실제 60초 시간 초과를 기다린다.

결과: 1·2·3인 모두 통과. 최종 기반 재검증에서 측정 시작 후 60,009ms에 두 콘솔 모두
`[시간 초과] p1`과 P2 차례를 표시했다(제한 60초 + 전환 허용 1초 안).

재현(PowerShell, 저장소 루트):

```powershell
./gradlew.bat classes
New-Item -ItemType Directory -Force build/verification | Out-Null
javac -encoding UTF-8 -d build/verification tools/verification/LobbySmoke.java tools/verification/BattleTurnSmoke.java
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp build/verification BattleTurnSmoke
```

콘솔 기록은 `build/battle-turn-smoke-transcript.txt`에 저장한다.
이 확인은 quickstart의 턴 관련 B 1~3과 D에 해당한다.
카드 사용·몬스터 실제 행동·승패·전투 중 끊김을 포함한 전체 T047의 완료 기록은 아니다.

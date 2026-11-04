# 승패 화면·연결 끊김 확인 (T039·T044)

- 날짜: 2026-11-04
- 기반: 카드 작업 `109e2c7` (PR #28), 이후 main 병합 `6e15db6` 확인
- 담당: jy

## 자동 시험

`./gradlew.bat build --console=plain` 성공: 전체 374개 시험, 실패 0개.
새 결과 화면 시험 2개는 구현 전에 실패했고 구현 후 통과했다.

- 1인으로 종료 요청만 반복하면 `BATTLE_STATE result=DEFEAT` 다음
  `BATTLE_END result=DEFEAT`가 오며 차례는 빈 값, 남은 시간은 0이다.
- 종료 후 정상 형식의 `PLAY`·`END_TURN`을 각각 20번 보내면 매번 `BATTLE_OVER`이다.
  상태 알림이 끼어들지 않으며 마지막 `LEAVE`로 정상 종료한다.
- 실제 소켓의 손패를 보고 공격하는 1인 플레이에서 승리와 몬스터 최종 HP 0을 확인한다.
- 3인 P2 차례에 P2 소켓을 강제로 닫는 시험을 10번 반복한다. 남은 두 소켓은
  `ROOM_STATE` → `LEFT` 기록 → 개인 손패(해당자) → 같은 전투 상태 순서로 받는다.
  바로 P3 차례가 되고 P2는 계속 `LEFT`이며, 남은 연결로 매번 끝까지 진행한다.
- 콘솔은 몬스터 예고를 공통 정의에서 표시한다. `DOWN`은 쓰러짐,
  `LEFT`는 연결 끊김(쓰러짐)으로 표시한다.
- 승리·패배 후 마지막 상태와 `leave`만 안내하며 다른 명령은 전송하지 않는다.

## 실제 프로그램 실행

서버와 콘솔을 각각 별도 JVM으로 실행했다. 대역 서버나 화면 없이 실제 TCP로 확인했다.

| 시나리오 | 결과 |
|---|---|
| 1인 공격 위주 진행 | 통과: 3라운드 승리, 몬스터 HP 0, 승리 안내와 최종 화면 |
| 1인 `end`만 반복 | 통과: 7라운드 패배, 플레이어 HP 0, 패배 안내와 최종 화면 |
| 전투 종료 후 명령 | 통과: `end`·`play`는 종료 안내, `leave`로 정상 퇴장 |
| 3인 P2 프로세스 강제 종료 | 통과: 두 화면 모두 P2 끊김·P3 차례, 이후 P2를 건너뛰고 동일한 최종 상태로 종료 |

라운드 수는 위 실행의 관찰값이며 무작위에 따라 달라진다. 3인 게임의 목표 라운드 수
평가(SC-007)나 전체 최종 확인(T047)을 완료했다는 의미는 아니다.

재현(PowerShell, 저장소 루트):

```powershell
./gradlew.bat classes
New-Item -ItemType Directory -Force build/verification | Out-Null
javac -encoding UTF-8 -d build/verification tools/verification/LobbySmoke.java tools/verification/BattleCardSmoke.java tools/verification/BattleResultSmoke.java
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp build/verification BattleResultSmoke
```

상세 콘솔 기록은 `build/battle-result-smoke-transcript.txt`에 저장한다.

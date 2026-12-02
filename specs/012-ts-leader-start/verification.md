# 012 방장 시작 확인 기록

확인일: 2026-12-02 · Windows 11 · 규약 v5

## 자동 시험 (Gradle)

```powershell
./gradlew.bat test --rerun-tasks
```

- common 139 · server 442 · client 231, 실패 0.
- 새로 더한 확인
  - `RoomTest.방장_시작_012`: 방장 결정·이어받기, NOT_JOINED / GAME_IN_PROGRESS(중복) / NOT_LEADER / NOT_ALL_READY, 준비 취소·새 입장 뒤 재검사, 다시 하기 뒤 같은 방장.
  - `GameLoopTest`: 1·2·3인 모두 준비만으로는 GAME_START 없음 → 비방장 거절 → 방장 START로 시작, 거절은 요청자에게만, 중복 START는 판을 다시 만들지 않음, 방장 퇴장 시 `[방장 변경]` 로그와 다음 사람 시작.
  - `GameLoopRematchTest`: 다시 하기 뒤 같은 방장, 결과 화면에서 방장이 나가면 다음 사람이 방장으로 다시 시작.
  - `GameServerIntegrationTest`(실제 TCP): 1·2·3인 각각 미준비 START 거절 → 모두 준비해도 WAITING → 비방장 NOT_LEADER → 방장 START → ROOM_STATE(IN_GAME)·GAME_START·RUN_MAP·RUN_STATE → 중복 START GAME_IN_PROGRESS.
  - `GameSessionStartTest`·`RoomViewTest`: 방장에게만 시작, 모두 준비 전 비활성, 예만 START, 확인 중 준비 취소·새 입장·방장 변경이면 예를 눌러도 보내지 않음, 답 오기 전 중복 전송 없음, 목록에 없는 leader는 연결 종료.
  - `ConsoleStartTest`: `start` → y만 시작, n·빈 줄 취소, 비방장·미준비 안내, 확인 중 조건이 깨지면 취소, 서버 거절 표시.

## 실제 TCP 스모크 (별도 JVM)

```powershell
./gradlew.bat classes :client:installDist
javac -encoding UTF-8 -d build/verification tools/verification/LobbySmoke.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp build/verification LobbySmoke
javac -encoding UTF-8 -cp "client/build/install/client/lib/*;server/build/classes/java/main" -d build/verification tools/verification/WindowRunSmoke.java tools/verification/RematchSmoke.java tools/verification/RunDisconnectSmoke.java tools/verification/VoteSyncProbe.java
java "-Dstdout.encoding=UTF-8" -cp "client/build/install/client/lib/*;server/build/classes/java/main;build/verification" RematchSmoke
```

| 스모크 | 결과 |
|---|---|
| LobbySmoke A (콘솔 3인) | 모두 준비해도 시작 안 함, 비방장 `start` 거절, 방장 `n` 취소, 방장 `y`로 같은 참가자 순서 시작 |
| LobbySmoke C (2인→1인) | 준비 안 한 사람이 나가도 저절로 시작 안 함, 남은 방장이 확인 뒤 시작 |
| LobbySmoke D (1인) | 혼자 준비 → 확인 뒤 시작 |
| LobbySmoke E (3인→2인) | 대기실에서 방장이 나가면 다음 사람이 방장, 비방장 거절, 새 방장이 시작 |
| RematchSmoke 1·2·3인 (창 세션) | 두 판 연속, 다시 하기 뒤 방장 확인으로 새 판 시작 |
| WindowRunSmoke (창 세션 2개) | 방장 시작 뒤 같은 판 끝까지 진행 |
| RunDisconnectSmoke (창 세션 3개) | 방장 시작 뒤 전투·보상 중 끊김 처리 유지 |

## 확인 창 (실제 JavaFX)

일회성 점검 프로그램으로 실제 `GameWindow.View`와 `Alert`를 띄워 확인했다(저장소에는 넣지 않음).
모두 준비 전에는 열리지 않음, 머리글 "게임을 시작하시겠습니까?"·예/아니요, 기본·취소 단추가 아니요,
한 번에 하나, Enter·Esc·아니요·창 닫기는 START 없음, 열린 사이 준비 취소·방장 변경이면 닫힘, 예는 START 한 번,
보낸 뒤 답 전에는 다시 열리지 않음 — 14개 모두 통과.

![방장 로비](screenshots/lobby-leader-ready.png)
![확인 창](screenshots/start-confirm.png)
![방장이 아닌 사람](screenshots/lobby-non-leader.png)

## 한계

- 사람이 직접 마우스로 여러 창을 띄워 하는 확인과 ts·jy 공동 검토(규약 변경)는 아직이다.
- `BattleTurnSmoke`·`BattleCardSmoke`·`BattleResultSmoke`·`BattleBalanceSmoke`·`ShieldInteractionSmoke`는 시작 단계를
  `start`+`y`로 고쳤지만, 004 지도 도입 전 흐름(시작 직후 바로 전투)을 기다리는 예전 스모크라 이 기능과 별개로 시작 뒤 단계에서 멈춘다.
  `ConsoleEncodingCheck.ps1`도 같은 단계를 더했지만 콘솔 창 입력을 흉내 내는 방식이라 이번에는 돌리지 않았다.

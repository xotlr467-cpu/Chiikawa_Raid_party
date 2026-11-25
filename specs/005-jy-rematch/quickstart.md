# Quickstart: 경기 후 다시 하기

1. `./gradlew.bat build` — 기존 시험과 새 시험 통과.
2. `run-server.bat`, `run-game.bat`을 1·2·3개 실행하거나 콘솔을 섞는다.
3. 판을 끝내고 일부만 다시 하기: 결과가 유지되고 미동의자 이름이 보여야 한다.
4. 마지막 사람도 누르면 모두 같은 연결로 로비 복귀. 닉네임·캐릭터 유지, 준비 취소 확인.
5. 캐릭터를 바꾸거나 다시 준비해 다음 판을 시작한다. 새 지도·기력·HP·덱·기록인지 확인한다.
6. 둘 중 한 명 동의 뒤 다른 사람이 나가기/강제 종료: 남은 사람이 로비로 돌아가야 한다.
7. 진행 중 `again` 요청·연타·늦은 이전 타이머는 새 상태를 망가뜨리지 않아야 한다.
8. 콘솔 `again`과 창 버튼을 섞어 확인한다. 나가기와 접속 실패도 기존대로 동작해야 한다.

## 실제 TCP 연속 두 판 자동 검증

```powershell
./gradlew.bat build :client:installDist :server:classes
javac -encoding UTF-8 -cp "client/build/install/client/lib/*;server/build/classes/java/main" -d build/verification tools/verification/RematchSmoke.java
java "-Dstdout.encoding=UTF-8" -cp "client/build/install/client/lib/*;server/build/classes/java/main;build/verification" RematchSmoke
```

별도 임시 포트의 서버와 GameSession 1·2·3개로 각각 두 판을 끝까지 진행한다.
클라이언트마다 HELLO 1회, 새 지도 2회, 새 판 최대 HP·시작 덱 10장·보호막/강화 0,
전원 동의 전 결과 유지, 로비 복귀와 준비 해제, 2·3인 미동의자 끊김 후 복귀를 검사한다.
기존 서버나 실제 게임 창은 사용하지 않는다. 서버와 클라이언트는 모두 규약 v3이어야 한다.

## 검증 기록

2026-11-25:

- 최신 main(PR #59) 병합 후 전체 `build :client:installDist :server:installDist` 성공. JUnit 618개, 실패/오류 0.
- 구현 전 새 규약·클라이언트 API가 없어 시험이 실패하는 것을 확인한 뒤 구현했다.
- 최종 RematchSmoke: 1인 로비 승인 3.805ms, 2인 0.856ms, 3인 0.991ms.
  모두 같은 연결에서 두 판 완료, 각 연결 HELLO 1회, 새 지도 2회.
  최대 HP·시작 덱·보호막/강화 초기화 및 2·3인 대기 중 끊김 후 복귀도 통과했다.
- FakeTurnTimer 회귀 시험: 지난 판의 token은 새 판에 영향 없음, 현재 token은 정상 마감.
- 콘솔 가짜 서버 시험: `again`→REMATCH, 대기 문구, WAITING 승인 뒤 같은 연결로 READY 전송.
- 결과 화면 1280×680 렌더링에서 긴 미동의자 이름 2명·비활성 다시 하기·나가기 배치를 확인했다.
- 직접 창에서 버튼을 클릭해 연속 두 판을 플레이하는 수동 확인은 아직 하지 않았다.
  자동 TCP 검증과 렌더링 확인으로 대체했다고 주장하지 않는다. 배포/병합 전 위 2~8번을 확인한다.
- 규약 v3와 구현은 ts 검토가 필요하다. main에는 직접 반영하지 않는다.
- 최신 타이머 수정(PR #59)과 합치면서 같은 전역 token을 공유하도록 정리했고,
  취소·로비 복귀 때 무효화와 rematch 회귀 시험을 유지했다. 친구의 접속·콘솔 수정도 보존했다.
- 병합 직후 기존 ConsoleClientTest 한 항목이 소켓 종료 오류로 한 번 실패했다.
  해당 클래스 단독 재실행과 이후 전체 build 재실행은 통과했다.

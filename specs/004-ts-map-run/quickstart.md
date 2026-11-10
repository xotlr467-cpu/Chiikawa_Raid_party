# Quickstart: 지도 따라 토벌하기 확인 방법 (004-ts-map-run)

구현이 끝난 뒤 이 순서대로 확인한다. 메시지 형식은 [contracts/run-protocol.md](contracts/run-protocol.md), 상태와 수치는 [data-model.md](data-model.md)를 따른다.

## 준비

- Java 21, Windows 10/11
- `./gradlew.bat test` — 모두 통과 (지도 100개 검사, 투표·보상·휴식·강화 규칙 시험 포함)

```powershell
./run-server.bat
./run-game.bat      # 창, 플레이어 수만큼
./run-client.bat    # 콘솔 (섞어도 됨)
```

## 시나리오 A — 혼자 끝까지 (SC-001)

1. 창 하나로 접속 → 우사기 → 준비 → **지도 화면**. 5층, 칸 종류, 길, 시작 위치, 고를 수 있는 1층 칸이 보이는지 본다(SC-009: 처음 보는 사람이 10초 안에 지금 위치·고를 칸·보스 위치를 말함).
2. 1층 칸을 누름 → 혼자이므로 바로 이동 → 전투 화면 위쪽에 "1층 · 일반"과 몬스터 이름·그림.
3. 이김 → 보상 화면에 카드 3장 → 하나 고름 → 지도로 돌아옴. 다음 전투에서 덱 장수가 11장인지 본다.
4. 2층에서 휴식 또는 강화 칸을 골라 결과(회복량 / "콩+")를 본다.
5. 3층 중간보스(투표 없이 바로) → 4층 → 5층 최종보스까지 가서 결과 화면에 최종 승리 또는 진 층, 지나온 길, 총 라운드가 보이는지 본다.

## 시나리오 B — 둘이 투표 (SC-003, SC-004)

1. 창 2개로 시작. 서로 다른 칸에 투표 → 상대 화면에 1초 안에 내 투표가 보이는지 본다.
2. 동점으로 두고 20초를 기다림 → P1이 고른 칸으로 가는지 본다.
3. 아무도 안 고르고 20초 → 첫 칸으로 가는지 본다.
4. 보상에서 한 명만 고르고 기다림 → 다른 사람은 "기다리는 중", 30초 뒤 넘어가는지 본다.
5. 한 명이 쓰러진 채로 전투를 이김 → 그 사람이 HP 20%로 살아나 보상을 받는지 본다.

## 시나리오 C — 셋이 하고 한 명 끊김

1. 창 3개로 시작. 투표 중에 P2 창을 강제로 끝냄 → 남은 두 명의 표로 정해지는지 본다.
2. 다음 전투에서 P2가 "연결 끊김"으로 보이고 차례를 받지 않는지 본다.
3. 보상 중에 P3 창을 끝냄 → P1이 고르면 바로 넘어가는지 본다.

## 시나리오 D — 거절

1. 지도에서 이어지지 않은 칸에 투표(콘솔 `vote 4-1`) → "갈 수 없는 칸입니다".
2. 보상 중 `end`·`play` → "아직 전투 중이 아닙니다".
3. 보상을 두 번 고름 → "이미 골랐습니다".
4. 버전 1 클라이언트로 접속 → "서버와 버전이 다릅니다"로 거절.

## 시나리오 E — 콘솔만으로 끝까지

1. `map`으로 지도 글자 보기 → `vote 1-2` → 전투 → `pick 1` 또는 `pick skip` → … → 결과.

## 창 판단 코드의 실제 TCP 연동 확인

마우스 입력 없이 별도 임시 포트의 실제 서버에 `GameSession` 두 개를 연결한다.
지도·전투·선택·결과를 거쳐 같은 판 결과와 경로를 받는지 확인한다.
이는 아래 밸런스 측정이나 시나리오 A~E의 실제 창 조작 확인을 대체하지 않는다.

```powershell
./gradlew.bat :client:installDist :server:classes
javac -encoding UTF-8 -cp "client/build/install/client/lib/*;server/build/classes/java/main" -d build/verification tools/verification/WindowRunSmoke.java
java "-Dstdout.encoding=UTF-8" -cp "client/build/install/client/lib/*;server/build/classes/java/main;build/verification" WindowRunSmoke
```

`PASS: two window sessions completed the same run over real TCP`가 나오면 통과다.
몬스터·지도는 무작위이므로 층·라운드·승패는 실행마다 다르다.

투표 변경 20회의 TCP + GameSession 반영 시간을 재려면 다음을 실행한다.
JavaFX가 실제로 그려지는 시간은 포함하지 않는다.

```powershell
javac -encoding UTF-8 -cp "client/build/install/client/lib/*;server/build/classes/java/main" -d build/verification tools/verification/WindowRunSmoke.java tools/verification/VoteSyncProbe.java
java "-Dstdout.encoding=UTF-8" -cp "client/build/install/client/lib/*;server/build/classes/java/main;build/verification" VoteSyncProbe
```

실제 창 조작과 측정 기록은 [2026-11-10 후속 검증](verification-2026-11-10.md)에 적었다.

3인 중 한 명의 연결을 투표·본인 차례·보상 중 강제로 닫아 남은 두 클라이언트의
진행을 확인하려면 다음을 실행한다. `LEAVE`를 보내지 않고 TCP 연결을 닫으며,
각 상황에서 `LEFT`, 투표·대기 제거, 끊긴 사람의 차례 제외, 최종 결과 일치를 검사한다.
실제 창 강제 종료나 사람의 체감 평가는 포함하지 않는다.

```powershell
javac -encoding UTF-8 -cp "client/build/install/client/lib/*;server/build/classes/java/main" -d build/verification tools/verification/WindowRunSmoke.java tools/verification/RunDisconnectSmoke.java
java "-Dstdout.encoding=UTF-8" -cp "client/build/install/client/lib/*;server/build/classes/java/main;build/verification" RunDisconnectSmoke
```

## 밸런스 측정 실행 (SC-006~SC-008)

```powershell
./gradlew.bat :common:classes :server:classes
javac -encoding UTF-8 -cp "common/build/classes/java/main;server/build/classes/java/main" -d build/verification tools/verification/RunBalance.java
java "-Dstdout.encoding=UTF-8" -cp "common/build/classes/java/main;server/build/classes/java/main;build/verification" RunBalance 3 20
```

**기대 결과**: 3인 20판 총 라운드 평균 15~30, 최종 승리 30~80%, 중간보스 전 패배 30% 이하. 1인·2인 최종 승리 20~90%.

# 카드 명령·통합 시험 확인 (T033·T037)

- 날짜: 2026-11-04
- 기반: `a4fc30d` (PR #27 병합)
- 담당: jy

## 자동 시험

`./gradlew.bat build --console=plain`: 전체 360개 시험, 실패 0개.
새 카드 콘솔 시험 2개는 구현 전에 실패했고 구현 후 통과했다.

- 1인 우사기: 서버에서 받은 손패의 카드를 사용하면 `BATTLE_LOG` → 한 장 줄어든
  본인 `HAND` → 기력이 비용만큼 줄어든 `BATTLE_STATE` 순서로 수신한다.
- 2·3인: 카드 결과 기록과 상태의 숫자가 모든 소켓에서 같다. 다른 사람에게 손패를 보내지 않는다.
- 기력 부족·사용한 카드 재사용을 각각 20번 거절한 뒤 다음 정상 요청의 상태와
  전송 순서를 검증한다. `card` 없는 `PLAY`는 `BAD_FORMAT`이다.
- 콘솔은 차례·기력·카드 소유·아군 대상의 유효성을 미리 판단하지 않고 요청을 보낸다.
  카드 번호·닉네임의 대소문자는 보존하며 통신 구분자 등 형식 오류만 로컬에서 안내한다.
- `hand`는 공통 카드 이름·비용·설명을 사용한다. 내 차례 시작 및 1인 다음 라운드에서
  자동으로 손패를 보여준다. 요청만으로 손패를 지우지 않는다.
- 기록은 서버 숫자를 그대로 쓴다. 연타 설명이 3×2여도 서버가 3·2를 보냈으면
  `피해 3, 2`로 표시한다. 보호막 흡수·피해·자신 보호막 등 효과 순서를 유지한다.

## 실제 서버·콘솔 프로세스

별도 `ServerMain`/`ClientMain` JVM을 실행해 다음을 확인했다.

| 확인 | 결과 |
|---|---|
| 1인 우사기 연타 | 통과: 피해 3+3, 몬스터 HP 6 감소, 기력 3→2, 손패 5→4 |
| 사용한 번호 재사용 | 통과: 서버 거절, 카드가 손패에 다시 나타나지 않음 |
| 2인 치이카와 막기 | 통과: 대상 생략 거절 후 아군 지정 시 양쪽에 보호막 6 및 같은 기록 |
| 기력 부족·사용 카드 재사용 | 통과: 각 거절 후 `status`의 기력·손패 장수 유지 |

재현(PowerShell, 저장소 루트):

```powershell
./gradlew.bat classes
New-Item -ItemType Directory -Force build/verification | Out-Null
javac -encoding UTF-8 -d build/verification tools/verification/LobbySmoke.java tools/verification/BattleCardSmoke.java
java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' -cp build/verification BattleCardSmoke
```

상세 출력은 `build/battle-card-smoke-transcript.txt`에 저장한다.
이 기록은 quickstart A 1~3·B 4·C 1~3의 카드 확인이다.
승패 화면·연결 끊김 통합 시험·전체 T047 완료를 뜻하지 않는다.

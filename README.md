# 먼작귀 토벌대

Java TCP 소켓으로 만드는 1~3인 협동 턴제 카드 게임 수업 프로젝트입니다.
콘솔 로비에서 접속·캐릭터 선택·준비를 마치면 전투 상태를 보고 턴을 종료할 수 있습니다.

## 실행 환경

- Java 21 JDK (`java -version`으로 확인)
- Gradle은 별도 설치 없이 저장소의 Wrapper를 사용합니다.
- 서버와 클라이언트를 각각 다른 터미널에서 실행합니다.

## 시험과 실행

PowerShell에서 저장소 루트를 작업 폴더로 사용합니다. 시험과 서버 실행은 다음과 같습니다.

```powershell
./gradlew.bat test
./run-server.bat
```

새 터미널에서 클라이언트를 실행합니다. 1~3명이 서로 다른 닉네임으로 접속합니다.

```powershell
./run-client.bat
```

다른 컴퓨터에서 접속할 때는 서버 컴퓨터의 주소를 지정합니다.
포트를 바꾸려면 서버와 클라이언트에 같은 포트를 지정합니다.

```powershell
./run-server.bat 6000
./run-client.bat 192.168.0.10 6000
```

`run-*.bat`은 Gradle을 거치지 않고 Java를 터미널에서 바로 실행해, 한글 화면과 입력이 터미널의 글자 방식을 따릅니다.
`./gradlew.bat :client:run`으로 실행하면 Gradle이 출력을 UTF-8로 내보내므로, 먼저 `chcp 65001`을 입력해야 한글이 깨지지 않습니다.

실제 터미널에서 한글 입출력을 확인하려면 다음을 실행합니다. 숨겨진 터미널에 키를 넣고 화면 글자를 파일로 저장합니다.

```powershell
powershell -ExecutionPolicy Bypass -File tools/verification/ConsoleEncodingCheck.ps1 -Port 6100 -OutFile console-check.txt
```

| 명령 | 기능 |
|---|---|
| `select chiikawa` | 치이카와 선택 (방어·회복) |
| `select hachiware` | 하치와레 선택 (균형·강화) |
| `select usagi` | 우사기 선택 (공격·연타) |
| `ready` | 준비 완료 |
| `unready` | 준비 취소 |
| `hand` | 내 손패의 카드 번호·이름·비용·설명 보기 |
| `play <번호>` | 몬스터·자신·아군 전원 대상 카드 사용 요청 |
| `play <번호> <닉네임>` | 아군 한 명 대상 카드 사용 요청 |
| `end` | 전투에서 내 턴 종료 요청 |
| `status` | 서버가 보낸 전투 상태와 현재 남은 시간 다시 보기 |
| `help` | 명령 안내 |
| `leave` | 방에서 나가기 |

캐릭터는 중복 선택할 수 없습니다. 준비 중 캐릭터를 바꾸려면 먼저 `unready`를 입력합니다.
모두 준비하면 서버가 자동으로 게임을 시작하며, 혼자서도 시작할 수 있습니다.
게임 시작 이후에는 라운드·차례·남은 시간과 몬스터·플레이어 상태가 표시됩니다.
전투에서는 `hand`, `play`, `end`, `status`, `help`, `leave`를 사용합니다. 턴 제한은 60초이며,
차례·기력·대상이 맞는지는 서버가 검사하고 거절 사유를 알려줍니다.
내 차례가 되면 손패가 자동으로 표시됩니다. 예: `play c7`, `play c12 ts`.
몬스터의 다음 행동과 쓰러짐·연결 끊김 상태도 표시합니다. 전투가 끝나면
승리·패배와 마지막 상태를 보여주며 `leave`로 방을 나갈 수 있습니다.

자세한 확인 절차는 [로비 quickstart](specs/001-ts-room-lobby/quickstart.md),
통신 형식은 [통신 규약 v1](specs/001-ts-room-lobby/contracts/protocol.md)을 참고하세요.
턴 진행 확인은 [전투 quickstart](specs/002-ts-turn-battle/quickstart.md)의 시나리오 B·D와
[턴 화면 검증 기록](specs/002-ts-turn-battle/turn-verification.md)을 참고하세요.
카드 사용 확인 결과는 [카드 검증 기록](specs/002-ts-turn-battle/card-verification.md)에 있습니다.
승패·끊김 확인 결과는 [결과 화면 검증 기록](specs/002-ts-turn-battle/result-verification.md)에 있습니다.
[최종 검증](specs/002-ts-turn-battle/final-verification.md)에서는 기능 확인이 통과했으나,
측정한 3인 10판 평균은 3라운드로 목표 5~10라운드에 미달해 밸런스 재검토가 남아 있습니다.

## 외부 자료와 라이선스

- 시험 전용: JUnit 5.11.4 — Eclipse Public License 2.0.
  출처: <https://github.com/junit-team/junit5/tree/r5.11.4>
- 게임 실행 코드는 Java 표준 라이브러리만 사용합니다. 외부 이미지·폰트·소리 자료는 사용하지 않습니다.
- 원작 「먼작귀」를 참고한 비상업적 수업 프로젝트이며 판매·유료 배포하지 않습니다.

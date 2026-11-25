# 서버 접속 주소 검증 기록

**날짜**: 2026-11-25
**환경**: Windows, Microsoft OpenJDK 21.0.12, PowerShell

## 자동 시험

- 구현 전에 `./gradlew.bat :server:test --tests chiikawa.server.ServerAddressTextTest` 실행: 아직 없는 ServerAddressText 참조로 컴파일 실패. 시험을 먼저 작성했음을 확인했다.
- 구현 후 루트 `./gradlew.bat test`: **714개 통과, 실패 0, 오류 0, 건너뜀 0** (기존 698 + 새 장치 시험 16).
- 서버 시험: 꺼짐, 루프백 장치·주소, IPv6 제외, 여러 IPv4·중복 제거, 가상 이름 10종·플래그·표시 이름, 순서·입력 불변, 후보 없음·조회 실패·포트 표기.
- 기존 ConsoleClientTest에 시작 안내와 인자 예시·localhost 확인 추가.

## 실제 서버 실행

`./run-server.bat`을 포트 5000으로 실제 실행했다. PTY 출력 수집기는 UTF-8로 읽으므로 처음 실행의 한글은 깨져 수집되었다. 서버를 Ctrl+C로 종료한 뒤 해당 프로세스 환경만 `$env:JAVA_TOOL_OPTIONS = '-Dstdout.encoding=UTF-8'`로 지정해 동일 스크립트를 다시 실행하여 다음을 확인했다. 실행 스크립트나 제품 인코딩 설정은 변경하지 않았다.

```text
서버 시작: 포트 5000
이 컴퓨터에서 접속: localhost:5000
같은 네트워크의 다른 컴퓨터에서 접속할 주소 후보:
  172.20.10.2:5000 (wireless_32768 / Intel(R) Wi-Fi 6 AX201 160MHz)
  172.20.10.7:5000 (wireless_32771 / Realtek 8831BU Wireless LAN WiFi 6 USB NIC)
같은 와이파이/네트워크에 연결해야 합니다. 가상 장치 표시는 이름 등에 따른 추측입니다.
첫 실행 때 Windows 방화벽 허용 창이 뜰 수 있습니다. 같은 네트워크에서 접속하려면 허용하세요.
```

두 실행 모두 Ctrl+C 뒤 `서버 종료`와 배치 종료 질문에 Y를 입력했다. `Get-NetTCPConnection -LocalPort 5000 -State Listen` 결과 없음으로 수신 소켓이 남지 않았음을 확인했다. 이 환경에는 출력 대상 가상 IPv4 후보가 없으므로 그 경우는 합성 장치 시험으로 확인했다.

## 접속 화면 배치

설치본을 `./gradlew.bat :client:installDist`로 만든 뒤 다음을 실행했다.

```powershell
javac -encoding UTF-8 -cp 'client/build/install/client/lib/*' -d client/build/address-probe tools/verification/WindowConnectSmoke.java
java '-Dstdout.encoding=UTF-8' -cp 'client/build/address-probe;client/build/install/client/lib/*' chiikawa.client.window.WindowConnectSmoke specs/009-ts-server-address/screenshots/connect.png
```

JavaFX Scene을 실제 CSS·레이아웃하여 입력 3개·버튼 1개·안내 존재와 모든 라벨/입력/버튼 경계를 확인했다. **PASS: 1280×720, 판 안, 스크롤 없음**. 안내 경계는 x=442~838, y=474~543이다. [스냅샷](screenshots/connect.png)을 직접 열어 제목·그림 대체칸·입력·안내·버튼 모두 잘리지 않는 것을 확인했다. classpath 실행에 따른 기존 JavaFX unnamed module 경고가 있었으며 배치 확인은 통과했다.

## 직접 확인 대기

- T012: 같은 네트워크의 **별도 컴퓨터**에서 서버 창 주소·포트를 입력해 실제 로비 입장하기. 두 번째 컴퓨터를 제어하지 않으므로 확인하지 않았으며 체크하지 않았다.
- Windows 방화벽 첫 허용 창은 이 환경에서 새로 재현하지 않았다. 표시될 수 있다는 안내만 검증했다.

## 최종 합치기·재시험

`git pull origin main` 실행 결과 Already up to date. 그 뒤 루트 `./gradlew.bat test --rerun-tasks`로 전체를 다시 실행했다. 11개 빌드 작업이 모두 실제 실행되었고 **714개 통과, 실패 0, 오류 0, 건너뜀 0**으로 재확인했다. `git diff --check`도 통과했다.

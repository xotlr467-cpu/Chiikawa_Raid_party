# Implementation Plan: 서버 접속 주소 표시

**Branch**: feature/ts-server-address | **Date**: 2026-11-25 | **Spec**: [spec.md](spec.md)

## Summary

ServerMain에서 시작 성공 뒤 장치를 한 번 수집한다. ServerAddressText에 불변 장치 스냅샷을 넘겨 순수 함수로 선택·정렬·문장을 만든다. GameServer와 common 프로토콜은 수정하지 않는다.

## Technical Context

- **Language/Version**: Java 21, 기존 JavaFX 21.0.5. 새 의존성 없음.
- **Primary Dependencies**: java.net.NetworkInterface, InetAddress.
- **Storage**: 시작 시점 메모리, 저장 없음.
- **Testing**: JUnit 5 합성 장치 시험, 콘솔 시험, JavaFX 배치 확인, 루트 `./gradlew.bat test`.
- **Target Platform**: Windows 서버·창·콘솔, common/server/client 세 모듈.
- **Performance Goals**: 시작 시 한 번 열거·정렬, 게임 처리 경로 영향 없음.
- **Constraints**: 007의 1280×720 접속 판, 스크롤 없음. 메시지 변경 없음.
- **Scale/Scope**: 시작 출력과 접속 안내, 1~3인 기존 게임 유지.

## Constitution Check

설계 전·후 통과. I·III: 게임 계산·검증 경로 수정 없음. II: 기존 java.net TCP와 메시지 형식 유지. IV: 인원과 무관한 시작 안내이며 기존 1~3인 시험 유지. V: 공유 게임 상태 수정 없음. VI: 기존 접속 기능 위에 필요한 안내만 추가. 추가 제약: Java, 화면/통신 분리, 외부 자료·비밀값 없음. 협업: 009 폴더·지정 가지·한국어 커밋·담당 표시.

## Project Structure

- `server/src/main/java/chiikawa/server/ServerAddressText.java`: 장치 스냅샷과 순수 안내 생성.
- `server/src/main/java/chiikawa/server/ServerMain.java`: 장치 조회·오류 복구·출력.
- `server/src/test/java/chiikawa/server/ServerAddressTextTest.java`: 경계·포트·문구 시험.
- `client/src/main/java/chiikawa/client/window/ConnectPane.java`: 짧은 안내.
- `client/src/main/java/chiikawa/client/console/ConsoleClient.java`: 접속 시 안내.
- `README.md`: 다른 컴퓨터에서 주소 입력 순서.
- `specs/009-ts-server-address/`: 명세·설계·계약·검증·점검.

## 구현 순서

합성 장치 시험 → 순수 선택·출력 → ServerMain 연결 → 창·콘솔·README → 전체 시험·실제 서버·창 확인 → 점검.

## Complexity Tracking

예외 없음. 자동 접속 시험·추천·복사 기능 없음.

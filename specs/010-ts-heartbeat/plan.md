# Implementation Plan: 연결 확인 신호와 응답 속도 표시

**Branch**: feature/ts-heartbeat | **Date**: 2026-11-25 | **Spec**: [spec.md](spec.md)

## Summary

ClientSession은 완성 줄마다 수신 마감을 갱신하고 PING에 직접 PONG을 쓰기 큐로 보낸다. 게임 큐를 거치지 않아 게임·채팅과 분리된다. 별도 감시기가 기존 close()만 호출하여 GameLoop.submitDisconnect로 이어진다. ServerConnection도 같은 감시기를 사용하며 별도 신호 타이머가 PING을 보낸다. PONG은 연결에서 소비하고 RTT 전용 리스너만 호출한다.

## Technical Context

- **Language/Version**: Java 21, 기존 JavaFX 21.0.5, java.net TCP. 새 의존성 없음.
- **Storage**: 연결별 메모리만 사용.
- **Testing**: 기존 JUnit 5, 짧은 설정 주입, 실제 TCP, 루트 `./gradlew.bat test`.
- **Target Platform / Project Type**: Windows 창·콘솔, common/server/client 세 모듈.
- **Performance Goals**: 점검 주기 최대 1초, 신호 5초 하나, 최대 3명.
- **Constraints**: UTF-8 1024바이트, 기본 5초/15초, 1280×720 판·40px 채팅 줄, JavaFX 스레드.
- **Scale/Scope**: 재접속·타인 RTT 제외.

## Constitution Check

설계 전·후 통과. I: 게임 상태는 기존 서버만 변경. II: java.net 유지, 구현과 계약을 함께 커밋, ts·jy 공동 확인. III: 기존 요청 검증 유지. IV: 1~3인에서 연결별 독립 동작. V: 수신 마감 synchronized 갱신·판정, 기존 AtomicBoolean 닫기, GameLoop 단일 게임 스레드, Platform.runLater 화면 전달. VI: 기존 001~008 위에서 연결 관리만 확장. 추가 제약: Java·화면/통신 분리, 외부 자료·비밀값 추가 없음. 협업: 지정 가지·010 폴더·담당 태그·한국어 커밋.

## Project Structure

- common/.../protocol: PING/PONG, token 검증, VERSION=4, HeartbeatSettings 기본값.
- common/.../net/ReceiveDeadline.java: 단조 시계·동기화된 수신 갱신/마감, 종료 가능한 daemon 감시기.
- server/.../ClientSession.java, GameServer.java: timeout 주입, PING 직접 응답·기존 close 경로.
- client/.../ServerConnection.java: 독립 송신/수신 감시기, 최대 16개 미응답 token→nanoTime, OptionalLong RTT·LongConsumer.
- client/.../window/ConnectionOutbox.java: active 연결 검사 후 Platform.runLater RTT 전달.
- client/.../window/GameSession.java: RTT 상태·접속 복귀 초기화. 게임 기록·Notice 변경 없음.
- client/.../window/ChatPane.java: 전용 응답 칸. console/ConsoleClient.java: ping/help.
- 각 모듈 src/test/java: 계약·마감·왕복·거절·TCP LEFT·상태·콘솔 시험.

## 응답 속도 표시 자리

007의 아래 40px 채팅 HBox 마지막에 응답 전용 110px 칸을 추가한다. 최근 글 고정 너비 330→210px로 줄여 120px를 확보하고 기존 입력·보내기·신호 버튼과 겹치지 않는다. 12px 글씨, 기본 회색, 500ms 이상 주황색. 측정 전 "응답 측정 중", 이후 "응답 32ms". 접속 화면에서 채팅 줄과 함께 숨긴다. 1280×680 게임 영역·배율은 그대로다.

## 구현 순서

계약/공통 시험 → US1 수신 마감·서버 시험/구현 → US2 클라이언트 침묵/송신 시험·구현 → US3 상태/콘솔 시험·표시 → 전체 시험·선택적 화면 사진·분석·PR.

## Complexity Tracking

예외 없음. 송신이 막혀도 마감을 확인하도록 타이머를 분리한다. 수신·판정은 같은 잠금으로 직렬화하고 기존 닫기 경로만 사용한다.

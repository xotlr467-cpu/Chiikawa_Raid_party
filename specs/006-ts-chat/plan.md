# Implementation Plan: 채팅과 빠른 신호

**Branch**: feature/ts-chat | **Date**: 2026-11-25 | **Spec**: [spec.md](spec.md)

## Summary
CHAT 요청과 CHAT_MESSAGE 알림을 추가한다. GameLoop가 검증·이름 부여·전체 전송을 직렬 처리한다.
창은 GameSession의 기록을 공통 ChatPane에 보이고 콘솔은 게임 명령보다 먼저 say를 처리한다.

## Technical Context
- **Language/Version**: Java 21
- **Primary Dependencies**: 기존 JavaFX, java.net TCP, Gradle. 새 의존성 없음.
- **Storage**: 서버 저장 없음, 창 최근 100개 메모리 기록.
- **Testing**: 기존 JUnit 5, 가짜 연결, 실제 TCP 통합 시험. 루트 ./gradlew.bat test.
- **Target Platform**: 기존 데스크톱 창·콘솔, Java 서버.
- **Project Type**: common/server/client 다중 모듈.
- **Performance Goals**: 최대 3명, 연결당 성공 전송 간격 1000ms.
- **Constraints**: UTF-8 한 줄 1024바이트, 본문 200 코드 포인트, JavaFX 스레드 갱신.
- **Scale/Scope**: 방 하나, 입장 후 모든 화면.

## Constitution Check
설계 전·후 모두 통과. I: 서버가 이름과 허용 여부 결정, 게임 상태 변경 없음.
II: 기존 TCP와 문서화된 형식 확장. III: 게임 턴 검증 유지, 채팅만 턴 독립.
IV: 1~3인 동일 경로. V: GameLoop 큐와 기존 비동기 연결 출력 사용.
VI: 기존 방·전투·지도 위에 채팅만 추가. 추가 제약 조건의 Java·화면 분리·비밀값 규칙 준수.
협업 규칙에 따라 feature/ts-chat, 한국어 커밋, 담당자 표시. ts·jy 계약 확인은 검토 대기.

## Project Structure
문서: specs/006-ts-chat의 spec, plan, research, data-model, quickstart, tasks 및 contracts/chat-protocol.md.
- common/src/main/java/chiikawa/common/protocol/: MessageType, Message, MessageCodec, Protocol, RejectCode, ChatRules.
- server/src/main/java/chiikawa/server/GameLoop.java: 연결별 마지막 성공 시각과 채팅 검증/전송.
- client/src/main/java/chiikawa/client/window/: GameSession, ChatPane, GameWindow.
- client/src/main/java/chiikawa/client/console/ConsoleClient.java: say와 출력·도움말.
- 각 모듈 src/test/java/에 계약·서버·상태·콘솔 시험.

## 구현 순서
공통 계약 → US1 서버/콘솔 전달 → US2 거절·동시성 → US3 창·빠른 신호 → README·전체 시험·일관성 재검토.
기존 GameLoop 큐·ConnectionOutbox의 Platform.runLater를 재사용한다. 게임 상태와 채팅 상태를 분리한다.

## Complexity Tracking
규칙 위반과 예외 없음. 새 프레임워크나 기록 저장을 추가하지 않는다.

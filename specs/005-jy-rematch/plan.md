# Implementation Plan: 경기 후 다시 하기

**Branch**: `feature/jy-rematch` | **Date**: 2026-11-25 | **Spec**: [spec.md](spec.md)

## Summary
결과에서 현재 참가자 전원의 REMATCH 동의를 모아 같은 연결의 로비로 복귀한다.
닉네임·캐릭터는 유지하고 준비·지난 Run·전투·표시 상태를 초기화한다.

## Technical Context
- Language/Version: Java 21, Gradle 멀티 모듈 common/server/client.
- Primary Dependencies: 기존 JavaFX 21.0.5와 JUnit 5만 사용. 새 의존성 없음.
- Storage: 서버 GameLoop 메모리의 동의 Set, 클라이언트 받은 대기 목록.
- Testing: 메시지 왕복, Room 초기화, GameLoop 1/2/3인 합의·끊김·타이머, GameSession·콘솔, 실제 TCP 두 판.
- Target Platform: Windows 10/11 창, 기존 콘솔.
- Project Type: TCP 협동 게임.
- Performance Goals: 최종 동의 후 로컬 네트워크 로비 승인 1초 이내.
- Constraints: 서버 권위, 기존 방/판 규칙 유지, 메시지 1024바이트, JavaFX 없는 판단 클래스.
- Scale/Scope: 최대 3인, 새 요청·응답 각 1종, 거절 1종, protocol v3.

## Constitution Check
- I/III: 동의·복귀·새 판 시작은 서버만 결정한다. 클라이언트는 요청과 받은 표시만 한다.
- II: 기존 TCP를 사용하며 contracts/rematch-protocol.md와 코드를 함께 변경한다.
- IV: 1·2·3인과 남은 참가자로 다시 합의하는 시험을 포함한다.
- V: GameLoop 단일 스레드의 동의 Set과 전역 타이머 token으로 지난 callback을 무시한다.
- VI: 기존 지도형 게임 위에 작은 결과→로비 흐름만 추가한다. 게임 수치와 룰은 바꾸지 않는다.
- 협업: 사용자 구현 요청에 따라 새 기능은 jy가 맡고, 규약 v3와 구현은 ts가 검토한 뒤 병합한다.
- 로컬 이미지와 기존 ImageCatalog JPG 변경은 이 기능 커밋에 포함하지 않는다.
- 설계 후 재검토: 위 원칙을 유지한다. 변경은 PR에서 검토 가능하며 main 직접 쓰기 없음.

## Project Structure
- common/protocol: MessageType, Message, MessageCodec, Protocol, RejectCode.
- server/room/Room: returnToLobby (자동 시작 없이 준비 해제).
- server/GameLoop: 동의·끊김 후 재평가·판 초기화·타이머 token.
- client/window/GameSession, ResultPane: 받은 합의 표시와 로비 승인 초기화.
- client/console/ConsoleClient: again과 같은 연결의 로비 복귀.
- tests: RematchProtocolTest, RoomRematchTest, GameLoopRematchTest,
  GameSessionRematchTest, ConsoleRematchTest 및 기존 타이머/버전 회귀 시험.
- tools/verification: 실제 TCP 연결 유지 연속 판 검증.
- specs/005-jy-rematch: spec, plan, research, data-model, contracts, quickstart, tasks, checklists.

## Dependencies and review
공통 규약 → Room/GameLoop → GameSession/콘솔 → 결과 버튼 → 실제 TCP 검증.
새 통신 규약은 ts 승인 전 merge하지 않는다. 연구 에이전트의 읽기 전용 검토 결과는 research.md에 반영했다.
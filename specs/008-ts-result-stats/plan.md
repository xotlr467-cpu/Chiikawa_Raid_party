# Implementation Plan: 결과 화면 통계

**Branch**: feature/ts-result-stats | **Date**: 2026-11-25 | **Spec**: [spec.md](spec.md)

## Summary

Run이 한 판의 RunStatistics를 소유하고 새 Battle마다 같은 객체를 전달한다. Battle은 카드 처리의 실제 EffectEntry, 몬스터 피해의 BLOCKED, settle의 DOWN을 즉시 누적한다. 서버가 부문 1등까지 정한 RUN_STATS를 최종 RUN_STATE 바로 앞에 보낸다.

## Technical Context

- **Language/Version**: Java 21, 기존 JavaFX 21.0.5. 새 의존성 없음.
- **Storage**: 현재 Run 메모리, 저장 없음.
- **Testing**: 기존 JUnit 5. 통계·Run 누적·재시작·실제 TCP 전송 순서·코덱 경계·RunView/GameSession·콘솔. 루트 `./gradlew.bat test`.
- **Target Platform**: 기존 Windows 창·콘솔과 java.net TCP 서버.
- **Project Type**: common/server/client 세 모듈.
- **Performance Goals**: 효과마다 상수 크기 덧셈, 사람 최대 3명.
- **Constraints**: 1024바이트, 1280×680, JavaFX 스레드 갱신.
- **Scale/Scope**: 결과 한 화면과 여섯 통계, 세 부문.

## Constitution Check

설계 전·후 통과. I: 서버만 집계·선정. II: java.net 유지, 구현 커밋에 계약 포함, ts·jy 공동 검토. III: 성공한 카드만 기존 검증 뒤 집계. IV: 1~3명과 LEFT 포함. V: GameLoop 단일 스레드, RunView synchronized, 창은 기존 ConnectionOutbox의 Platform.runLater 경로. VI: 기존 001~007 위에 결과 기능 추가. 추가 제약: Java만 사용, 상태/화면 분리, 외부 자료·비밀값 추가 없음. 협업: 지정 가지·008 명세·한국어 커밋·담당 태그.

## Project Structure

- `common/.../protocol/ResultStats.java`: 불변 행·부문 순번과 인코딩/디코딩. Message/MessageType/MessageCodec에 RUN_STATS 추가.
- `server/.../battle/RunStatistics.java`: 판 누적·포화 합·서버 1등 선정. Battle의 효과·막음·쓰러짐에 연결.
- `server/.../run/Run.java`: 통계 소유·공유, LEFT, 판 끝 전송.
- `server/.../GameLoop.java`: 서버 전용 종류 분류 추가, 기존 순차 전송 유지.
- `client/.../RunView.java`: 서버 스냅샷 보관, 새 RunView로 초기화.
- `client/.../ResultStatsText.java`: 창/콘솔 공용 열·수상 문구.
- `client/.../window/ResultPane.java`: 표·간단 상태·최근 기록. GameSession 기존 run.accept·changed 경로 사용.
- `client/.../console/ConsoleClient.java`: 판 끝 표·stats/help.
- 각 모듈 `src/test/java`: 집계·계약·통합·상태·콘솔 시험.

## 결과 화면 배치

1280×680 바깥 여백 20, 위 승패·길·라운드 약 95, 아래 대기·버튼 약 85. 가운데 위 통계 표(이름/상태, 피해, 준 보호막, 막음, 회복, 카드, 쓰러짐)와 부문 표시 약 170. 아래 마지막 상태·전투 기록 두 칸. 상태는 그림 대신 몬스터+3명 한 줄씩, 기록은 최근 3줄만. ScrollPane 없이 긴 기록은 말줄임·툴팁. 12자 이름·10자리 수 열 너비를 확보한다. 1·2인도 같은 구조.

## 구현 순서

계약 시험·타입 → US1 집계/누적/전송 시험·구현 → US2 1등 시험·구현 → US3 상태/콘솔 시험·표 배치 → 전체 시험·화면 사진·점검.

## Complexity Tracking

예외 없음. 보호막 소유권 큐·저장 계층을 추가하지 않는다.

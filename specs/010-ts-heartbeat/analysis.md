# Specification Analysis Report: 연결 확인 신호

**Date**: 2026-11-25
**절차**: speckit-specify → plan → tasks → implement → analyze. check-prerequisites.ps1 -Json -RequireSpec -RequireTasks -IncludeTasks로 010 경로와 필수 문서를 확인했다. extensions.yml이 없어 전후 확장 훅은 없다.

## Findings

| ID | Category | Severity | Location(s) | Summary | Recommendation |
|---|---|---|---|---|---|
| I1 | Inconsistency | LOW, 수정 완료 | spec.md Status, tasks.md T002~T013 | 구현 완료 뒤 초기 문서 상태가 남아 있었음 | 실제 확인 결과로 상태·체크 갱신 |

현재 미해결 기능 불일치·중복·모호성·원칙 위반은 없다. 사용자 지시에 따라 이 분석을 파일에 기록하고 위 문서 상태 정리를 수행했다.

## Coverage Summary

| Requirement Key | Has Task? | Task IDs | Evidence |
|---|---|---|---|
| FR-001 | Yes | T002,T004,T005,T007,T008 | 입장 전 원문 PONG, 양쪽 공통 연결 자동 PING |
| FR-002 | Yes | T003,T004,T005,T006 | TCP 로비/LEFT, 수신 재시작, GameLoop 투표/보상 이탈 |
| FR-003 | Yes | T007,T008,T009 | 침묵 서버 종료 한 번, 기존 창 disconnected 경로 |
| FR-004 | Yes | T004,T006,T009 | 본인만 PONG, 로그/상태/타이머/채팅 제한/Notice 불변 |
| FR-005 | Yes | T002,T004 | token 범위·1024/1025·v3 HELLO 거절·계약 |
| FR-006 | Yes | T007,T009,T010,T011 | 중복/이전 응답 무시, GameSession 초기화, 콘솔 측정 전/후 출력 |
| FR-007 | Yes | T009,T011,T012,T015 | Platform.runLater·active 검사, 3인 화면 사진·최소 창 |
| FR-008 | Yes | T003,T005,T008 | 단조 시계, 수신/마감 잠금, 종료 정리, 짧은 설정 주입 |
| SC-001 | Yes | T003,T004,T007 | 기본 15초, 최대 1초 점검, 시험에서는 짧은 설정 |
| SC-002 | Yes | T002,T003,T004,T007 | 계약·종료·직렬화 시험 |
| SC-003 | Yes | T004 | 실제 TCP 침묵 참가자 LEFT |
| SC-004 | Yes | T006,T009,T010,T011,T012 | 상태 불변·RTT 출력·사진 |

## Constitution Alignment

I 서버 권위 유지, II java.net 직접 구현·구현 커밋에 새 계약 포함·공동 검토는 PR에 명시, III 기존 턴 검증 유지, IV 기존 1~3인 시험 유지, V 서버 수신 처리의 큐 등록까지 ReceiveDeadline 잠금으로 직렬화하여 종료 뒤 늦은 HELLO 등록 방지·GameLoop 단일 상태 변경·JavaFX 전달 경로 유지, VI 기존 기능 위에 필요한 연결 관리만 확장. 추가 제약과 협업 규칙 위반 없음. 외부 의존성·이미지·비밀값 추가 없음.

## Metrics / Unmapped Tasks

- 요구 12개(FR 8, SC 4), 할 일 15개, 요구 커버리지 100%.
- 미해결 모호성 0, 중복 0, Critical 0, High 0, Medium 0, Low 0 (I1 수정 후).
- 연결되지 않은 기능 작업 없음. T001/T012/T013/T014는 문서·검증·PR 절차 작업이고 T015는 승인된 사람 확인 대기다.
- 구현 필수 항목은 완료. T015의 Wi-Fi/절전·1~3인 직접 조작은 미완료로 유지하며 자동 시험과 사진 확인을 사람 확인으로 바꾸어 기록하지 않았다.

## Next Actions

PR에서 ts·jy 메시지 형식 공동 검토 후 사람이 T015를 실행한다. 기능 수정이 필요한 분석 항목은 없어 추가 수정 제안 없음. PR은 병합하지 않는다.

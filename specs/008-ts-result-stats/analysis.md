# Specification Analysis Report: 결과 화면 통계

2026-11-25, speckit-analyze 절차. check-prerequisites의 spec/plan/tasks 및 research/data-model/contracts/quickstart를 확인했다. 사용자 요청에 따라 보고서를 이 파일에 기록한다. extensions.yml은 없어 실행할 훅이 없다.

## Findings

| ID | Category | Severity | Location(s) | Summary | Recommendation |
|---|---|---|---|---|---|
| I1 | Inconsistency | LOW, 수정 완료 | plan.md Project Structure, tasks.md T005 | Message 팩터리 대신 ResultStats가 Message 변환을 담당하게 구현됨 | 계획·할 일을 실제 단순한 구현에 맞춰 정리함 |
| I2 | Inconsistency | MEDIUM, 수정 완료 | contracts/stats-protocol.md 길이 | 초안 부문 필드 길이를 42로 세었으나 실제 43바이트 | 390바이트로 고치고 코덱 시험으로 정확한 크기 검증 |

현재 남은 CRITICAL/HIGH/MEDIUM/LOW 불일치 없음. 구현 뒤 계약과 최종 소스·시험을 대조했다.

## Coverage Summary

| Requirement | Has Task? | Task IDs | Evidence |
|---|---|---|---|
| FR-001 실제량·누적 | 예 | T006~T009 | BattleStatsTest, RunStatsTest |
| FR-002 보호막 기준 | 예 | T006~T007 | 자신·아군 제공 합, 본인 막음, 몬스터 막음 제외 |
| FR-003 실회복 | 예 | T006~T009 | 초과·가득 찬 HP·광역·휴식/부활 제외 |
| FR-004 부문 | 예 | T011~T012 | RunStatisticsTest 0·동점·LEFT, 서버 순번 |
| FR-005 LEFT | 예 | T007~T010 | RunStatsTest 비영 통계 보존·나감 |
| FR-006 최종 한 번·순서 | 예 | T008~T010 | RunStatsTest, StatsIntegrationTest, GameLoopBattleTest |
| FR-007 1024·수신 표시 | 예 | T003~T005, T013~T017 | 390바이트·1024/1025, 공통 불변 스냅샷 |
| FR-008 초기화 | 예 | T008, T010, T013~T016 | 실제 TCP 다시 하기, GameSession·콘솔 로비 복귀 |
| FR-009 창·스레드 | 예 | T013, T017~T018, T021 | 실제 1·2·3인 사진, ConnectionOutbox.runLater |
| FR-010 콘솔 | 예 | T015~T016 | ConsoleStatsTest 자동·stats·help |
| SC-001 실제 합 | 예 | T006~T009 | 여섯 값 및 여러 전투 쓰러짐·부활 |
| SC-002 경계 | 예 | T008, T010~T013 | 동점·0·LEFT·초기화 |
| SC-003 길이·동일 결과 | 예 | T004, T010 | 1·2·3인 실제 TCP 같은 결과 |
| SC-004 배치·재출력 | 예 | T015~T018, T021 | 사진·콘솔, 사람 직접 확인은 남김 |

## Constitution Alignment

원칙 I~VI, 추가 제약 조건·협업 규칙 위반 없음. 순수 서버 집계·기존 직접 TCP·기존 턴 검증·1~3인·단일 게임 스레드·JavaFX runLater 유지. 새 의존성·외부 자료·비밀값 없음. T022의 ts·jy 공동 메시지 형식 확인은 PR 검토로 남긴다.

## Metrics

- Requirements 14 (FR 10 + SC 4), tasks 22, coverage 100%.
- 미해결 ambiguity 0, duplication 0, critical 0, unmapped tasks 0.
- 사람 직접 시험 T021과 공동 검토 T022는 완료라고 주장하지 않는다.

## Next Actions

main 합치기 뒤 전체 시험·PR 생성(T020)을 완료했다. T021·T022를 사람이 확인한다. 자동 구현을 막는 남은 문제는 없다.

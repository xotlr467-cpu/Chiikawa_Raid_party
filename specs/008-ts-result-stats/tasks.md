# Tasks: 결과 화면 통계

**Input**: spec.md, plan.md, research.md, data-model.md, contracts/, quickstart.md
**Tests**: 기존 JUnit 방식, 시험을 먼저 작성하고 구현한다.

## Phase 1: 준비

- [x] T001 [@ts] 최신 main·008 번호·지정 가지와 원칙 확인, `.specify/feature.json` 설정
- [x] T002 [@ts] `specs/008-ts-result-stats/` 명세·계획·모델·확인 안내 작성

## Phase 2: 기초 계약

- [x] T003 [@ts @jy] `contracts/stats-protocol.md` 형식·390바이트·순서·VERSION=3 기록 (문서 작성 완료, 공동 합의·확인은 T022)
- [x] T004 [@ts] `common/src/test/.../ResultStatsTest.java` 왕복·오류·3명·1024 경계 시험
- [x] T005 [@ts] `common/src/main/.../protocol/ResultStats.java`의 Message 변환, MessageType·MessageCodec 구현

## Phase 3: US1 전체 통계

목표: 서버에서 실제량을 누적하고 최종 결과로 보낸다. 독립 확인: 단위·Run·TCP 시험.

- [x] T006 [US1] [@ts] `server/src/test/.../battle/BattleStatsTest.java` 실제 피해·막음·회복·넘침·카드·쓰러짐 시험
- [x] T007 [US1] [@ts] `server/src/main/.../battle/RunStatistics.java`, Battle 집계·LEFT 구현
- [x] T008 [US1] [@ts] `server/src/test/.../run/RunStatsTest.java` 여러 전투·LEFT·새 판 초기화·중간/최종 순서 시험
- [x] T009 [US1] [@ts] `server/src/main/.../run/Run.java`, GameLoop 공유·전송 구현
- [x] T010 [US1] [@ts] `server/src/test/.../StatsIntegrationTest.java` 실제 TCP 끝 전송·다시 하기 초기화 시험

## Phase 4: US2 부문 1등

목표: 역할별 1등. 독립 확인: 서로 다른 수상자·동점·0·LEFT.

- [x] T011 [US2] [@ts] `server/src/test/.../battle/RunStatisticsTest.java` 부문·동점·0·LEFT·포화 시험
- [x] T012 [US2] [@ts] RunStatistics 서버 부문 선정 및 ResultStats 순번 전송 구현

## Phase 5: US3 창·콘솔

목표: 서버 수신값을 표로 표시. 독립 확인: 상태·콘솔 시험과 화면 사진.

- [x] T013 [US3] [@ts] `client/src/test/.../ResultStatsViewTest.java`, window/GameSession 통계·다시 하기·끊김 시험
- [x] T014 [US3] [@ts] RunView 스냅샷·`ResultStatsText.java` 문구 구현
- [x] T015 [US3] [@ts] `client/src/test/.../ConsoleStatsTest.java` 자동 출력·stats·help 시험
- [x] T016 [US3] [@ts] ConsoleClient 결과 출력·재출력·안내 구현
- [x] T017 [US3] [@ts] ResultPane 통계 표·간단 상태·최근 3줄·스크롤 없는 배치 구현

## Phase 6: 점검·마무리

- [x] T018 [@ts] README 결과 설명·`verification.md` 시험/사진 근거 정리
- [x] T019 [@ts] speckit-analyze 결과 `analysis.md` 기록·불일치 수정
- [x] T020 [@ts] main 합치기 후 루트 전체 시험·단계 커밋·push·PR (#63)
- [ ] T021 [US3] [@ts] 사람이 창 1·2·3인 실제 플레이·클릭·확대/축소·결과·다시 하기 확인
- [ ] T022 [@ts @jy] 사람이 메시지 형식 공동 검토·PR 승인 (합치기는 이 작업 범위 밖)

## Dependencies & Parallel Examples

T001→T002→T003~T005→US1→US2→US3→점검. 같은 파일 변경은 순서대로 한다. US1의 Battle 단위 시험과 TCP 시험 준비, US3의 콘솔 시험과 창 상태 시험은 파일이 달라 병렬 가능하지만 이 작업은 한 작업자가 순서대로 수행한다. MVP는 US1의 서버 전체 통계이며 이후 부문·두 클라이언트를 연결한다.

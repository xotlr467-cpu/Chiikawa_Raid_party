# Verification: 결과 화면 통계

**확인한 날**: 2026-11-25 · **가지**: feature/ts-result-stats

## 자동 확인

Java 21, 루트 `./gradlew.bat test` 전체 **698개 통과** (common 121, server 400, client 177), 실패·오류·건너뜀 0. 기존 675개에 23개를 추가했다.

올리기 전 `git pull origin main` 결과 Already up to date. 이후 `./gradlew.bat test --rerun-tasks`로 전체 컴파일·시험을 다시 실행해 같은 698개 전부 통과했다. [검토 요청 #63](https://github.com/xotlr467-cpu/Chiikawa_Raid_party/pull/63)을 만들었고 합치지 않았다.

| 시험 | 확인한 것 |
|---|---|
| ResultStatsTest | 세 명 최대 이름·수치 390바이트, 왕복, 정확히 1024 허용·1025 거절(인코딩/디코딩), 알 수 없는 키, 잘못된 상태·음수·범위·중복 이름·순번 |
| BattleStatsTest | 실제 몬스터 HP·보호막·초과 피해, 성공 카드만, 자기 보호·막음, 회복 버림·가득 찬 HP, 광역 보호/회복의 사용자 귀속, 자해 쓰러짐·연타 |
| RunStatisticsTest | 부문별 서로 다른 1등, 동점 원래 순번, 0 없음, LEFT 값 고정, 최댓값 포화·불변 스냅샷 |
| RunStatsTest | 네 전투 합, 중간 미전송·최종 한 번·순서, 나간 사람의 비영 값 보존, 새 판 0, 전투 없이 퇴장 패배, 부활 뒤 다시 쓰러짐·자동 회복 제외 |
| StatsIntegrationTest | 실제 java.net TCP 1·2·3인에게 BATTLE_END→RUN_STATS→최종 RUN_STATE, 같은 결과, 다시 하기 뒤 첫 판 카드/피해가 남지 않음 |
| 기존 BattleIntegrationTest·GameLoopBattleTest | 실제 퇴장·패배 경로도 새 순서로 받고 턴 타이머 해제 |
| ResultStatsViewTest·GameSessionStatsTest | 서버 수신값 그대로, 잘못된 메시지 원자성, 결과 상태, 다시 하기·나가기·연결 끊김 시 비움 |
| ConsoleStatsTest | 판 끝 자동 표, stats 재출력, help 안내, 다시 하기 로비 복귀 뒤 과거 표 없음 |

추가 시험은 구현 전 작성해 누락된 타입·상태 접근으로 실패하는 것을 확인한 뒤 구현했다. 기존 종료 순서 시험도 새 계약에 맞춰 수정했다.

## 실제 JavaFX 화면 사진

저장소 밖 기존 Snap.java·SnapMain.java를 임시 폴더에 복사해 결과 확인용 drive만 바꾸었다. 포트 5055의 실제 서버에 1·2·3명이 접속·선택·준비·투표·카드 사용·턴 종료를 보내 실제 패배 결과를 받았다. 결과 메시지를 주입해 판을 끝내지 않았다. GameWindow.View와 실제 ResultPane을 그대로 사용했다.

- [1인 결과](screenshots/1-result.png): 전체 표·승패·길·라운드·상태·최근 기록·다시 하기·나가기·채팅 줄 모두 보임.
- [3인 결과](screenshots/3-result.png): 같은 내용이 모두 보이고 보이는 ScrollPane 0개.
- 2인도 동일한 자동 촬영·보이는 ScrollPane 0개 확인. 원본은 `%TEMP%/ts-result-stats-snap/2-result-real.png`.
- [3인 960×540](screenshots/3-result-960.png): 배율 0.75로 전체 화면·버튼 유지.
- [3인 최대 길이 배치 시험](screenshots/3-max-fixture.png): **별도 합성 데이터**로 12자 한글 이름(LEFT 포함)·여섯 2147483647·세 부문을 표시. 모든 숫자·이름과 버튼이 보임. 숫자 Label의 실제 폭이 선호 폭보다 작은지도 검사해 잘림 없음 확인. 이 수치는 실제 플레이 수치라고 주장하지 않는다.

사진·임시 도구 원본: `%TEMP%/ts-result-stats-snap/`. 도구 소스와 실행 파일은 저장소에 넣지 않았다. 사용한 임시 서버는 촬영 후 종료했다.

## 남은 사람 확인

tasks.md T021: 1·2·3인 창에서 실제 플레이·최종 승리·패배·LEFT·다시 하기·확대/축소·버튼 클릭. T022: ts·jy 모두 메시지 형식 확인·PR 승인. 두 항목은 체크하지 않았다.

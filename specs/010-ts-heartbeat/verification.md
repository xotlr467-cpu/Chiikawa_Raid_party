# Verification: 연결 확인 신호와 응답 속도 표시

**Date**: 2026-11-25

**PR**: [feat: 연결 확인 신호와 응답 속도 표시 #65](https://github.com/xotlr467-cpu/Chiikawa_Raid_party/pull/65), base main / head feature/ts-heartbeat. 템플릿의 모든 칸을 채웠고 메시지 형식 변경·공동 확인 필요를 명시했다. 병합하지 않았다.

## 단계별 커밋

- ba7e2f1 docs: 연결 확인 신호 명세와 구현 계획 작성
- be279dc feat: 양쪽 연결 확인과 내 응답 속도 표시 구현 (새 계약 포함)
- 925138e test: 연결 침묵 감지와 실제 TCP 이탈 처리 검증
- 891b1ef docs: 연결 확인 시험과 화면 배치 점검 결과 기록
- PR 생성 후 이 문서의 PR 주소와 T014 완료 상태를 별도 docs 커밋으로 기록한다.

## 자동 확인

- `git pull origin main`: Already up to date.
- 이후 루트 `./gradlew.bat test --rerun-tasks`: BUILD SUCCESSFUL, 전체 작업을 다시 실행했다.
- **731개 통과, 실패 0, 오류 0, 건너뜀 0**: common 137, server 409, client 185 (JUnit XML UTF-8 직접 집계).
- `:client:installDist :server:installDist` 빌드 성공. `git diff --check` 통과.

| 시험 | 확인한 내용 |
|---|---|
| HeartbeatProtocolTest | PING/PONG 값 보존, 0·선행0·최대long, 잘못된 값, 모르는 키, 1024/1025바이트, VERSION4 |
| ReceiveDeadlineTest | 단조 시계 경계, 모든 수신으로 재시작, 한 번 만료, 직접 종료 취소, 만료 뒤 작업 불가, 수신 작업/끊김 큐 등록 직렬화 |
| HeartbeatIntegrationTest | 실제 TCP 입장 전 신호·즉시 원문 응답, BAD_FORMAT/역방향 PONG/구버전 거절, 침묵 로비 퇴장·전투 LEFT, 부분 줄 마감, 일반 메시지 갱신, 로그/채팅 제한 불변 |
| GameLoopHeartbeatTest | 로비/투표/전투/보상 신호 전후 상태·타이머 불변, 채팅 제한 독립, 기존 이탈·중복 끊김 멱등 |
| HeartbeatConnectionTest | 공통 창/콘솔 연결의 신호·왕복, 일치하지 않는/중복/이전 응답 무시, 서버 침묵 감지, 일반 메시지 갱신·부분 줄 제한, 직접 종료 정리 |
| GameSessionHeartbeatTest | RTT 초기·갱신·퇴장/끊김 리셋, 늦은 화면 값 무시, Notice·채팅·게임 상태 보존 |
| ConsoleHeartbeatTest | ping 측정 전·실제 PONG 후 ms 출력, 도움말 |
| 기존 전체 시험 | 1~3인 로비·전투·판·채팅·통계·창 상태 동작 회귀, 현행 VERSION4로 예제 갱신 |

## 화면 사진

저장소 밖 제공 Snap.java/SnapMain.java를 임시 폴더에 복사해 RTT 콜백만 연결하고 실제 TCP 서버 **5059**에 3명을 접속했다. 도구 소스는 저장소에 넣지 않았다. 촬영이 끝난 뒤 해당 서버 프로세스를 종료하고 5059 LISTEN 없음도 확인했다.

- [3인 로비](screenshots/after-02-lobby.png): 채팅 줄 오른쪽 "응답 2ms", 입력·보내기·빠른 신호 유지.
- [지도](screenshots/after-03-map.png), [전투](screenshots/after-04-battle.png), [펼친 채팅](screenshots/after-05a-battle-chat-open.png): 게임 버튼 가림 없음.
- [960×540 전투 기록](screenshots/after-05c-battle-log-960.png): 손패·턴 종료·나가기·응답 표시가 판 안에 들어감, 전체 화면 스크롤 없음.
- [보상](screenshots/after-06-choice.png): 실제 전투 승리 뒤 후보·건너뛰기·채팅·응답 표시 확인.
- [결과](screenshots/after-07-result.png): 도구가 주입한 결과 상태에서 채팅·응답·버튼 자리 확인 (실제 최종보스 종료 사진은 아님).
- 1920×1032·1800×600·1000×1000 사진과 나가기 확인/취소·화면 변경 시 닫힘·퇴장 후 접속 화면도 촬영했다.
- 이 사진 환경의 캐릭터/카드 그림은 기존 리소스 대체 표시로 나왔으며 이번 확인은 배치와 응답 글씨를 대상으로 했다. 1·2인 화면 사진과 500ms 주황색 실화면은 별도로 촬영하지 않았다.

## 주요 결정

클라이언트→PING token(ASCII 십진 0~long 최댓값, 1~19자리), 서버→PONG token 원문 보존. 입장 전 허용, 기본 5초 간격·15초 완성 줄 수신 제한, 독립 daemon 감시기와 단조 시계. 서버 ClientSession.close→GameLoop.submitDisconnect, 클라이언트 기존 disconnect 경로만 사용. VERSION4로 옛 클라이언트 즉시 거절. RTT는 채팅 줄 마지막 110px, 최근 글 330→210px, 500ms 이상 주황색, 콘솔 ping/help.

## 남은 직접 확인

- [ ] T015: 실제 Wi-Fi 단절/노트북 절전, 양쪽 15초 감지·로비/전투/투표/보상 진행과 창 복귀를 사람이 확인.
- [ ] 1~3인 직접 조작·느린 네트워크에서 주황색 응답 표시 확인.
- [ ] ts·jy 둘 다 메시지 형식과 VERSION 변경 확인.

위 항목은 자동 시험이나 개발 도구 사진으로 완료 처리하지 않았다. 재접속 이어 하기·타인 RTT는 의도적으로 범위 밖이다.

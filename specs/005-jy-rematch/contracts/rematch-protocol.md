# 통신 규약 v3: 경기 후 다시 하기

001~004의 UTF-8·한 줄·1024바이트·기존 메시지 형식을 유지한다. VERSION은 3으로 올린다.
v2 HELLO는 VERSION_MISMATCH로 거절한다. 이 규약 변경은 ts의 PR 검토·승인 후 병합한다.

## 요청

`REMATCH` — 항목 없음. 입장했고 판이 최종 VICTORY/DEFEAT일 때만 허용한다.
미입장은 NOT_JOINED, 로비·진행 중은 NOT_FINISHED("경기가 끝난 뒤 다시 할 수 있습니다").
중복 요청은 멱등이다. 본인이 요청해도 서버 승인 전 로비로 이동하지 않는다.

## 응답

`REMATCH_STATE ready=<닉네임 목록>|waiting=<닉네임 목록>`

- 004의 쉼표 목록 규칙을 사용한다. 방의 현재 참가자 순서를 유지한다.
- 일부 동의·중복 요청·대기 중 나가기/끊김 때 현재 참가자에게 보낸다.
- 예: `REMATCH_STATE ready=지용|waiting=태식`.
- 현재 참가자가 모두 동의하면 마지막 REMATCH_STATE 대신
  `ROOM_STATE phase=WAITING|players=지용:CHIIKAWA:WAIT,태식:HACHIWARE:WAIT`를 보낸다.
  실제 PlayerEntry 형식은 001 encode 규칙을 따른다.
- 자동 GAME_START는 보내지 않는다. 이후 SELECT·READY·UNREADY는 기존 로비 규약을 따른다.
- 나가기/끊김이면 ROOM_STATE(IN_GAME, 남은 참가자)를 먼저 보내고
  REMATCH_STATE 또는 ROOM_STATE(WAITING)을 보낸다. 전원 나가면 기존 빈 방 초기화 경로를 따른다.

## 화면·콘솔

- ResultPane: 결과·기록 아래 다시 하기와 나가기. 요청 확인 중 또는 waiting 닉네임을 표시한다.
- ConsoleClient: `again` 명령. 결과에서만 전송하고 대기 현황을 출력한다.
- ROOM_STATE WAITING 승인 때 전투·판 상태를 비우고 기존 로비 화면/입력으로 돌아간다.

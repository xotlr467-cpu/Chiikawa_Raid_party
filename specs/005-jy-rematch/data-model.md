# Data Model: 경기 후 다시 하기

## 서버 동의
- GameLoop.rematchReady: 현재 연결된 닉네임의 Set. 순서는 room.players()의 순서로 출력한다.
- 대기자: 현재 room.players 중 Set에 없는 닉네임. 연결이 끊긴 사람은 Room에서 제거된 뒤 다시 계산한다.
- 요청 검증 순서: 미입장 → NOT_JOINED, Run 없음/아직 종료 아님 → NOT_FINISHED.
- 중복 요청: 동의는 중복 추가하지 않고 현재 REMATCH_STATE를 다시 알린다.
- 전원 동의: 참가자가 1명 이상이고 모든 현재 닉네임이 동의 목록에 있다.
  아무도 요청하지 않은 상태에서 일부가 떠나도 복귀하지 않는다.

## 로비 복귀
- Room.returnToLobby(): phase WAITING, 각 Player.ready=false. 닉네임·character·순서는 유지한다.
- GameLoop: Run=null, timer 취소/무효화, 동의 목록 비움, ROOM_STATE WAITING broadcast.
- 클라이언트: ROOM_STATE를 먼저 RoomView에 적용한 뒤 RESULT→LOBBY일 때만 RunView/BattleView를 재생성한다.
  BattleView에는 본인 WELCOME 값을 복원한다. 알림·변화·대상 선택·choicePending·rematch 상태는 비운다.
- 기존 연결은 닫지 않고 HELLO도 다시 보내지 않는다. 다음 READY 합의가 새 Run을 만든다.

## 클라이언트 동의 표시
- ready/waiting은 REMATCH_STATE에서 받은 불변 닉네임 목록이다.
- rematchPending은 전송 뒤 응답 전 중복 버튼만 막는 로컬 표시 상태다.
- REMATCH 거절 시 pending을 해제하고 기존 결과를 유지한다.
- 본인이 ready에 있으면 다시 하기 버튼을 비활성화하고 waiting 이름을 보여 준다.
- 나가기·연결 끊김·로비 복귀 시 모두 비운다.

## 타이머
- Run.timerSeq는 판 안에서의 상태 구분으로 유지한다.
- GameLoop.timerToken은 서버 루프 수명 동안 단조 증가한다. 활성 token과 다른 callback은 무시한다.
- schedule 때 token을 새로 만들고, 취소/판 초기화 때도 이전 token을 무효화한다.

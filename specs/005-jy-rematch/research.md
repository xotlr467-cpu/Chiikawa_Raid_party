# Research: 경기 후 다시 하기

## 동의와 로비 준비는 구분
- Decision: REMATCH는 결과에서의 재경기 동의이며 READY는 로비에서만 사용한다.
- Rationale: 한 사람이 다른 사람의 결과 화면을 닫지 않고 새 경기를 자동 시작하지 않는다.
- Alternatives: READY 재사용 또는 한 명 요청으로 전원 복귀는 의미 혼동과 결과 화면 중단 때문에 제외했다.

## 연결과 캐릭터 유지
- Decision: Room의 현재 참가자·캐릭터·순서를 유지하고 준비만 모두 해제한다.
  GameLoop에서 지난 Run과 동의 목록을 버리고 기존 ROOM_STATE WAITING을 보낸다.
- Rationale: TCP 재접속·HELLO·캐릭터 재선택이 필요 없다. 새 Run은 기존 준비 완료 경로로 만든다.
- Alternatives: 클라이언트 자동 재접속은 사용자 목표와 다르고 이름 충돌·접속 실패를 추가한다.

## 통신 버전 3
- Decision: 새 요청 REMATCH, 알림 REMATCH_STATE ready/waiting, 거절 NOT_FINISHED를 추가하고 VERSION=3.
- Rationale: v2 창·콘솔은 종료 후 ROOM_STATE WAITING을 받아도 이전 판을 비우고 로비로 돌아갈 수 없다.
  같은 버전 혼용을 막고 명확한 VERSION_MISMATCH를 사용한다. 과거 v2 문서는 이력으로 유지한다.
- Alternatives: 버전 유지+UNKNOWN_COMMAND 대응은 구 클라이언트가 대기에 남는 혼합 버전 문제를 남긴다.

## 타이머 세대
- Decision: GameLoop 수명 동안 증가하는 callback token을 Run.timerSeq와 분리한다.
  token이 현재 활성 token일 때만 현재 Run.timerSeq로 timeout을 호출한다. 취소 때도 token을 무효화한다.
- Rationale: 새 Run은 판 내부 번호를 다시 시작한다. 지난 판 callback을 새 판에 그대로 전달하면 잘못된 마감이 된다.
- Alternatives: cancel만 호출하면 이미 큐에 들어온 callback을 막지 못한다.

## 검증
- Decision: 기존 JUnit 5와 FakeConnection/FakeTurnTimer 및 실제 TCP 도구를 사용한다. 새 의존성은 없다.
- Rationale: 의미 있는 서버 판정·상태 초기화·동일 연결 두 판·끊김·늦은 타이머를 재현할 수 있다.
- Research review: Spec Kit plan 지시에 따라 읽기 전용 연구 에이전트가 위 확장 지점과 타이머 위험을 독립 확인했다.

# Feature Specification: 방장이 확인하고 시작하기 (ts-leader-start)

**Feature Branch**: `feature/ts-leader-start`
**Created**: 2026-12-02
**Status**: 구현·자동 확인 완료, 직접 확인·공동 검토 대기
**명세 담당자**: ts
**Input**: 캐릭터 선택과 준비만으로 저절로 시작하지 않고, 방장이 확인 창에서 예를 골라야 시작한다.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - 방장이 시작 시점을 정한다 (Priority: P1)

**Why this priority**: 모두 준비한 순간 바로 시작하면 채팅으로 작전을 나누거나 마지막으로 캐릭터를 바꿀 틈이 없다.
**Independent Test**: 1·2·3인이 모두 준비한 뒤 판이 시작되지 않다가 방장의 START로만 시작하는지 실제 TCP로 확인한다.
**Acceptance Scenarios**:
1. **Given** 1~3인이 캐릭터를 고르고 모두 준비, **When** 아무도 시작하지 않으면, **Then** 대기 중으로 남고 준비·준비 취소·채팅·나가기를 그대로 쓸 수 있다.
2. **Given** 방장 창, **When** 모두 준비하면, **Then** 시작 단추가 눌리게 되고, 누르면 "게임을 시작하시겠습니까?"와 예/아니요가 뜬다.
3. **Given** 확인 창, **When** 예를 고르면, **Then** 모두에게 같은 순서의 참가자로 판이 시작된다.
4. **Given** 확인 창, **When** 아니요·Esc·Enter(기본 아니요)·창 닫기를 하면, **Then** 아무 요청도 보내지 않는다.
5. **Given** 콘솔 방장, **When** `start` 후 `y`를 입력하면, **Then** 시작되고 그 밖의 답은 취소된다.

### User Story 2 - 서버가 방장과 조건을 지킨다 (Priority: P1)

**Why this priority**: 서버가 게임 상태의 유일한 기준이다(헌법 I·III).
**Independent Test**: 원시 TCP로 비방장·미준비·중복·잘못된 단계의 START를 보낸다.
**Acceptance Scenarios**:
1. **Given** 모두 준비, **When** 방장이 아닌 사람이 START, **Then** `NOT_LEADER`로 그 사람에게만 거절하고 상태는 그대로다.
2. **Given** 한 명이라도 캐릭터가 없거나 준비 안 됨, **When** 방장이 START, **Then** `NOT_ALL_READY`로 거절한다.
3. **Given** 이미 시작, **When** START를 또 보내면, **Then** `GAME_IN_PROGRESS`로 거절하고 판을 다시 만들지 않는다.
4. **Given** 입장 전 연결, **When** START, **Then** `NOT_JOINED`.

### User Story 3 - 방장 이어받기 (Priority: P2)

**Why this priority**: 방장이 나가도 남은 사람이 시작할 수 있어야 한다.
**Independent Test**: 3인 대기실에서 방장이 나간 뒤 다음 사람이 시작하고, 다시 하기 뒤에도 같은 방장이 시작하는지 확인한다.
**Acceptance Scenarios**:
1. **Given** 대기실, **When** 방장이 나가거나 끊기면, **Then** 다음으로 먼저 들어온 사람이 방장이 되고 모두에게 알린다.
2. **Given** 판이 끝나 다시 하기로 로비 복귀, **When** 모두 다시 준비하면, **Then** 들어온 순서의 첫 사람(그 사이 나갔으면 다음 사람)이 확인 뒤 시작한다.

### Edge Cases

- 확인 창이 열린 사이 누가 준비를 풀거나 새로 들어오거나 나가거나 방장이 바뀌면 확인 창을 닫고 예를 눌러도 보내지 않는다.
- 예를 누른 뒤 서버 답이 오기 전에는 시작을 다시 보내지 않는다. 거절이 오면 안내를 보이고 다시 시도할 수 있다.
- 준비 안 된 사람이 나가 남은 모두가 준비한 상태가 되어도 저절로 시작하지 않는다.
- 혼자서도 방장이므로 확인 뒤 시작할 수 있다.

## Requirements *(mandatory)*

- **FR-001**: 서버는 READY·UNREADY·SELECT·LEAVE·다시 하기 복귀 어떤 경우에도 저절로 시작하지 않는다.
- **FR-002**: 방장은 지금 방의 들어온 순서 첫 사람이며 `ROOM_STATE`의 `leader`로 알린다.
- **FR-003**: 서버는 START를 [규약 v5](contracts/leader-start-protocol.md)의 검사 순서로 검사한다.
- **FR-004**: 창은 방장에게만 시작 단추를 보이고, 예/아니요 확인 창을 거쳐 예일 때만 START를 보낸다.
- **FR-005**: 콘솔은 `start`와 y/n 확인으로 같은 일을 한다.
- **FR-006**: 프로토콜 버전은 5이며, 형식 변경은 같은 커밋의 규약 문서에 적는다(헌법 II).

## Success Criteria *(mandatory)*

- **SC-001**: 1·2·3인 실제 TCP에서 모두 준비 후 방장 START 전에는 GAME_START가 오지 않는다.
- **SC-002**: 비방장·미준비·중복·입장 전 START가 모두 정해진 코드로 거절되고 다른 사람에게 알림이 가지 않는다.
- **SC-003**: Gradle 전체 시험과 [확인 기록](verification.md)의 스모크가 통과한다.

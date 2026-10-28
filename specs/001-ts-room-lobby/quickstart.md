# Quickstart: 접속·방 관리 확인 방법 (001-ts-room-lobby)

구현이 끝난 뒤 이 순서대로 따라 해서 기능이 동작하는지 확인한다. PR의 "확인 방법"에도 이 문서를 연결한다.

## 준비물

- Java 21 (`java -version`으로 확인)
- Gradle 설치는 필요 없다(저장소의 `gradlew` 사용)

## 1. 자동 시험

```powershell
./gradlew test
```

**기대 결과**: 모든 시험 통과. 특히 아래 시험이 포함되어야 한다.

- `Room` 단위 시험: 입장·선택·준비·시작 규칙과 data-model.md의 거절 코드
- `MessageCodec` 단위 시험: [contracts/protocol.md](contracts/protocol.md)의 예시 메시지 변환
- 통합 시험: 실제 서버 + 소켓 3개 시나리오, 같은 캐릭터 동시 선택 20회 반복(SC-003)

## 2. 서버 실행

```powershell
./gradlew :server:run            # 기본 포트 5000
./gradlew :server:run --args="6000"   # 다른 포트
```

**기대 결과**: `서버 시작: 포트 5000` 같은 안내가 나오고 대기한다.

## 3. 콘솔 클라이언트로 확인 (터미널 3개)

```powershell
./gradlew :client:run --args="localhost 5000"
```

클라이언트 명령: `select <chiikawa|hachiware|usagi>`, `ready`, `unready`, `leave`, `help`

### 시나리오 A — 3인 정상 진행 (SC-004)

1. 터미널 3개에서 각각 닉네임 `ts`, `mj`, `guest`로 접속
   → 세 화면 모두 참가자 3명이 보인다
2. 각자 `select usagi`, `select chiikawa`, `select hachiware`
   → 세 화면 모두 캐릭터가 반영된다(1초 안, SC-002)
3. 두 명만 `ready` → 게임이 시작되지 않는다
4. 마지막 한 명이 `ready` → 세 화면 모두 "게임 시작"과 참가자·캐릭터 목록이 나온다

### 시나리오 B — 막아야 하는 상황

1. 2명 접속 후 둘 다 `select usagi` → 두 번째 사람에게 "이미 선택된 캐릭터입니다"
2. 캐릭터 없이 `ready` → "캐릭터를 먼저 선택하세요"
3. `ready` 후 `select chiikawa` → "준비를 취소한 뒤 캐릭터를 바꿀 수 있습니다"
4. 3명이 있는 상태에서 4번째 접속 → "방이 가득 찼습니다" 후 연결 종료
5. 이미 있는 닉네임으로 접속 → "이미 사용 중인 닉네임입니다", 다른 닉네임으로 다시 입력 가능
6. 게임 시작 후 새로 접속 → "게임이 진행 중입니다" 후 연결 종료

### 시나리오 C — 연결 끊김 (SC-005)

1. 2명 접속, 한 명이 캐릭터를 고른 뒤 그 터미널을 강제로 닫는다
   → 남은 사람 화면에서 그 플레이어가 사라지고, 그 캐릭터를 고를 수 있다
2. 다른 사람이 모두 준비 완료한 상태에서 준비 안 한 사람이 `leave`
   → 남은 사람들로 게임이 시작된다
3. 서버를 끄면 → 클라이언트에 "서버와 연결이 끊겼습니다"
4. 서버가 꺼진 상태에서 클라이언트 실행 → "서버에 연결할 수 없습니다"

### 시나리오 D — 1인 플레이

1. 혼자 접속 → `select chiikawa` → `ready`
   → 바로 게임 시작

## 4. 통신 규약 직접 확인 (선택)

클라이언트 없이 규약만 확인하고 싶을 때:

```powershell
ncat localhost 5000
HELLO version=1|nickname=test
```

**기대 결과**: `WELCOME nickname=test`와 `ROOM_STATE ...` 줄이 돌아온다.

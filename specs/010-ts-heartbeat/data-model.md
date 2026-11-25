# Data Model

- HeartbeatSettings: intervalMs·timeoutMs 양수, intervalMs < timeoutMs. DEFAULT 5000/15000. 생성자 주입으로 시험 단축.
- ReceiveDeadline: lastReceivedNanos, closed, timeoutNanos. 갱신·판정 synchronized. 연결 완료→활성→마감 또는 직접 종료. 마감 뒤 갱신 무효.
- PING/PONG: token 필수, 십진 0~9223372036854775807. 원문 보존(선행 0 허용), 모르는 키 무시.
- RTT: 연결별 증가 token·송신 nanoTime, 최대 16개. PONG 한 번만 사용, 이미 표시한 token보다 오래된 응답 무시. lastRttMs OptionalLong, 종료 때 비움.
- GameSession RTT: 화면 스레드에서만 접근, 접속 화면 복귀 시 empty. 게임 상태·Notice와 독립.

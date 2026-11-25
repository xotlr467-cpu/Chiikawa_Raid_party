# Research

- **Decision**: 클라이언트 PING, 서버 PONG. **Rationale**: 내 RTT 측정과 양쪽 침묵 감지를 하나로 충족. **Alternatives**: 서버 PING은 RTT 전달 메시지가 더 필요하고 양방향은 중복이다.
- **Decision**: VERSION 3→4. **Rationale**: 옛 클라이언트는 주기 송신 의무를 모르므로 호환되지 않는다. **Alternatives**: v3 유지 시 정상 사용자가 15초 뒤 강제 퇴장한다.
- **Decision**: 완성 줄 기준 단조 시계. **Rationale**: 기존 bounded line·1024바이트 검증 유지, 부분 줄도 마감됨. **Alternatives**: SO_TIMEOUT은 부분 바이트가 계속 오면 줄 완성 없이도 미뤄진다.
- **Decision**: 기존 close()/disconnect(). **Rationale**: AtomicBoolean·GameLoop 퇴장/LEFT 재사용. **Alternatives**: 타이머가 게임을 직접 수정하면 원칙 V 위반.
- **Decision**: RTT 전용 listener·최대 16개 미응답. **Rationale**: 기록·알림과 분리, 중복·이전 응답 무시, 메모리 상한 유지.

근거: ClientSession·ServerConnection·ConnectionOutbox 및 001/002/004/005/006/007/008 계약 직접 확인. 새 외부 자료 없음.

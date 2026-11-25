# 설계 결정

## 장치 수집과 순수 처리 분리

- **Decision**: ServerMain만 NetworkInterface를 열거한다. ServerAddressText는 불변 Device 목록·포트·조회 실패 여부만 받는다.
- **Rationale**: 실제 장치 없이 경계를 재현한다. DNS 조회는 하지 않는다.
- **Alternatives considered**: 로컬 호스트 주소 하나는 여러 후보를 놓친다. 외부 접속으로 IP 확인은 범위 밖이다.

## 가상 장치 추정

- **Decision**: spec의 이름 토큰과 isVirtual 플래그 중 하나면 가상 추정으로 뒤에 배치한다.
- **Rationale**: Java 플래그로 모든 가상 어댑터를 알아낸다고 보장할 수 없어 추측임을 표시한다.
- **Alternatives considered**: 사설 IP만 고르거나 가상 후보를 숨기면 유효한 주소를 놓칠 수 있다.

## 실패와 배치

- **Decision**: SocketException·SecurityException이면 조회 실패·후보 없음·localhost 안내 뒤 서버는 계속 실행한다. 창은 기존 카드에 최대 396px의 줄바꿈 안내를 더한다.
- **Rationale**: 안내 실패가 게임 시작을 막지 않고 기존 입력 방식과 007 배치를 유지한다.
- **Alternatives considered**: 서버 종료·팝업·스크롤은 불필요하다.

기존 코드·프로젝트 제약에 따른 결정이다. 새 외부 의존성과 미결정 항목 없음.

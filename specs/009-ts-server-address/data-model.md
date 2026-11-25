# 데이터 구조

## Device (서버 내부 스냅샷)

- `name`, `displayName`: 장치 이름·표시 이름. 표시 이름이 없으면 이름만 사용.
- `up`, `loopback`, `virtual`: 장치 상태.
- `addresses`: InetAddress 목록. 생성 때 List.copyOf로 불변 복사.

up이고 !loopback인 장치에서 Inet4Address이며 !isLoopbackAddress인 주소를 고른다. 장치별 같은 주소는 중복 제거한다. 가상 추정, 장치 이름, 주소 문자열 순으로 정렬한다. 상태 전이·저장·네트워크 메시지 없음.

## 시작 안내

입력은 Device 목록·실제 포트·조회 실패 여부, 출력은 불변 문자열 목록이다. 게임 상태와 독립이다.

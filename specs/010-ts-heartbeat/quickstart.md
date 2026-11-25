# Quickstart

1. Java 21에서 `./gradlew.bat test` 실행. 모든 시험이 통과해야 한다.
2. `./gradlew.bat :server:run --args="5056"`, 창·콘솔 실행 후 20초 대기. 연결 유지·응답 갱신, 콘솔 `ping`·`help` 확인.
3. 1~3명 로비·투표·전투·보상·결과에서 채팅·버튼·응답을 함께 확인. 최소 창에서도 가림이 없어야 한다.
4. 사람이 Wi-Fi 단절/노트북 절전으로 양쪽 끊김·LEFT와 창 접속 복귀 확인. 직접 하기 전에는 체크하지 않는다.
5. 사용한 서버 종료. 세부는 [heartbeat-protocol.md](contracts/heartbeat-protocol.md).

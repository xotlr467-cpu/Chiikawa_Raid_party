# 통신 규약 v3 확장: 결과 통계

**이 문서를 바꾸면 ts·jy 둘 다 확인해야 한다.**

001의 UTF-8·한 줄 1024바이트·구분자·모르는 키 무시 규칙 유지. 006 관례대로 Protocol.VERSION=3 유지. 서버·창·콘솔은 함께 갱신한다.

## 서버 → 클라이언트

`RUN_STATS players=<행 목록>|damageLeader=<순번>|shieldLeader=<순번>|healLeader=<순번>`

- 행: `닉네임:ACTIVE또는LEFT:피해:준보호막:막음:회복:카드:쓰러짐`, 쉼표 구분.
- 1~3명, 원래 P1 순서. 이름은 001의 1~12자 한글·영문·숫자·_ 규칙.
- 여섯 수치는 십진 0~2147483647, 초과 누적은 최댓값 유지.
- 부문 순번 1~행 수, 0은 수상자 없음. 서버가 양수 최댓값·동점 앞 순번으로 선정. LEFT 포함.
- 현재 접속자 모두에게 전송. 클라이언트 요청 없음.

```text
RUN_STATS players=태식:ACTIVE:82:0:4:0:12:0,지용:LEFT:15:31:10:9:8:1|damageLeader=1|shieldLeader=2|healLeader=2
```

## 길이

12자 한글 이름 36 + ACTIVE 6 + 여섯 10자리 수 60 + 콜론 7 = 행당 109바이트. 세 행+쉼표 2 =329. 머리말 `RUN_STATS players=` 18, 부문 필드 `|damageLeader=1|shieldLeader=1|healLeader=1` 43 = 총 **390바이트**(LF 포함 391). LEFT는 더 짧다. 확장 키로 정확히 1024/1025바이트 경계를 시험한다.

## 순서·수명

004 전투 끝 BATTLE_LOG → HAND → BATTLE_STATE → BATTLE_END 뒤 **RUN_STATS → RUN_STATE(VICTORY/DEFEAT)**. 전투 없이 전원 퇴장으로 끝나도 같은 통계·최종 상태 순서. 중간 REWARD에는 보내지 않는다. LEAVE의 ROOM_STATE 선행 유지. GameLoop 큐에서 한 번에 처리한다.

다시 하기 승인 ROOM_STATE(WAITING)에 클라이언트 통계를 비우며 새 Run은 0부터 시작한다. 최종 결과 뒤 퇴장으로 확정 통계를 다시 보내지 않는다.

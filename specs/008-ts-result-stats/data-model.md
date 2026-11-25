# 결과 통계 모델

## RunStatistics (서버)

원래 입장 순서 이름 → 여섯 비음수 int와 LEFT. damage(몬스터 HP), shield(제공), blocked(본인 막음), healing(카드 실회복), cards(성공 카드), downs(생존→쓰러짐). long 중간합을 Integer.MAX_VALUE에서 포화한다. LEFT는 멱등이며 이후 증가하지 않는다.

Run 생성(0) → Battle들 공유 → leave(LEFT) → 최종 결과 고정. 다시 하기는 새 Run·통계. 휴식·자동 부활은 제외.

## ResultStats (공통 불변 스냅샷)

1~3개 Row(nickname, left, damage, shield, blocked, healing, cards, downs), damageLeader/shieldLeader/healLeader. 순번 1~행 수, 0이면 없음. 이름 중복·잘못된 이름·음수·상태·범위·순번 오류를 거절한다. 클라이언트는 선정하지 않는다.

## RunView

Optional<ResultStats>. 전체 검증 후 한 번에 교체. 새 RunView(다시 하기 승인·나가기·끊김)에는 없음.

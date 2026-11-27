# Data Model
- CharacterMotion: IDLE, ATTACK, HIT, SUPPORT, VICTORY. 파일명 소문자 enum + .gif.
- GifClip: 합성 ARGB 프레임·양수 지연(ms). 지연 0은 100ms. 화면 최대 1024×1024, 합성 픽셀 최대 32,000,000, 최대 500프레임·60초. 초과·손상은 대체 그림.
- CharacterSprite: 캐릭터·기본 노드·독립 Timeline·현재 모션. IDLE 반복 → 행동 한 주기 → IDLE. detach 중지, reattach 이어 재생. 쓰러짐은 정지 그림.
- MotionEvent: 대상 닉네임·모션. 승인 로그에서 생성 후 한 번 소비. 새 전투·나가기·다시 하기 큐 초기화.
- VictoryPortraits: 현재 BattleView 객체와 생존자 초상화. 같은 전투의 갱신에는 승리 재실행 안 함.

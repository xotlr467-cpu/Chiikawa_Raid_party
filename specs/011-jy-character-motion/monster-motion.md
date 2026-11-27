# 몬스터 모션 확장
2026-11-27 사용자 요청. 담당 @jy.

- 기존 기능 확장: GOBLIN, CHIMERA, DEKATSUYO, ANOKO 대기·공격·피격.
- 경로 images/monster/<KIND>/{idle,attack,hit}.gif. 기존 정지 그림 유지.
- 몬스터 승인 행동은 attack, 양수 DAMAGE는 hit, HP0은 정지 그림. 서버·프로토콜 불변.
- 캐릭터와 같은 해독·한 주기·독립 재생·누락 대체·detach 중단을 재사용.
- [x] T011 [@jy] ImageCatalog/CharacterSprite 재생 재사용.
- [x] T012 [@jy] MotionEvent/BattlePane 몬스터 이벤트 연결.
- [x] T013 [@jy] 로컬 폴더·README 안내·이벤트 회귀 시험 갱신.

2026-11-27 추가 요청: 캐릭터 크기 차이 보정. ImageCatalog에서 전체 프레임의 불투명 영역 합집합으로 투명 여백을 제외하고 표시한다. 원본 GIF와 프레임 간 상대 위치·타이밍은 유지한다. 몬스터도 같은 보정을 적용한다.

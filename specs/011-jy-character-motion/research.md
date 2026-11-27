# Research

## GIF
- Decision: ImageIO 해독 + static WritableImage + 초상화별 Timeline.
- Rationale: JavaFX Image는 공개 play/stop/restart/completion API가 없고 공유된 Image는 재생 위상도 같다. GIF의 delayTime·오프셋·disposal·투명도를 합성한다.
- Alternatives: native GIF + 고정 타이머는 실제 주기를 보장하지 못한다. javafx.swing·외부 라이브러리는 불필요하다.
- 공식 자료: https://openjfx.io/javadoc/21/javafx.graphics/javafx/scene/image/Image.html , https://docs.oracle.com/en/java/javase/21/docs/api/java.desktop/javax/imageio/metadata/doc-files/gif_metadata.html
- Spec Kit 연구 에이전트의 읽기 전용 조사와 기존 코드 확인으로 결정.

## 이벤트와 수명
- Decision: BATTLE_LOG ACTION의 CardRef를 분류한다. DAMAGE 카드=ATTACK, HEAL/BUFF=SUPPORT, 양수 DAMAGE 대상=HIT. LOSE_HP 제외. 연타 대상 중복 제거.
- Rationale: 모든 친구에게 승인 로그가 전달되며 거절에는 없다. 전투 규칙 재계산이 아니다.
- Alternatives: 클릭 재생은 거절에도 재생한다. 상태 차이만으로는 사용자를 모른다.
- Decision: 초상화 노드 유지, detach 시 중지. 보상·결과 화면에서 생존자 승리를 보여준다.
- Rationale: 전투 종료 즉시 보상으로 이동하며 채팅 갱신에 행동을 재실행하면 안 된다.

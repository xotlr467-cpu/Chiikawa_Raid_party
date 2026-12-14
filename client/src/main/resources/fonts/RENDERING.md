# 주아체 렌더링

## 구현
- UI는 JavaFX Scene Graph이며 Graphics2D.drawString을 사용하지 않는다. KEY_TEXT_ANTIALIASING/KEY_FRACTIONALMETRICS는 적용 대상이 아니다.
- 주아체 Regular 원본을 등록·캐시하고 CSS 및 인라인 중복 bold 지정은 normal로 정리했다.
- Text에 grayscale smoothing을 명시한다. GRAY는 JavaFX 기본 스무딩이기도 하며 이번 수정은 AA가 꺼져 있었다는 의미가 아니다.
- 메인 창 forceIntegerRenderScale=false로 모니터의 fractional outputScale을 사용한다. 강제 100% DPI·prism/glass 내부 속성은 사용하지 않는다.
- UI를 snapshot 이미지로 바꿔 확대하는 코드와 cache=true는 없었다. 기존 Scene Graph 변환은 게시판 정렬·창 대응을 위해 유지한다. 매우 작은 창에서의 축소 한계는 남는다.
- 본문 16px, 10~11px 보조 글씨는 12px로 보완. 제목·버튼·수첩 등의 기존 크기 계층 유지. 지도 pictogram만 Segoe UI Symbol로 보완하며 일반 UI 텍스트는 BM JUA.

## 2026-12-14 확인
- 실제 모니터 outputScale=1.25, renderScale=1.25, forceIntegerRenderScale=false.
- Label/TextField/Button의 BM JUA Regular 및 Text GRAY smoothing, 폰트 캐시 재사용 확인.
- client:test 및 client:installDist PASS.
- 접속 화면 렌더링, 로비 1280/960·3명·긴 닉네임·선택/준비, 지도 1~3명 HP/투표/초점, 전투·결과·모션 smoke PASS.
- 실제 모든 Windows 배율·여러 모니터 간 이동·모든 GPU에서의 시각 품질 비교는 미확인. 기존 보간·배율 변환을 완전히 제거하지 않았으므로 모든 크기에서 동일한 선명도를 보장하지 않는다.

공식 근거:
- https://openjfx.io/javadoc/21/javafx.graphics/javafx/scene/text/FontSmoothingType.html
- https://openjfx.io/javadoc/21/javafx.graphics/javafx/stage/Window.html

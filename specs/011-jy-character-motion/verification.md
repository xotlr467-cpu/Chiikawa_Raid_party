# Verification: jy 캐릭터 모션

2026-11-27, Windows, Java21. 최신 main `de65f77`을 먼저 통합하고 `feature/jy-character-motion`에서 구현.

## 결과
- 명세 품질 체크리스트 16/16 PASS. T001~T010 구현·개발자 검증 완료.
- `./gradlew.bat test build :client:installDist`: PASS. client 195 + common 137 + server 425 = **757 tests**, 실패·오류·건너뜀 0.
- 새 자동 시험 10개: 전 캐릭터 카드·강화 카드 분류, 1~3인 연타 피해 중복 제거, 보호막·자해 제외, 채팅·거절·나가기·새 전투, GIF 지연·오프셋·disposal previous/background/keep·투명도·손상·크기 제한.
- JavaFX 실제 Timeline smoke: **PASS**. 생성한 14개 합성 GIF, 독립 재생, 한 주기 후 대기 복귀, 누락 응원 대기 대체, detach 중단·재부착 후 완료, 쓰러짐 정지, 로비·전투·승리 갱신 시 노드 유지 확인.
- 1280×680 스냅샷 `build/motion-fixtures/{lobby,battle,result}.png` 시각 확인. 합성 GIF는 단색 사각형이므로 실제 캐릭터 움직임 품질 검증과 구분한다.
- `git diff --check` PASS. 서버·공통 프로토콜·새 의존성 변경 없음. 기존 로컬 JPG 지원·원본 PNG 보존. 원본 자료는 스테이징·커밋하지 않음.

## 재현
```powershell
./gradlew.bat :client:test :client:installDist
javac -cp "client/build/install/client/lib/*" -d build/motion-smoke tools/verification/CharacterMotionSmoke.java
java -cp "build/motion-fixtures;build/motion-smoke;client/build/install/client/lib/*" chiikawa.client.window.CharacterMotionSmoke build/motion-fixtures
```

생성 자료는 build 아래에만 저장하며 실제 사용자 GIF를 덮어쓰지 않는다. 정상 게임은 위 시험 자료 classpath를 사용하지 않는다.

## 남은 사용자 자료 확인
사용자 캐릭터 GIF 14개가 제공되었으며 실제 파일 전부 해독 성공을 확인했다. 이후 투명 여백을 전체 프레임 합집합으로 제외해 크기를 보정하고, 접속 화면 정지 그림도 투명 여백을 제외하도록 수정했다. 각 수정 후 client:test 및 client:installDist PASS.
친구와 실제 1~3인 플레이 및 최종 모션 타이밍 시각 검증은 quickstart대로 추가 확인한다. 몬스터 GIF는 아직 미제공이므로 기존 정지 그림으로 대체한다. 원본 PNG/GIF는 PR에 포함하지 않는다.

## Hooks
`.specify/extensions.yml` 없음. specify/plan/tasks/implement 전후 확장 훅 없음.

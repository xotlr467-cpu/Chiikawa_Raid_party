# Tasks: jy 캐릭터 모션
**Input**: spec.md, plan.md, research.md, data-model.md, contracts/.

## Phase 1: Setup
- [x] T001 [@jy] 기능 브랜치·명세·계약 작성 in specs/011-jy-character-motion/.
## Phase 2: Foundation
- [x] T002 [@jy] GIF 프레임·오프셋·disposal·지연·제한 해독 in client/src/main/java/chiikawa/client/window/GifClip.java. 화면 최대 1024×1024, 합성 픽셀 최대 32,000,000, 최대 500프레임·60초, 지연 0은 100ms.
- [x] T003 [@jy] 독립 재생·detach 중단·대체 경로 in client/src/main/java/chiikawa/client/window/{CharacterMotion,CharacterSprite,ImageCatalog}.java.
## Phase 3: US1
- [x] T004 [US1] [@jy] 대기·준비 승인 승리와 기존 선택 표시 유지 in client/src/main/java/chiikawa/client/window/LobbyPane.java.
## Phase 4: US2
- [x] T005 [US2] [@jy] 승인 로그 모션·연타 중복 제거·자해 제외·한 번 소비 in client/src/main/java/chiikawa/client/window/{MotionEvent,GameSession}.java.
- [x] T006 [US2] [@jy] 전투 초상화 유지와 모션 적용 in client/src/main/java/chiikawa/client/window/BattlePane.java.
- [x] T007 [US2] [@jy] 보상·최종 승리 생존자 모션 in client/src/main/java/chiikawa/client/window/{VictoryPortraits,ChoicePane,ResultPane}.java.
## Phase 5: US3
- [x] T008 [US3] [@jy] 해독·이벤트·독립 재생·누락·갱신 회귀 시험 in client/src/test/java/chiikawa/client/window/.
## Phase 6: Polish
- [x] T009 [@jy] 로컬 자료 폴더 생성·README 경로·검증 결과 in README.md and specs/011-jy-character-motion/verification.md.
- [x] T010 [@jy] 전체 test/build 및 변경 검토, 결과 기록 in specs/011-jy-character-motion/verification.md.

## Dependencies / Strategy
T001 → T002 → T003 → T004 (MVP) → T005 → T006 → T007 → T008 → T009 → T010.
순차 구현한다. 자료 폴더 준비와 문서 초안은 코드와 독립적으로 병행 가능. 각 스토리의 독립 시험은 spec.md와 quickstart.md 참조.

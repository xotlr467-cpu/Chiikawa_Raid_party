# Implementation Plan: jy 캐릭터 모션
**Branch**: `feature/jy-character-motion` | **Date**: 2026-11-27 | **Spec**: [spec.md](spec.md)

## Summary
기존 JavaFX 초상화에 GIF를 연결한다. ImageIO로 합성된 프레임을 캐시하고 초상화마다 Timeline을 둔다. BATTLE_LOG 승인 로그에서 화면 이벤트를 만들고 한 번 소비한다. 서버·프로토콜 변경 없음.

## Technical Context
- Java 21, 기존 OpenJFX 21.0.5, JDK java.desktop ImageIO. 신규 라이브러리 없음.
- 로컬 resources/images/characters/<CHARACTER>/<motion>.gif와 프레임 캐시.
- JUnit5 이벤트·누락·GIF 합성·재생 수명 검증, 전체 Gradle test/build.
- Windows 데스크톱, 1~3인, 14개 자료. 해독은 한 번, 재생은 독립 Timeline.
- 자료의 출처·이용 조건은 사용 전 확인하며 원본 자료는 커밋하지 않는다.

## Constitution Check
설계 전·후 PASS: 서버 권위·TCP 불변, 1~3인, 순수 이벤트와 FX 화면 분리, 서버 동시성 변경 없음, jy 기능 브랜치. PR은 상대방 검토 후 합친다.

## Project Structure
- client/src/main/java/chiikawa/client/window/{CharacterMotion,GifClip,CharacterSprite,MotionEvent,VictoryPortraits}.java
- 기존 ImageCatalog, LobbyPane, BattlePane, GameSession, ChoicePane, ResultPane 통합.
- client/src/test/java/chiikawa/client/window/: 모션 이벤트·해독·재생 시험.
- specs/011-jy-character-motion/: spec, plan, research, data-model, contracts, quickstart, tasks, verification.

## Complexity Tracking
위반 없음. native Image는 한 주기 완료·독립 재생 제어가 불가능하여 작은 프레임 해독기를 사용한다.

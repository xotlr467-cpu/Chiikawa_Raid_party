# Implementation Plan: 나가기 확인과 화면 비율 맞추기

**Branch**: feature/ts-leave-and-fit | **Date**: 2026-11-25 | **Spec**: [spec.md](spec.md)

## Summary

창 화면만 바꾼다. 게임 화면 전체를 1280×720 한 판(16:9)으로 그리고, 창 크기에 맞춰 같은 배율로 키우고 줄여 가운데에 놓는다.
006의 160px 채팅 칸은 아래 40px 한 줄(기록 열기·최근 글·입력·빠른 신호)과, 필요할 때만 게임 화면 위에 펼치는 글 목록으로 바꾼다.
알림 줄은 게임 화면을 밀지 않고 위에 겹쳐 보인다. 나가기 버튼과 창 닫기(X)는 화면에 맞는 확인 창을 거친다.
판단(확인 안내 글, 배율, 안 읽은 글 수)은 화면 없는 작은 클래스로 나눠 시험한다.

## Technical Context

- **Language/Version**: Java 21
- **Primary Dependencies**: 기존 JavaFX 21.0.5(`javafx.controls`). 새 의존성 없음.
- **Storage**: 없음. 채팅 접힘·안 읽은 수는 창 메모리에만 둔다.
- **Testing**: 기존 JUnit 5. 확인 안내·배율·채팅 접힘 판단은 화면 없이 단위 시험. 화면 배치는 실제 서버에 접속해 화면을 찍는 확인(quickstart)으로 본다. 루트 `./gradlew.bat test`.
- **Target Platform**: Windows 10/11 데스크톱 창(1920×1080 화면, 배율 100%에서 확인).
- **Project Type**: common/server/client 다중 모듈 중 client 창 패키지만 바꾼다.
- **Performance Goals**: 창 크기를 바꿀 때 배율 계산은 한 번의 나눗셈. 화면 갱신 횟수는 지금과 같다.
- **Constraints**: 화면 갱신은 JavaFX 스레드에서만. 서버·공통·통신 규약·콘솔은 바꾸지 않는다. 기준 크기 1280×720, 가장 작은 창 960×540.
- **Scale/Scope**: 창 화면 여섯 개(접속·로비·지도·전투·보상/강화·결과)와 채팅·알림·확인 창.

## Constitution Check

설계 전·후 모두 통과.

- **I 서버 기준**: 확인 창은 보내기 전에 묻기만 한다. 나가기를 고르면 지금과 같은 LEAVE를 보낸다. 게임 상태는 계산하지 않는다.
- **II TCP 직접 구현**: 통신 코드와 메시지 형식을 바꾸지 않는다. 공동 형식 확인이 필요 없다.
- **III 턴 검증**: 서버 검증을 그대로 쓴다. 확인 창이 열려 있어도 차례 제한 시간은 서버가 센다.
- **IV 1~3인**: 1·2·3인 전투(전투 기록 열기 포함)를 같은 배치로 확인한다.
- **V 동시성**: 화면 요소는 JavaFX 스레드에서만 바꾼다. 수신은 기존 ConnectionOutbox의 Platform.runLater를 그대로 탄다.
- **VI 단계 개발**: 001~006 위에 창 배치만 고친다.
- **추가 제약 조건**: Java만 쓴다. 화면 코드와 판단 코드를 나눠 화면 없이 시험한다. 새 외부 자료·비밀값 없음.
- **협업 규칙**: 가지 `feature/ts-leave-and-fit`, 명세 `specs/007-ts-leave-and-fit`(006 다음 번호), `<종류>: <내용>` 커밋, 할 일에 `[@ts]`.

## Project Structure

문서: `specs/007-ts-leave-and-fit/`의 spec, plan, research, data-model, contracts/window-layout.md, quickstart, tasks.

```text
client/src/main/java/chiikawa/client/window/
├── GameWindow.java      # 창 시작·닫기 확인. 배치는 View에 맡긴다
├── GameWindow.View      # (GameWindow 안) 1280×720 판, 배율, 알림·채팅 겹침 층, 나가기 확인 창
├── WindowFit.java       # 새: 창 안쪽 크기 → 배율·여백 (판단만)
├── LeaveConfirm.java    # 새: 화면 → 확인 창 제목·안내 (판단만)
├── ChatFold.java        # 새: 접힘/펼침·안 읽은 수·강조할 새 글 (판단만)
├── ChatPane.java        # 006 칸 → 아래 한 줄(최근 글 칸 포함) + 펼치는 목록
├── GameSession.java     # 받은 채팅 수 세기(chatReceived) 추가
└── LobbyPane / MapPane / BattlePane / ChoicePane / ResultPane
                         # 나가기 버튼이 바로 나가지 않고 확인 요청을 부른다
client/src/main/resources/window/game.css   # 여백·알림·채팅 줄·최근 글 칸·목록·확인 창 모양
client/src/test/java/chiikawa/client/window/
├── WindowFitTest.java, LeaveConfirmTest.java, ChatFoldTest.java (새)
└── GameSessionChatTest.java (받은 수 세기 추가)
```

## 구현 순서

1. 판단 클래스(WindowFit·LeaveConfirm·ChatFold)와 시험을 먼저 만든다.
2. US2·US3: GameWindow.View로 1280×720 판과 배율을 만들고 알림을 겹침 층으로 옮긴다.
3. US4: ChatPane을 아래 한 줄(최근 글 칸에서 새 글 강조)과 펼치는 목록으로 바꾼다. GameSession에 받은 수를 더한다.
4. US1: 다섯 화면의 나가기 버튼과 창 닫기를 확인 창으로 잇는다. 화면이 바뀌면 확인 창을 닫는다.
5. quickstart의 화면 사진 확인으로 여섯 화면·여러 창 크기를 보고, README와 전체 시험을 마친다.

## Complexity Tracking

규칙 위반과 예외 없음. 배율은 JavaFX 기본 변환(Scale)만 쓰고 새 라이브러리를 넣지 않는다.

# 배경 자료

## meadow-v1.png
- 생성일: 2026-12-01
- 출처: OpenAI 내장 image_gen으로 사용자 요청에 따라 생성한 신규 잔디밭 배경. 외부 사진·캐릭터 원본을 입력하지 않음.
- 용도: 전투 무대 배경 시안. 캐릭터·몬스터·카드·글자는 코드에서 별도로 표시.
- 생성 방식: imagegen 스킬의 기본 내장 도구 모드.
- 프롬프트: Use case: illustration-story. Asset type: landscape background for a cute cooperative card battle desktop game. Create one wide 16:9 pastel storybook meadow battle arena, hand painted soft gouache with clean rounded forms and subtle paper texture. Pale blue sky, distant soft green rolling hills, small rounded trees near far left and right edges, a few tiny daisies near foreground edges. Warm gentle daylight. Composition: horizon at upper 35 percent, bottom 55 percent broad very calm flat pale grassy ground for characters and monster overlays, no obstacles in center or either fighting position. Low contrast so dark HUD labels stay readable. Camera straight-on slight elevated side battle view, not top-down, no strong perspective path. No characters, no monsters, no UI, no cards, no letters, no logos, no watermark. Polished charming game environment, cohesive muted mint green, butter yellow and sky blue palette.

## connect-v1.png
- 2026-12-14 사용자가 직접 제작했다고 설명하고 제공한 접속 화면 배경.
- 원본 그대로 사용. 표시 비율은 유지하고 접속 입력 UI는 코드로 별도 배치.
- 제작 도구·원작 소재 이용 조건의 추가 정보는 사용자 확인이 필요함.

## connect-wide-v2.png
- 2026-12-14 사용자 제공 connect-v1.png를 참조하여 내장 image_gen으로 양옆 풍경 확장 편집. 원본은 보존.
- 사용 프롬프트: Edit target: provided game login background. Outpaint a small additional 6 percent canvas width on EACH left and right side, keeping height identical and preserving the entire original central image, character designs, facial expressions, positions, propellers, colors and texture. Final wide aspect ratio approximately 1.90:1. Extend only blue pastel sky, soft clouds, pale cream middle, green shrubs and grassy flower foreground seamlessly at left and right edges. Preserve large blank cream center for UI. Do not add characters or text or UI. Do not stretch or crop the original artwork. Match colored-pencil watercolor storybook texture exactly.
- 생성 편집 특성상 원본 픽셀의 완전한 동일성을 보장하지 않으며, 캐릭터·구도·색감은 생성 결과 시각 검토.

## 12월 14~15일 배경 묶음

사용자가 제공한 `chiikawa-dec14-15-images.zip`에서 지도, 토벌 수첩, 2~5층 전투 배경 PNG 6개를 가져왔다.

## 팀 투표 장면 (2026-12-17)

OpenAI 이미지 생성 도구로 이번 프로젝트를 위해 그린 수채화풍 배경 13장과 투명 유물 아이콘 2장이다. 배경은 1672×941 JPEG, 아이콘은 PNG로 배포한다. 제목, 효과, 선택지와 투표 상태는 JavaFX에서 표시한다.

- `events/` 안의 파일명은 TeamVoteKind를 소문자로 바꾼 값이다. 숲속 약초 수레, 야영지, 갈림길 매복, 전리품 제단, 맑은 샘, 오래된 제단, 도토리 둥지, 버섯 동굴, 키메라 굴, 수련장, 서고, 수상한 상자, 숲의 장로를 각각 별도 장면으로 제작했다.
- `relic_wooden_shield.png`와 `relic_campfire.png`는 나무 방패와 모닥불을 그린 아이콘이다.

## 카드 공방 및 원정 결과 화면 (2026-12-17)

OpenAI 이미지 생성 도구로 게임에 맞춰 수채화풍 배경 네 장을 만들었다. 카드 그림과 효과, 캐릭터, 통계, 버튼은 JavaFX에서 별도로 표시한다.

- `workshop.jpg`는 마법 카드와 모루가 있는 강화 공방이다.
- `reward_background.png`는 보물 상자와 양피지를 올린 보상 테이블이다.
- `victory.jpg`는 노을이 비치는 축제 마을과 우승 트로피를 담았다.
- `defeat.jpg`는 밤하늘과 등불이 있는 야영지다.

## 일반 전투 보상 배경

PR #101의 숲 그림은 `reward_meadow.png`로 보관해 일반 전투 보상에 표시한다. 기존 `reward_background.png`는 중간보스 보상에 표시한다.

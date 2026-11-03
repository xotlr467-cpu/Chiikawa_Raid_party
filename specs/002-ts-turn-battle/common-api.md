# 전투 공통 정의 사용 안내 (T002~T014)

`feature/jy-battle-common`의 서버·클라이언트 공통 API다. 메시지 형식은
[battle-protocol.md](contracts/battle-protocol.md)를 그대로 따른다.

- `Character.maxHp()`는 캐릭터 최대 HP다.
- `CardKind`는 `displayName()`, `cost()`, `target()`, `effects()`, `description()`을 제공한다.
  `effects()`는 변경 불가능한 목록이며 명세의 적용 순서를 유지한다.
- `CardEffect(kind, amount, hits, onSelf)`는 데이터만 담는다. 실제 효과 적용은 서버가 맡는다.
- `MonsterAction`은 `displayName()`, `description()`만 제공한다.
- `BattleEntries`의 `MonsterEntry`, `BattlePlayerEntry`, `HandCard`, `EffectEntry`는
  각 항목의 `encode()` / 정적 `decode(String)`를 제공한다.
  여러 항목인 플레이어·손패·효과는 각 record의 정적 `encodeList(List)` /
  `decodeList(String)`를 사용한다. 빈 문자열은 빈 목록이다.
- `BattlePlayerEntry`의 마지막 필드는 `String state` (`ALIVE`, `DOWN`, `LEFT`)다.
  `EffectEntry`의 `String kind`는 기록용이므로 `BLOCKED`, `ENERGY`도 쓴다.
  카드 정의의 `EffectKind.GAIN_ENERGY`와 전송 기록의 `ENERGY`를 혼동하지 않는다.
- `Message.play`, `endTurn`, `battleState`, `hand`, `battleLog`, `battleEnd`로 메시지를 만든다.
  `battleState`는 `MonsterEntry`와 `List<BattlePlayerEntry>`를,
  `hand`와 `battleLog`는 해당 record 목록을 받는다. 결과·행동 키는 문자열이다.

이번 단계에는 전투 엔진이 없다. 입장 전 `PLAY`/`END_TURN`은 `NOT_JOINED`,
입장 후에는 `NOT_IN_BATTLE`로 거절하고 연결과 로비를 유지한다.
클라이언트가 서버 발신 전투 메시지를 보내면 `UNKNOWN_COMMAND`로 거절한다.

시험은 `CardKindTest`, `BattleEntriesTest`, `BattleMessageTest`와
`GameServerIntegrationTest`에 있다. 기존 `MessageCodecTest`의 로비 시험도 유지한다.

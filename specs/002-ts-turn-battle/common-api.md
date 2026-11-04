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

## 클라이언트 전투 상태 보관 (T022·T023)

`client`의 `BattleView`는 화면이나 소켓에 의존하지 않는다. `accept(Message)`로
`WELCOME`, `BATTLE_STATE`, `HAND`, `BATTLE_LOG`, `BATTLE_END`를 전달한다.

- `nickname()`, `round()`, `turn()`, `result()`, `monster()`, `players()`, `hand()`로 서버 값을 읽는다.
  첫 상태를 받기 전에는 `round=0`, `turn=""`, `monster=null`, 목록은 비어 있다.
- `timeLeftMs()`는 `System.nanoTime`으로 수신 이후 경과 시간을 빼고 0 아래로 내려가지 않는다.
  시간이 0이어도 차례는 서버가 변경할 때까지 그대로다.
- `isMyTurn()`은 `WELCOME` 닉네임과 서버가 보낸 차례·진행 상태로 판단한다.
- `logs()`는 최근 10개 `BATTLE_LOG` 메시지의 변경 불가능한 복사본이다.
  플레이어·손패 목록도 변경할 수 없다.
- `BATTLE_END`를 받으면 결과를 보관하고 차례 표시·카운트다운을 종료한다.
  마지막 몬스터·플레이어 상태는 보존한다.
- 잘못된 필수 항목이나 목록은 예외로 거절하며 기존 데이터를 일부만 덮어쓰지 않는다.
  요청 전송·카운트다운으로 HP·기력·손패·차례를 예측해서 바꾸지 않는다.

T030에서 이 클래스를 콘솔에 연결했다. `BATTLE_STATE` 수신과 `status` 명령은
보관된 전투 상태를 출력하고, `end`는 서버에 `END_TURN` 요청만 보낸다.
T025의 실제 소켓 시험이 손패의 개별 전송·턴 순서·차례 아닌 요청 20회 거절을 확인한다.

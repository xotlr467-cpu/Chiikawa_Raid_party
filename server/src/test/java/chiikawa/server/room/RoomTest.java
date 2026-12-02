package chiikawa.server.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RoomTest {

    private static final String VERSION = String.valueOf(chiikawa.common.protocol.Protocol.VERSION);

    private Room room;

    @BeforeEach
    void setUp() {
        room = new Room();
    }

    // ---- 도우미 ----

    private RoomResult.Accepted accepted(RoomResult result) {
        return assertInstanceOf(RoomResult.Accepted.class, result);
    }

    private void assertRejected(RoomResult result, RejectCode code, boolean close) {
        RoomResult.Rejected rejected = assertInstanceOf(RoomResult.Rejected.class, result);
        assertEquals(code, rejected.code());
        assertEquals(close, rejected.closeConnection());
    }

    private void join(String... nicknames) {
        for (String nickname : nicknames) {
            accepted(room.join(false, VERSION, nickname));
        }
    }

    private void joinSelectReady(String nickname, Character character) {
        join(nickname);
        accepted(room.select(nickname, character.name()));
        accepted(room.ready(nickname));
    }

    /** 혼자 들어와 준비하고 방장으로 시작한다. */
    private void soloGame(String nickname, Character character) {
        joinSelectReady(nickname, character);
        accepted(room.start(nickname));
    }

    private List<MessageType> types(List<Message> messages) {
        return messages.stream().map(Message::type).toList();
    }

    private PlayerEntry entry(String nickname) {
        return room.players().stream()
                .filter(p -> p.nickname().equals(nickname))
                .findFirst()
                .orElseThrow();
    }

    @Nested
    class 입장과_퇴장_US1 {

        @Test
        void 입장하면_본인에게_WELCOME_모두에게_ROOM_STATE() {
            RoomResult.Accepted result = accepted(room.join(false, VERSION, "태식"));

            assertEquals(List.of(Message.welcome("태식")), result.toRequester());
            assertEquals(List.of(Message.roomState("WAITING", List.of(new PlayerEntry("태식", null, false)))),
                    result.toAll());
        }

        @Test
        void 닉네임은_앞뒤_공백을_지워서_저장한다() {
            RoomResult.Accepted result = accepted(room.join(false, VERSION, "  태식 "));

            assertEquals(List.of(Message.welcome("태식")), result.toRequester());
            assertEquals("태식", room.players().get(0).nickname());
        }

        @Test
        void 들어온_순서대로_목록에_쌓인다() {
            join("태식", "지용", "손님");

            assertEquals(List.of("태식", "지용", "손님"),
                    room.players().stream().map(PlayerEntry::nickname).toList());
        }

        @Test
        void 이미_입장한_연결은_ALREADY_JOINED() {
            join("태식");
            assertRejected(room.join(true, VERSION, "다른이름"), RejectCode.ALREADY_JOINED, false);
        }

        @Test
        void 버전이_다르면_VERSION_MISMATCH_후_연결을_닫는다() {
            assertRejected(room.join(false, "1", "태식"), RejectCode.VERSION_MISMATCH, true);
            assertRejected(room.join(false, null, "태식"), RejectCode.VERSION_MISMATCH, true);
        }

        @Test
        void 닉네임_규칙_위반은_NICKNAME_INVALID_연결_유지() {
            assertRejected(room.join(false, VERSION, ""), RejectCode.NICKNAME_INVALID, false);
            assertRejected(room.join(false, VERSION, "a|b"), RejectCode.NICKNAME_INVALID, false);
            assertRejected(room.join(false, VERSION, null), RejectCode.NICKNAME_INVALID, false);
        }

        @Test
        void 네_번째_입장은_ROOM_FULL_후_연결을_닫는다() {
            join("하나", "둘", "셋");
            assertRejected(room.join(false, VERSION, "넷"), RejectCode.ROOM_FULL, true);
            assertEquals(3, room.players().size());
        }

        @Test
        void 같은_닉네임은_NICKNAME_TAKEN_연결_유지() {
            join("태식");
            assertRejected(room.join(false, VERSION, "태식"), RejectCode.NICKNAME_TAKEN, false);
        }

        @Test
        void 검사_순서_가득_찬_방이면_닉네임_중복보다_ROOM_FULL이_먼저() {
            join("하나", "둘", "셋");
            assertRejected(room.join(false, VERSION, "하나"), RejectCode.ROOM_FULL, true);
        }

        @Test
        void 게임_중_입장은_GAME_IN_PROGRESS_후_연결을_닫는다() {
            soloGame("태식", Character.USAGI);
            assertEquals(RoomPhase.IN_GAME, room.phase());

            assertRejected(room.join(false, VERSION, "지용"), RejectCode.GAME_IN_PROGRESS, true);
        }

        @Test
        void 나가면_목록에서_빠지고_모두에게_ROOM_STATE() {
            join("태식", "지용");

            RoomResult.Accepted result = accepted(room.leave("태식"));

            assertEquals(List.of("지용"), room.players().stream().map(PlayerEntry::nickname).toList());
            assertEquals(List.of(room.snapshot()), result.toAll());
            assertTrue(result.toRequester().isEmpty());
        }

        @Test
        void 나가면_남은_사람_순서를_1부터_다시_매긴다() {
            join("하나", "둘", "셋");
            room.leave("하나");

            assertEquals(1, room.joinOrderOf("둘"));
            assertEquals(2, room.joinOrderOf("셋"));
        }

        @Test
        void 나간_자리에_새로_들어올_수_있다() {
            join("하나", "둘", "셋");
            room.leave("둘");

            accepted(room.join(false, VERSION, "넷"));
            assertEquals(List.of("하나", "셋", "넷"),
                    room.players().stream().map(PlayerEntry::nickname).toList());
        }

        @Test
        void 방에_없는_사람이_나가면_아무_일도_없다() {
            join("태식");
            RoomResult.Accepted result = accepted(room.leave("없는사람"));

            assertTrue(result.toAll().isEmpty());
            assertEquals(1, room.players().size());
        }

        @Test
        void 마지막_사람이_나가면_방이_처음_상태로_돌아간다() {
            soloGame("태식", Character.USAGI);
            assertEquals(RoomPhase.IN_GAME, room.phase());

            room.leave("태식");

            assertEquals(RoomPhase.WAITING, room.phase());
            assertTrue(room.players().isEmpty());
            accepted(room.join(false, VERSION, "지용"));
        }
    }

    @Nested
    class 캐릭터_선택_US2 {

        @Test
        void 캐릭터를_고르면_모두에게_ROOM_STATE() {
            join("태식", "지용");

            RoomResult.Accepted result = accepted(room.select("태식", "CHIIKAWA"));

            assertEquals(Character.CHIIKAWA, entry("태식").character());
            assertEquals(List.of(room.snapshot()), result.toAll());
        }

        @Test
        void 캐릭터_이름은_대소문자를_무시한다() {
            join("태식");
            accepted(room.select("태식", "usagi"));
            assertEquals(Character.USAGI, entry("태식").character());
        }

        @Test
        void 입장_전이면_NOT_JOINED() {
            assertRejected(room.select(null, "USAGI"), RejectCode.NOT_JOINED, false);
        }

        @Test
        void 게임_중이면_GAME_IN_PROGRESS_연결_유지() {
            soloGame("태식", Character.USAGI);
            assertRejected(room.select("태식", "CHIIKAWA"), RejectCode.GAME_IN_PROGRESS, false);
        }

        @Test
        void 없는_캐릭터는_CHARACTER_INVALID() {
            join("태식");
            assertRejected(room.select("태식", "PIKACHU"), RejectCode.CHARACTER_INVALID, false);
            assertRejected(room.select("태식", null), RejectCode.CHARACTER_INVALID, false);
        }

        @Test
        void 준비_완료_상태에서는_ALREADY_READY() {
            join("태식", "지용");
            room.select("태식", "USAGI");
            room.ready("태식");

            assertRejected(room.select("태식", "CHIIKAWA"), RejectCode.ALREADY_READY, false);
        }

        @Test
        void 남이_고른_캐릭터는_CHARACTER_TAKEN() {
            join("태식", "지용");
            room.select("태식", "CHIIKAWA");

            assertRejected(room.select("지용", "CHIIKAWA"), RejectCode.CHARACTER_TAKEN, false);
            accepted(room.select("지용", "HACHIWARE"));
        }

        @Test
        void 다른_캐릭터로_바꾸면_이전_캐릭터를_다른_사람이_고를_수_있다() {
            join("태식", "지용");
            room.select("태식", "CHIIKAWA");
            room.select("태식", "USAGI");

            assertEquals(Character.USAGI, entry("태식").character());
            accepted(room.select("지용", "CHIIKAWA"));
        }

        @Test
        void 같은_캐릭터를_다시_고르면_변화_없이_성공() {
            join("태식");
            room.select("태식", "USAGI");

            RoomResult.Accepted result = accepted(room.select("태식", "USAGI"));

            assertTrue(result.toAll().isEmpty());
            assertEquals(Character.USAGI, entry("태식").character());
        }

        @Test
        void 나간_사람의_캐릭터는_다시_선택_가능하다() {
            join("태식", "지용");
            room.select("태식", "USAGI");
            room.leave("태식");

            accepted(room.select("지용", "USAGI"));
        }
    }

    @Nested
    class 준비와_시작_US3 {

        @Test
        void 캐릭터_없이_준비하면_NO_CHARACTER() {
            join("태식");
            assertRejected(room.ready("태식"), RejectCode.NO_CHARACTER, false);
        }

        @Test
        void 입장_전이면_NOT_JOINED() {
            assertRejected(room.ready(null), RejectCode.NOT_JOINED, false);
            assertRejected(room.unready(null), RejectCode.NOT_JOINED, false);
        }

        @Test
        void 게임_중이면_GAME_IN_PROGRESS() {
            soloGame("태식", Character.USAGI);
            assertRejected(room.ready("태식"), RejectCode.GAME_IN_PROGRESS, false);
            assertRejected(room.unready("태식"), RejectCode.GAME_IN_PROGRESS, false);
        }

        @Test
        void 일부만_준비하면_시작하지_않는다() {
            join("태식", "지용");
            room.select("태식", "USAGI");
            room.select("지용", "CHIIKAWA");

            RoomResult.Accepted result = accepted(room.ready("태식"));

            assertEquals(RoomPhase.WAITING, room.phase());
            assertTrue(entry("태식").ready());
            assertFalse(entry("지용").ready());
            assertEquals(List.of(MessageType.ROOM_STATE), types(result.toAll()));
        }

        @Test
        void 혼자_준비_완료해도_시작하지_않고_방장_START로_시작한다() {
            join("태식");
            room.select("태식", "CHIIKAWA");

            RoomResult.Accepted ready = accepted(room.ready("태식"));
            assertEquals(RoomPhase.WAITING, room.phase());
            assertEquals(List.of(MessageType.ROOM_STATE), types(ready.toAll()));

            RoomResult.Accepted result = accepted(room.start("태식"));

            assertEquals(RoomPhase.IN_GAME, room.phase());
            assertEquals(List.of(MessageType.ROOM_STATE, MessageType.GAME_START), types(result.toAll()));
            assertTrue(result.toRequester().isEmpty());
        }

        @Test
        void 두_명_모두_준비해도_시작하지_않고_방장_START로_시작한다() {
            join("태식", "지용");
            room.select("태식", "USAGI");
            room.select("지용", "CHIIKAWA");
            room.ready("태식");

            RoomResult.Accepted ready = accepted(room.ready("지용"));
            assertEquals(RoomPhase.WAITING, room.phase());
            assertEquals(List.of(MessageType.ROOM_STATE), types(ready.toAll()));

            RoomResult.Accepted result = accepted(room.start("태식"));

            assertEquals(RoomPhase.IN_GAME, room.phase());
            assertEquals(List.of(MessageType.ROOM_STATE, MessageType.GAME_START), types(result.toAll()));
        }

        @Test
        void 세_명_모두_준비하고_방장이_시작하면_GAME_START에_전원_정보가_담긴다() {
            join("하나", "둘", "셋");
            room.select("하나", "CHIIKAWA");
            room.select("둘", "HACHIWARE");
            room.select("셋", "USAGI");
            room.ready("하나");
            room.ready("둘");
            room.ready("셋");
            assertEquals(RoomPhase.WAITING, room.phase());

            RoomResult.Accepted result = accepted(room.start("하나"));

            assertEquals(RoomPhase.IN_GAME, room.phase());
            Message roomState = result.toAll().get(0);
            Message gameStart = result.toAll().get(1);
            assertEquals("IN_GAME", roomState.fields().get(Message.PHASE));
            assertEquals(Message.gameStart(room.players()), gameStart);
            assertEquals("하나:CHIIKAWA:READY,둘:HACHIWARE:READY,셋:USAGI:READY",
                    gameStart.fields().get(Message.PLAYERS));
        }

        @Test
        void 준비를_취소하면_캐릭터를_바꿀_수_있다() {
            join("태식", "지용");
            room.select("태식", "USAGI");
            room.ready("태식");

            accepted(room.unready("태식"));

            assertFalse(entry("태식").ready());
            accepted(room.select("태식", "CHIIKAWA"));
        }

        @Test
        void 같은_상태를_다시_요청하면_변화_없이_성공() {
            join("태식", "지용");
            room.select("태식", "USAGI");
            room.ready("태식");

            assertTrue(accepted(room.ready("태식")).toAll().isEmpty());
            assertTrue(accepted(room.unready("지용")).toAll().isEmpty());
        }

        @Test
        void 준비_안_한_사람이_나가도_자동으로_시작하지_않고_남은_사람으로_방장이_시작한다() {
            join("태식", "지용", "손님");
            room.select("태식", "USAGI");
            room.select("지용", "CHIIKAWA");
            room.ready("태식");
            room.ready("지용");
            assertRejected(room.start("태식"), RejectCode.NOT_ALL_READY, false);

            RoomResult.Accepted result = accepted(room.leave("손님"));

            assertEquals(RoomPhase.WAITING, room.phase());
            assertEquals(List.of(MessageType.ROOM_STATE), types(result.toAll()));
            accepted(room.start("태식"));
            assertEquals(RoomPhase.IN_GAME, room.phase());
        }

        @Test
        void 게임_중에_한_명이_나가면_목록에서만_빠진다() {
            join("태식", "지용");
            room.select("태식", "USAGI");
            room.select("지용", "CHIIKAWA");
            room.ready("태식");
            room.ready("지용");
            accepted(room.start("태식"));

            RoomResult.Accepted result = accepted(room.leave("지용"));

            assertEquals(RoomPhase.IN_GAME, room.phase());
            assertEquals(List.of(MessageType.ROOM_STATE), types(result.toAll()));
        }

        @Test
        void 나가서_방이_비면_시작하지_않는다() {
            join("태식");
            RoomResult.Accepted result = accepted(room.leave("태식"));

            assertEquals(RoomPhase.WAITING, room.phase());
            assertEquals(List.of(MessageType.ROOM_STATE), types(result.toAll()));
        }
    }

    @Nested
    class 방장_시작_012 {

        @Test
        void 방장은_들어온_순서의_첫_사람이고_ROOM_STATE에_담긴다() {
            assertTrue(room.leader().isEmpty());
            join("하나", "둘", "셋");

            assertEquals("하나", room.leader().orElseThrow());
            assertEquals("하나", room.snapshot().fields().get(Message.LEADER));
        }

        @Test
        void 방장이_나가면_다음으로_먼저_들어온_사람이_물려받는다() {
            join("하나", "둘", "셋");

            RoomResult.Accepted result = accepted(room.leave("하나"));

            assertEquals("둘", room.leader().orElseThrow());
            assertEquals("둘", result.toAll().get(0).fields().get(Message.LEADER));
            room.leave("둘");
            assertEquals("셋", room.leader().orElseThrow());
            room.leave("셋");
            assertTrue(room.leader().isEmpty());
            assertEquals("", room.snapshot().fields().get(Message.LEADER));
        }

        @Test
        void 방장이_아닌_사람이_나가면_방장은_그대로다() {
            join("하나", "둘", "셋");
            room.leave("둘");
            accepted(room.join(false, VERSION, "넷"));

            assertEquals("하나", room.leader().orElseThrow());
        }

        @Test
        void 방장이_아니면_모두_준비했어도_NOT_LEADER() {
            joinSelectReady("하나", Character.CHIIKAWA);
            joinSelectReady("둘", Character.USAGI);

            assertRejected(room.start("둘"), RejectCode.NOT_LEADER, false);
            assertEquals(RoomPhase.WAITING, room.phase());
        }

        @Test
        void 입장_전이면_NOT_JOINED() {
            join("하나");
            assertRejected(room.start(null), RejectCode.NOT_JOINED, false);
            assertRejected(room.start("없는사람"), RejectCode.NOT_JOINED, false);
        }

        @Test
        void 준비하지_않은_사람이_있으면_NOT_ALL_READY() {
            joinSelectReady("하나", Character.CHIIKAWA);
            join("둘");
            assertRejected(room.start("하나"), RejectCode.NOT_ALL_READY, false);

            room.select("둘", "USAGI");
            assertRejected(room.start("하나"), RejectCode.NOT_ALL_READY, false);
            assertEquals(RoomPhase.WAITING, room.phase());
        }

        @Test
        void 방장_자신이_준비하지_않았으면_NOT_ALL_READY() {
            join("하나");
            assertRejected(room.start("하나"), RejectCode.NOT_ALL_READY, false);
            room.select("하나", "USAGI");
            assertRejected(room.start("하나"), RejectCode.NOT_ALL_READY, false);
        }

        @Test
        void 준비를_취소하거나_새로_들어오면_다시_NOT_ALL_READY() {
            joinSelectReady("하나", Character.CHIIKAWA);
            joinSelectReady("둘", Character.USAGI);
            room.unready("둘");
            assertRejected(room.start("하나"), RejectCode.NOT_ALL_READY, false);

            room.ready("둘");
            join("셋");
            assertRejected(room.start("하나"), RejectCode.NOT_ALL_READY, false);
        }

        @Test
        void 시작한_뒤_다시_보낸_START는_GAME_IN_PROGRESS() {
            soloGame("하나", Character.CHIIKAWA);

            assertRejected(room.start("하나"), RejectCode.GAME_IN_PROGRESS, false);
            assertEquals(RoomPhase.IN_GAME, room.phase());
        }

        @Test
        void 물려받은_방장이_남은_전원_준비로_시작한다() {
            joinSelectReady("하나", Character.CHIIKAWA);
            joinSelectReady("둘", Character.USAGI);
            joinSelectReady("셋", Character.HACHIWARE);
            room.leave("하나");

            assertRejected(room.start("셋"), RejectCode.NOT_LEADER, false);
            RoomResult.Accepted result = accepted(room.start("둘"));
            assertEquals(List.of(MessageType.ROOM_STATE, MessageType.GAME_START), types(result.toAll()));
            assertEquals("둘:USAGI:READY,셋:HACHIWARE:READY", result.toAll().get(1).fields().get(Message.PLAYERS));
        }

        @Test
        void 로비로_돌아오면_같은_방장이_다시_시작한다() {
            joinSelectReady("하나", Character.CHIIKAWA);
            joinSelectReady("둘", Character.USAGI);
            accepted(room.start("하나"));

            room.returnToLobby();
            assertEquals("하나", room.leader().orElseThrow());
            assertRejected(room.start("하나"), RejectCode.NOT_ALL_READY, false);
            room.ready("하나");
            room.ready("둘");
            assertRejected(room.start("둘"), RejectCode.NOT_LEADER, false);
            accepted(room.start("하나"));
            assertEquals(RoomPhase.IN_GAME, room.phase());
        }
    }
}

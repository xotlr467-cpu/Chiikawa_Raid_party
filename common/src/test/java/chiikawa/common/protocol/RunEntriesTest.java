package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.common.protocol.RunEntries.Vote;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RunEntriesTest {

    @Test
    void 지도_칸은_번호_종류_몬스터로_쓴다() {
        var nodes = List.of(new MapNode("1-1", NodeKind.BATTLE, MonsterKind.GOBLIN),
                new MapNode("2-1", NodeKind.REST, null),
                new MapNode("3-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO));
        String text = "1-1:BATTLE:GOBLIN,2-1:REST:-,3-1:MID_BOSS:DEKATSUYO";
        assertEquals(text, MapNode.encodeList(nodes));
        assertEquals(nodes, MapNode.decodeList(text));
        assertEquals(1, nodes.get(0).floor());
        assertEquals(3, nodes.get(2).floor());
    }

    @Test
    void 길과_투표와_선택지() {
        var edges = List.of(new MapEdge("1-1", "2-1"), new MapEdge("1-2", "2-2"));
        assertEquals("1-1:2-1,1-2:2-2", MapEdge.encodeList(edges));
        assertEquals(edges, MapEdge.decodeList("1-1:2-1,1-2:2-2"));

        var votes = List.of(new Vote("태식", "2-1"), new Vote("지용", "2-2"));
        assertEquals("태식:2-1,지용:2-2", Vote.encodeList(votes));
        assertEquals(votes, Vote.decodeList("태식:2-1,지용:2-2"));

        var options = List.of(new ChoiceOption("r1", CardRef.of(CardKind.KONG)),
                new ChoiceOption("c7", new CardRef(CardKind.GUARD, true)));
        assertEquals("r1:KONG,c7:GUARD+", ChoiceOption.encodeList(options));
        assertEquals(options, ChoiceOption.decodeList("r1:KONG,c7:GUARD+"));
    }

    @Test
    void 번호_목록() {
        assertEquals("1-2,2-1", RunEntries.encodeIds(List.of("1-2", "2-1")));
        assertEquals(List.of("1-2", "2-1"), RunEntries.decodeIds("1-2,2-1"));
        assertEquals(List.of("태식", "지용"), RunEntries.decodeIds("태식,지용"));
    }

    @Test
    void 빈_목록은_빈_값이다() {
        assertEquals("", MapNode.encodeList(List.of()));
        assertEquals(List.of(), Vote.decodeList(""));
        assertEquals(List.of(), ChoiceOption.decodeList(""));
        assertEquals("", RunEntries.encodeIds(List.of()));
        assertEquals(List.of(), RunEntries.decodeIds(""));
    }

    @Test
    void 일반_전투와_보스_칸에는_몬스터가_있고_휴식_강화에는_없다() {
        assertThrows(IllegalArgumentException.class, () -> new MapNode("1-1", NodeKind.BATTLE, null));
        assertThrows(IllegalArgumentException.class, () -> new MapNode("5-1", NodeKind.FINAL_BOSS, null));
        assertThrows(IllegalArgumentException.class, () -> new MapNode("2-1", NodeKind.REST, MonsterKind.GOBLIN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1-1:BATTLE", "1-1:BATTLE:GOBLIN:X", "1-1:NOPE:GOBLIN", "1-1:BATTLE:NOPE", "x:BATTLE:GOBLIN",
            "0-1:BATTLE:GOBLIN", "1-1:REST:GOBLIN", "1-1::GOBLIN", "1-1:BATTLE:GOBLIN,"})
    void 칸_형식이_틀리면_거절한다(String text) {
        assertThrows(IllegalArgumentException.class, () -> MapNode.decodeList(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1-1", "1-1:2-1:3-1", "1-1:", "START:1-1"})
    void 길_형식이_틀리면_거절한다(String text) {
        assertThrows(IllegalArgumentException.class, () -> MapEdge.decodeList(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"r1", "r1:KONG+++", "r1:", ":KONG"})
    void 선택지_형식이_틀리면_거절한다(String text) {
        assertThrows(IllegalArgumentException.class, () -> ChoiceOption.decodeList(text));
    }
}

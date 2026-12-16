package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class ProtocolTest {

    @ParameterizedTest
    @ValueSource(strings = {"태식", "ts_01", "abcdefghijkl", "지용", "A1_가"})
    void 규칙에_맞는_닉네임은_허용한다(String nickname) {
        assertEquals(Optional.of(nickname), Protocol.normalizeNickname(nickname));
    }

    @Test
    void 앞뒤_공백은_지운_뒤_검사한다() {
        assertEquals(Optional.of("태식"), Protocol.normalizeNickname("  태식  "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "abcdefghijklm", "a|b", "a=b", "a,b", "a:b", "a\nb", "a b", "태식!"})
    void 규칙에_어긋난_닉네임은_거절한다(String nickname) {
        assertTrue(Protocol.normalizeNickname(nickname).isEmpty());
    }

    @Test
    void null_닉네임은_거절한다() {
        assertTrue(Protocol.normalizeNickname(null).isEmpty());
    }

    @Test
    void 열두_자까지_허용한다() {
        assertTrue(Protocol.normalizeNickname("가".repeat(12)).isPresent());
        assertTrue(Protocol.normalizeNickname("가".repeat(13)).isEmpty());
    }

    @Test
    void 버전은_2이다() {
        assertEquals(10, Protocol.VERSION);
    }

    @Test
    void 지도_규약의_거절_코드와_문구() {
        assertEquals("지금은 길을 고를 때가 아닙니다", RejectCode.NOT_VOTING.defaultMessage());
        assertEquals("갈 수 없는 칸입니다", RejectCode.NODE_INVALID.defaultMessage());
        assertEquals("지금은 고를 것이 없습니다", RejectCode.NOT_CHOOSING.defaultMessage());
        assertEquals("이미 골랐습니다", RejectCode.ALREADY_CHOSEN.defaultMessage());
        assertEquals("고를 수 없는 항목입니다", RejectCode.OPTION_INVALID.defaultMessage());
    }
}

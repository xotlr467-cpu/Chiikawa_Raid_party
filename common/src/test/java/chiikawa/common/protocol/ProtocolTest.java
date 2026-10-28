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
}

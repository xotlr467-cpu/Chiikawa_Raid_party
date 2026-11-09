package chiikawa.server.battle;

import chiikawa.common.model.Character;
import java.util.List;
import java.util.Objects;

/**
 * 전투 한 번의 시작값이자 끝난 뒤의 결과 (004 research 2번).
 * 보호막·강화·기력은 전투마다 0에서 시작하므로 담지 않는다.
 *
 * @param connected 끊긴 사람은 LEFT로 시작해 차례를 받지 않는다
 */
public record Seat(String nickname, Character character, int hp, int maxHp, List<Card> deck, boolean connected) {

    public Seat {
        Objects.requireNonNull(nickname, "nickname");
        Objects.requireNonNull(character, "character");
        if (maxHp <= 0 || hp < 0 || hp > maxHp) {
            throw new IllegalArgumentException("HP가 올바르지 않습니다: " + hp + "/" + maxHp);
        }
        deck = List.copyOf(deck);
    }

    /** 쓰러지지도 끊기지도 않았는지. */
    public boolean canFight() {
        return connected && hp > 0;
    }
}

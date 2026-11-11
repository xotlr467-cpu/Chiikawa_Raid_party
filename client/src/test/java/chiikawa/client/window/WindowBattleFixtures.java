package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import java.util.List;

final class WindowBattleFixtures {
    static final MonsterEntry MONSTER = new MonsterEntry("큰괴물", 80, 80, 0, 0, MonsterAction.PUNCH);
    private WindowBattleFixtures() {}

    static BattlePlayerEntry player(String name, int hp, int shield, int energy, String state) {
        return new BattlePlayerEntry(name, Character.CHIIKAWA, hp, 40, shield, 0, energy, 5, 5, 0, state);
    }
    static BattleView view(String nickname, String turn, String result, List<BattlePlayerEntry> players, List<HandCard> hand) {
        BattleView view = new BattleView();
        if (nickname != null) { view.accept(Message.welcome(nickname)); }
        view.accept(Message.battleState(1, turn, 60000, result, MONSTER, players));
        view.accept(Message.hand(hand));
        return view;
    }
}

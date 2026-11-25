package chiikawa.client;

import chiikawa.common.protocol.ResultStats;
import java.util.ArrayList;
import java.util.List;

/** 수신한 통계의 표시만 담당한다. 수치·1등을 계산하지 않는다. */
public final class ResultStatsText {
    public static final List<String> HEADERS = List.of("참가자", "피해", "준 보호막", "막음", "회복", "카드", "쓰러짐");
    private ResultStatsText() { }
    public static List<String> cells(ResultStats.Row row) {
        return List.of(row.nickname() + (row.left() ? " (나감)" : ""), String.valueOf(row.damage()),
                String.valueOf(row.shield()), String.valueOf(row.blocked()), String.valueOf(row.healing()),
                String.valueOf(row.cards()), String.valueOf(row.downs()));
    }
    public static List<String> awards(ResultStats stats) {
        var result = new ArrayList<String>();
        award(result, stats, stats.damageLeader(), "가장 많은 피해");
        award(result, stats, stats.shieldLeader(), "가장 잘 지킴");
        award(result, stats, stats.healLeader(), "가장 많이 회복");
        return List.copyOf(result);
    }
    private static void award(List<String> result, ResultStats stats, int seat, String title) {
        if (seat > 0) result.add(title + ": " + stats.players().get(seat - 1).nickname());
    }
    public static List<String> lines(ResultStats stats) {
        var lines = new ArrayList<String>();
        lines.add("이번 판 통계"); lines.add(String.join(" | ", HEADERS));
        stats.players().forEach(row -> lines.add(String.join(" | ", cells(row))));
        lines.addAll(awards(stats));
        return List.copyOf(lines);
    }
}

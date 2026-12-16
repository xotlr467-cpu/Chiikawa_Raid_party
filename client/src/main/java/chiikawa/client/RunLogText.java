package chiikawa.client;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RunEntries.MapNode;

/**
 * 판 기록(RUN_LOG)과 지도 칸을 콘솔과 창에서 함께 쓰는 한국어로 바꾼다.
 * 게임 상태나 JavaFX에 의존하지 않는다.
 */
public final class RunLogText {
    private RunLogText() {}

    public static String format(Message message) {
        if (message.type() != MessageType.RUN_LOG) {
            throw new IllegalArgumentException("판 기록 메시지가 아닙니다");
        }
        String target = message.field(Message.TARGET).orElseThrow();
        String value = message.field(Message.VALUE).orElseThrow();
        return switch (message.field(Message.EVENT).orElseThrow()) {
            case "MOVE" -> target + " " + NodeKind.valueOf(value).displayName() + " 칸으로 갑니다";
            case "CHEST_RELIC" -> "보물상자 · " + TeamOffer.valueOf(value).title() + " 획득";
            case "HEAL" -> target + " HP " + value + " 회복";
            case "REVIVE" -> target + " HP " + value + "으로 다시 일어남";
            case "GAIN" -> target + " 카드 얻음: " + CardRef.parse(value).displayName();
            case "UPGRADE" -> target + " 카드 강화: " + CardRef.parse(value).displayName();
            case "SKIP" -> target + " 건너뜀";
            case "EVENT_RESULT" -> "팀 투표 · " + TeamOffer.valueOf(value).title() + " 선택";
            case "HP_COST" -> target + " HP " + value + " 지불";
            case "REMOVE" -> target + " 카드 제거: " + CardRef.parse(value).displayName();
            case "GOLD" -> target + " " + value + "골드 받음";
            case "SHOP_SERVICE" -> {
                String[] fields = value.split(":", 2);
                if (fields.length != 2) throw new IllegalArgumentException("상점 기록에 가격이 없습니다");
                String service = switch (fields[0]) {
                    case "REFRESH" -> "상품 새로고침";
                    case "HEAL" -> "HP 회복";
                    case "REMOVE" -> "카드 제거";
                    default -> TeamOffer.valueOf(fields[0]).title() + " 구매";
                };
                yield target + " " + service + " (" + fields[1] + "골드)";
            }
            case "BUY" -> buy(target, value);
            default -> target + " " + value;
        };
    }

    /** 014: 값은 {@code 카드키:가격}. */
    private static String buy(String target, String value) {
        int colon = value.lastIndexOf(':');
        if (colon < 0) return target + " 상점에서 카드 구매: " + CardRef.parse(value).displayName();
        return target + " 상점에서 카드 구매: " + CardRef.parse(value.substring(0, colon)).displayName()
                + " (" + value.substring(colon + 1) + "골드)";
    }

    /** 칸 이름. 싸우는 칸은 몬스터 이름을 붙인다 (예: "일반 전투(고블린)"). */
    public static String node(MapNode node) {
        MonsterKind monster = node.monster();
        return node.kind().displayName() + (monster == null ? "" : "(" + monster.displayName() + ")");
    }
}

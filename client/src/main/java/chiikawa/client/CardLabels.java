package chiikawa.client;

import java.util.regex.Pattern;

/**
 * 화면에 보일 카드 번호. 규약의 내부 id(c7, r2)는 그대로 두고 사람이 읽는 말만 만든다.
 * c7 → "7번", r2 → "선택 2번". 모르는 형식은 그대로 돌려준다.
 */
public final class CardLabels {
    private static final Pattern ID = Pattern.compile("([a-z])(\\d+)");

    private CardLabels() {}

    public static String number(String id) {
        if (id == null) return "";
        var match = ID.matcher(id);
        if (!match.matches()) return id;
        String number = withoutLeadingZeros(match.group(2));
        return switch (match.group(1)) {
            case "c" -> number + "번";
            case "r" -> "선택 " + number + "번";
            default -> id;
        };
    }

    /** 숫자로 바꾸지 않고 문자열로 앞자리 0만 뗀다. 아무리 긴 번호도 넘침 없이 그대로 읽힌다. "007" → "7", "000" → "0". */
    private static String withoutLeadingZeros(String digits) {
        int start = 0;
        while (start < digits.length() - 1 && digits.charAt(start) == '0') start++;
        return digits.substring(start);
    }
}

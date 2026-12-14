package chiikawa.client.window;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import javafx.scene.text.Font;

/** Bundled UI fonts: load once before CSS, independently of fonts installed on the PC. */
final class GameFonts {
    enum Role {
        TITLE(30), BODY(16), BUTTON(16), CAPTION(14);
        final double size;
        Role(double size) { this.size = size; }
    }
    private static final Map<Role, Font> FONTS = new EnumMap<>(Role.class);
    private static Font bundled;

    private GameFonts() {}

    static synchronized void load() {
        if (bundled != null) return;
        try (var input = GameFonts.class.getResourceAsStream("/fonts/BMJUA_ttf.ttf")) {
            if (input == null) throw new IllegalStateException("Missing bundled Jua font");
            bundled = Font.loadFont(input, Role.BODY.size);
            if (bundled == null) throw new IllegalStateException("Cannot load bundled Jua font");
            for (var role : Role.values()) FONTS.put(role, Font.font(bundled.getFamily(),
                    javafx.scene.text.FontWeight.NORMAL, role.size));
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read bundled Jua font", exception);
        }
    }

    static Font font(Role role) { load(); return FONTS.get(role); }
    static String family() { load(); return bundled.getFamily(); }
}

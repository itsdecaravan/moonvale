package gg.moonvale.cosmetics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** The in-game menu's settings, saved in .minecraft/config/moonvale.json (in Moonvale's game folder). */
public final class MoonvaleSettings {
    private static final Logger LOG = LoggerFactory.getLogger("Moonvale");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static MoonvaleSettings instance;

    /** Preset outline colours: name and RGB. Index 0 is the default; index COLORS.length means the custom colour. */
    public static final String[] COLOR_NAMES = {"Moonlight", "Lantern", "Moss", "Sky", "Rose", "Violet", "Black"};
    public static final int[] COLORS = {0xF0F7EE, 0xF2BD3A, 0x72B46A, 0x6FB7E8, 0xE87A9A, 0xA98BE8, 0x000000};
    public static final int CUSTOM = COLORS.length;

    // Block outline (off by default: the game looks like vanilla until you turn it on)
    public boolean outlineOn = false;
    public int outlineColor = 0;
    /** RGB used when outlineColor == CUSTOM */
    public int customColor = 0x55FFFF;
    /** line thickness in pixels (at 1080p), 1 to 8 */
    public int outlinePx = 3;
    /** 0 to 100 */
    public int outlineGlow = 30;
    /** tint the whole block, not just its edges */
    public boolean outlineFill = false;
    /** 0 to 100 */
    public int fillOpacity = 20;

    /** One HUD piece: shown or not, where (fraction of the screen, top-left corner) and how big. */
    public static final class HudPos {
        public boolean on = false;
        public float x, y;
        public float scale = 1f;
        public boolean background = true;
    }

    /** HUD pieces by id (see hud/Huds) */
    public java.util.Map<String, HudPos> huds = new java.util.LinkedHashMap<>();

    public static MoonvaleSettings get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("moonvale.json");
    }

    private static MoonvaleSettings load() {
        MoonvaleSettings s = null;
        try {
            Path f = file();
            if (Files.isRegularFile(f)) s = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), MoonvaleSettings.class);
        } catch (Exception e) {
            LOG.warn("Couldn't read moonvale.json, using defaults: {}", e.toString());
        }
        if (s == null) s = new MoonvaleSettings();
        s.clamp();
        return s;
    }

    /** Keep hand-edited values in range. */
    private void clamp() {
        if (outlineColor < 0 || outlineColor > CUSTOM) outlineColor = 0;
        customColor &= 0xFFFFFF;
        if (outlinePx < 1 || outlinePx > 8) outlinePx = 3;
        outlineGlow = Math.max(0, Math.min(100, outlineGlow));
        fillOpacity = Math.max(0, Math.min(100, fillOpacity));
        if (huds == null) huds = new java.util.LinkedHashMap<>();
        huds.values().removeIf(java.util.Objects::isNull);
        for (HudPos p : huds.values()) {
            if (!(p.scale >= 0.5f && p.scale <= 2f)) p.scale = 1f;
            if (!(p.x >= 0 && p.x <= 1)) p.x = 0;
            if (!(p.y >= 0 && p.y <= 1)) p.y = 0;
        }
    }

    public void save() {
        clamp();
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOG.warn("Couldn't save moonvale.json: {}", e.toString());
        }
    }

    public int outlineRgb() {
        return outlineColor == CUSTOM ? customColor : COLORS[outlineColor];
    }

    public String outlineColorName() {
        return outlineColor == CUSTOM ? String.format("#%06X", customColor) : COLOR_NAMES[outlineColor];
    }
}

package gg.moonvale.cosmetics.hud;

import gg.moonvale.cosmetics.MoonvaleSettings;
import gg.moonvale.cosmetics.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** All HUD pieces, where they are on screen, and drawing them in game. */
public final class Huds {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DIRECTIONS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    public static final List<HudElement> ALL = List.of(
            new TextHud("fps", "FPS", 0.01f, 0.02f, "FPS", () -> String.valueOf(mc().getFps())),
            new TextHud("cps", "CPS", 0.01f, 0.10f, "CPS", () -> CpsTracker.left() + " | " + CpsTracker.right()),
            new TextHud("coords", "Coordinates", 0.01f, 0.18f, "XYZ", () -> {
                Player p = mc().player;
                return p == null ? "0, 64, 0" : p.getBlockX() + ", " + p.getBlockY() + ", " + p.getBlockZ();
            }),
            new TextHud("direction", "Direction", 0.01f, 0.26f, "Facing", () -> {
                Player p = mc().player;
                float yaw = p == null ? 180 : ((p.getYRot() % 360) + 360) % 360;
                return DIRECTIONS[Math.round(yaw / 45f) % 8] + " " + Math.round(yaw) + "°";
            }),
            new TextHud("clock", "Clock", 0.90f, 0.02f, "", () -> LocalTime.now().format(CLOCK)),
            new TextHud("ping", "Ping", 0.90f, 0.10f, "Ping", () -> {
                Minecraft mc = mc();
                if (mc.getConnection() == null || mc.player == null || mc.isLocalServer()) return "0 ms";
                PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                return (info == null ? 0 : info.getLatency()) + " ms";
            }),
            new TextHud("memory", "Memory", 0.80f, 0.18f, "RAM", () -> {
                Runtime r = Runtime.getRuntime();
                long used = (r.totalMemory() - r.freeMemory()) >> 20;
                return used + " / " + (r.maxMemory() >> 20) + " MB";
            }),
            new KeystrokesHud());

    private Huds() {}

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    public static MoonvaleSettings.HudPos pos(HudElement e) {
        MoonvaleSettings.HudPos p = MoonvaleSettings.get().huds.get(e.id);
        if (p == null) {
            p = new MoonvaleSettings.HudPos();
            p.x = e.defaultX;
            p.y = e.defaultY;
            MoonvaleSettings.get().huds.put(e.id, p);
        }
        return p;
    }

    /** {x, y, w, h} on screen, kept fully inside the window. */
    public static int[] rect(HudElement e, Font f, int screenW, int screenH) {
        MoonvaleSettings.HudPos p = pos(e);
        int w = Math.round(e.width(f) * p.scale), h = Math.round(e.height(f) * p.scale);
        int x = Math.max(0, Math.min(screenW - w, Math.round(p.x * screenW)));
        int y = Math.max(0, Math.min(screenH - h, Math.round(p.y * screenH)));
        return new int[] {x, y, w, h};
    }

    /** Find a free spot for a piece that was just switched on: its own place, or further down. */
    public static void place(HudElement e, Font f, int screenW, int screenH) {
        MoonvaleSettings.HudPos p = pos(e);
        int[] r = rect(e, f, screenW, screenH);
        int x = Math.max(4, Math.min(screenW - r[2] - 4, r[0]));
        for (int y = Math.max(4, r[1]); y + r[3] + 4 <= screenH; y += 2) {
            boolean free = true;
            for (HudElement o : ALL) {
                if (o == e || !pos(o).on) continue;
                int[] q = rect(o, f, screenW, screenH);
                if (x < q[0] + q[2] + 4 && q[0] < x + r[2] + 4 && y < q[1] + q[3] + 4 && q[1] < y + r[3] + 4) free = false;
            }
            if (free) {
                p.x = (float) x / screenW;
                p.y = (float) y / screenH;
                return;
            }
        }
    }

    public static void draw(GuiGraphics g, HudElement e, Font f, int x, int y, float scale, boolean background) {
        Ui.zoomed(g, x, y, scale, () -> e.draw(g, f, background));
    }

    /** Called after the game draws its own HUD. */
    public static void renderAll(GuiGraphics g) {
        Minecraft mc = mc();
        Font f = mc.font;
        int sw = g.guiWidth(), sh = g.guiHeight();
        for (HudElement e : ALL) {
            MoonvaleSettings.HudPos p = pos(e);
            if (!p.on) continue;
            int[] r = rect(e, f, sw, sh);
            draw(g, e, f, r[0], r[1], p.scale, p.background);
        }
    }
}

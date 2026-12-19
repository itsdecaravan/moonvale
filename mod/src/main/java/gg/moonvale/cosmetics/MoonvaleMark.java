package gg.moonvale.cosmetics;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The little moon shown before the names of players who use Moonvale. */
public final class MoonvaleMark {
    private static final int LANTERN = 0xE0A34A;

    private MoonvaleMark() {}

    public static Component withMark(Component name) {
        MutableComponent mark = Component.literal("☽ ").withStyle(s -> s.withColor(LANTERN).withBold(false).withItalic(false));
        // start from an empty, unstyled text so the name keeps its own colour
        return Component.empty().append(mark).append(name);
    }
}

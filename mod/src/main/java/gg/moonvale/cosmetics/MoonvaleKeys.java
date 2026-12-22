package gg.moonvale.cosmetics;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/**
 * The key that opens the Moonvale menu (Right Shift by default, changeable in Controls).
 * Added to the game's key list by OptionsMixin, because the mod doesn't use Fabric API.
 */
public final class MoonvaleKeys {
    public static final KeyMapping MENU =
            new KeyMapping("Open Moonvale menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC);

    private MoonvaleKeys() {}
}

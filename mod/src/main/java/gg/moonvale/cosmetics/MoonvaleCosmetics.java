package gg.moonvale.cosmetics;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MoonvaleCosmetics implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("Moonvale Cosmetics");
    private static CosmeticStore store;
    /** Developer aid (MOONVALE_DEV_SHOWCASE=1): third-person turntable, own name tag shown. */
    public static final boolean SHOWCASE = "1".equals(System.getenv("MOONVALE_DEV_SHOWCASE"));

    /** null when the launcher gave no (valid) server address: then the mod does nothing. */
    public static CosmeticStore store() { return store; }

    @Override
    public void onInitializeClient() {
        String server = System.getProperty("moonvale.server", "").trim();
        if (server.endsWith("/")) server = server.substring(0, server.length() - 1);
        boolean local = server.startsWith("http://127.0.0.1:") || server.startsWith("http://localhost:");
        if (!(server.startsWith("https://") || local) || !server.matches("[A-Za-z0-9:/._-]{8,200}")) {
            LOG.info("No Moonvale server set; cosmetics are off.");
            return;
        }
        store = new CosmeticStore(server);
        LOG.info("Cosmetics on.");
    }
}

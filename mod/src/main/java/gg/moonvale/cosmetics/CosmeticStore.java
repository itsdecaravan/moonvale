package gg.moonvale.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Asks the Moonvale server what each nearby player is wearing, then downloads those cosmetics.
 * All network work happens on one background thread; textures are uploaded on the render thread.
 * Only player UUIDs are sent (the same ones every server you join can already see).
 */
public final class CosmeticStore {
    /** What one player wears; null = nothing of that kind. */
    public record Worn(Cosmetic cape, Cosmetic hat, Cosmetic wings, boolean member) {
        static final Worn NONE = new Worn(null, null, null, false);
        static final Worn MEMBER = new Worn(null, null, null, true);
    }

    private record Entry(long fetchedAt, Map<String, String> keys, boolean member) {}

    private static final long REFRESH_MS = 2 * 60_000;
    private static final int MAX_JSON = 512 * 1024;
    private static final int MAX_PNG = 2 * 1024 * 1024;
    private static final Pattern TEXTURE_PATH = Pattern.compile("^/media/cosmetics/c\\d{1,9}-[0-9a-f]{8}\\.png$");
    private static final Pattern VERSION = Pattern.compile("^[0-9a-f]{8}$");

    private final String server;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Moonvale cosmetics");
        t.setDaemon(true);
        return t;
    });

    private final Map<UUID, Entry> players = new ConcurrentHashMap<>();
    private final Set<UUID> wanted = ConcurrentHashMap.newKeySet();
    /** "id-version" → loaded cosmetic (or still loading / failed). */
    private final Map<String, Cosmetic> cosmetics = new ConcurrentHashMap<>();
    private final Set<String> loading = ConcurrentHashMap.newKeySet();
    /** "id-version" → when loading it last failed, so a broken cosmetic isn't re-downloaded every frame. */
    private final Map<String, Long> failedAt = new ConcurrentHashMap<>();
    /** cosmetic id → the version whose texture is registered (render thread only). */
    private final Map<Integer, String> shownVersion = new java.util.HashMap<>();
    private static final long RETRY_MS = 60_000;

    public CosmeticStore(String server) {
        this.server = server;
        worker.scheduleWithFixedDelay(this::fetchPlayers, 1, 2, TimeUnit.SECONDS);
    }

    /** Called while rendering: never blocks, may return NONE until the data arrives. */
    public Worn worn(UUID uuid) {
        Entry e = players.get(uuid);
        if (e == null || System.currentTimeMillis() - e.fetchedAt > REFRESH_MS) {
            if (wanted.size() < 500) wanted.add(uuid);
            if (e == null) return Worn.NONE;
        }
        if (!e.member) return Worn.NONE;
        if (e.keys.isEmpty()) return Worn.MEMBER;
        return new Worn(get(e.keys.get("cape")), get(e.keys.get("hat")), get(e.keys.get("wings")), true);
    }

    private Cosmetic get(String key) {
        if (key == null) return null;
        Cosmetic c = cosmetics.get(key);
        if (c == null) {
            Long failed = failedAt.get(key);
            if ((failed == null || System.currentTimeMillis() - failed > RETRY_MS) && loading.add(key)) {
                worker.execute(() -> load(key));
            }
        }
        return c != null && c.ready() ? c : null;
    }

    private void fetchPlayers() {
        try {
            if (wanted.isEmpty()) return;
            List<UUID> batch = new ArrayList<>();
            for (UUID u : wanted) {
                batch.add(u);
                if (batch.size() == 100) break;
            }
            batch.forEach(wanted::remove);
            StringBuilder q = new StringBuilder();
            for (UUID u : batch) q.append(q.isEmpty() ? "" : ",").append(u);
            JsonObject all = getJson("/api/players?uuids=" + q).getAsJsonObject();
            long now = System.currentTimeMillis();
            for (UUID u : batch) {
                JsonElement mine = all.get(u.toString());
                Map<String, String> keys = new ConcurrentHashMap<>();
                if (mine != null && mine.isJsonObject()) {
                    for (String kind : new String[] {"cape", "hat", "wings"}) {
                        try { // one odd item shouldn't hide everyone else's cosmetics
                            JsonElement item = mine.getAsJsonObject().get(kind);
                            if (item == null || !item.isJsonObject()) continue;
                            int id = item.getAsJsonObject().get("id").getAsInt();
                            String version = item.getAsJsonObject().get("version").getAsString();
                            if (id > 0 && VERSION.matcher(version).matches()) keys.put(kind, id + "-" + version);
                        } catch (RuntimeException ignored) {
                            // skip this item
                        }
                    }
                }
                players.put(u, new Entry(now, keys, mine != null && mine.isJsonObject()));
            }
        } catch (Exception e) {
            // Server unreachable: try again later; the game just shows no cosmetics.
        }
    }

    private void load(String key) {
        try {
            int id = Integer.parseInt(key.substring(0, key.indexOf('-')));
            JsonObject json = getJson("/api/cosmetic/" + id).getAsJsonObject();
            String kind = json.get("kind").getAsString();
            String version = json.get("version").getAsString();
            String texturePath = json.get("texture").getAsString();
            if (!key.equals(id + "-" + version) || !TEXTURE_PATH.matcher(texturePath).matches()) {
                fail(key); // e.g. the art was replaced: the new version arrives with the next player refresh
                return;
            }
            List<CosmeticModel.Quad> quads = "cape".equals(kind) ? List.of() : CosmeticModel.parse(json.getAsJsonObject("model"));
            byte[] png = getBytes(texturePath, MAX_PNG);
            NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
            if (image.getWidth() > 1024 || image.getHeight() > 1024) {
                image.close();
                fail(key);
                return;
            }
            Identifier tex = Identifier.fromNamespaceAndPath("moonvale", "cosmetic/c" + id + "-" + version);
            Cosmetic c = new Cosmetic(kind, tex, quads);
            cosmetics.put(key, c);
            Minecraft.getInstance().execute(() -> {
                var textures = Minecraft.getInstance().getTextureManager();
                textures.register(tex, new DynamicTexture(() -> "Moonvale cosmetic " + key, image));
                c.markReady();
                failedAt.remove(key);
                String old = shownVersion.put(id, version);
                if (old != null && !old.equals(version)) { // the art was replaced: free the old texture
                    Cosmetic gone = cosmetics.remove(id + "-" + old);
                    loading.remove(id + "-" + old);
                    if (gone != null) textures.release(gone.texture);
                }
                org.slf4j.LoggerFactory.getLogger("Moonvale Cosmetics").info("Loaded {} {}", kind, key);
            });
        } catch (Exception e) {
            fail(key);
        }
    }

    /** Try again in a minute, not on the next frame. */
    private void fail(String key) {
        failedAt.put(key, System.currentTimeMillis());
        loading.remove(key);
    }

    private JsonElement getJson(String path) throws IOException, InterruptedException {
        return JsonParser.parseString(new String(getBytes(path, MAX_JSON), StandardCharsets.UTF_8));
    }

    private byte[] getBytes(String path, int limit) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(server + path))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "Moonvale-Cosmetics")
                .GET()
                .build();
        HttpResponse<InputStream> resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = resp.body()) {
            if (resp.statusCode() != 200) throw new IOException("HTTP " + resp.statusCode());
            byte[] data = in.readNBytes(limit + 1);
            if (data.length > limit) throw new IOException("response too large");
            return data;
        }
    }
}

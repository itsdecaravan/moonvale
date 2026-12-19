package gg.moonvale.cosmetics;

import net.minecraft.util.Mth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How far each player's wings are folded, eased smoothly between poses:
 *   standing  - folded against the back, slow breathing
 *   walking   - a little more open, gentle beat
 *   sneaking  - tucked in tight
 *   in the air / swimming - spread wide, big flaps with the tips lagging behind
 */
final class WingMotion {
    /** fold: 0 = fully spread, 1 = folded back. bend: extra curl of the tips (radians). */
    record Pose(float fold, float bend) {}

    private static final class Eased {
        float fold = 0.8f, beat = 0f, wide = 0f;
        long lastNanos = System.nanoTime();
    }

    private static final Map<UUID, Eased> EASED = new ConcurrentHashMap<>();
    private static long lastCleanup;

    private WingMotion() {}

    static Pose pose(UUID id, float age, boolean crouching, boolean airborne, float walk) {
        Eased e = EASED.computeIfAbsent(id, k -> new Eased());
        long now = System.nanoTime();
        float dt = Math.min((now - e.lastNanos) / 1e9f, 0.25f);
        e.lastNanos = now;
        if (now - lastCleanup > 60_000_000_000L) { // forget players we haven't drawn in a minute
            lastCleanup = now;
            EASED.entrySet().removeIf(en -> now - en.getValue().lastNanos > 60_000_000_000L);
        }

        float targetFold = crouching ? 0.95f : airborne ? 0.15f : 0.78f - Math.min(walk, 1f) * 0.12f;
        float targetBeat = airborne ? 1f : 0.12f + Math.min(walk, 1f) * 0.18f;
        float targetWide = airborne ? 1f : 0f;
        float k = 1f - (float) Math.exp(-dt * 5f); // ~0.2 s to settle
        e.fold += (targetFold - e.fold) * k;
        e.beat += (targetBeat - e.beat) * k;
        e.wide += (targetWide - e.wide) * k;

        float speed = 0.09f + e.wide * 0.33f;           // radians per tick
        float wave = Mth.sin(age * speed);
        float lag = Mth.sin(age * speed - 0.9f);        // tips follow the root a moment later
        float fold = Mth.clamp(e.fold + wave * 0.12f * e.beat, 0f, 1f);
        float bend = (0.10f + 0.35f * e.wide * lag) * (0.4f + e.beat * 0.6f);
        return new Pose(fold, bend);
    }
}

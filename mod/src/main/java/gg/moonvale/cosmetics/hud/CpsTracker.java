package gg.moonvale.cosmetics.hud;

import java.util.ArrayDeque;

/** Counts mouse clicks in the last second, for the CPS and Keystrokes HUDs. */
public final class CpsTracker {
    private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
    private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();

    private CpsTracker() {}

    /** button: 0 = left, 1 = right */
    public static synchronized void click(int button) {
        ArrayDeque<Long> clicks = button == 0 ? LEFT : button == 1 ? RIGHT : null;
        if (clicks == null) return;
        clicks.add(System.currentTimeMillis());
        count(clicks); // drops old clicks, also when no HUD is asking for the number
    }

    public static synchronized int left() {
        return count(LEFT);
    }

    public static synchronized int right() {
        return count(RIGHT);
    }

    private static int count(ArrayDeque<Long> clicks) {
        long cutoff = System.currentTimeMillis() - 1000;
        while (!clicks.isEmpty() && clicks.peekFirst() < cutoff) clicks.pollFirst();
        return clicks.size();
    }
}

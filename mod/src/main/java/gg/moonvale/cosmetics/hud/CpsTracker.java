package gg.moonvale.cosmetics.hud;

import java.util.ArrayDeque;

/** Counts mouse clicks in the last second, for the CPS and Keystrokes HUDs. */
public final class CpsTracker {
    private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
    private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();

    private CpsTracker() {}

    /** button: 0 = left, 1 = right */
    public static synchronized void click(int button) {
        if (button == 0) LEFT.add(System.currentTimeMillis());
        else if (button == 1) RIGHT.add(System.currentTimeMillis());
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

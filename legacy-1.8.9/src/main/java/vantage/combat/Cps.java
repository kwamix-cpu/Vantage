package vantage.combat;

import java.util.ArrayDeque;

/** Clicks in the last second, for left and right mouse buttons. */
public final class Cps {
    private static final ArrayDeque<Long> left = new ArrayDeque<Long>(), right = new ArrayDeque<Long>();

    private Cps() {}

    public static void click(int button) {
        if (button == 0) left.addLast(System.currentTimeMillis());
        else if (button == 1) right.addLast(System.currentTimeMillis());
    }

    public static int left() { return count(left); }

    public static int right() { return count(right); }

    private static int count(ArrayDeque<Long> q) {
        long cut = System.currentTimeMillis() - 1000;
        while (!q.isEmpty() && q.peekFirst() < cut) q.pollFirst();
        return q.size();
    }
}

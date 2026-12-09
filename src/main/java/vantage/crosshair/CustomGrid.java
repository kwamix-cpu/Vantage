package vantage.crosshair;

import vantage.config.Prefs;

/**
 * The crosshair you draw yourself: a 21 x 21 grid of pixels, saved in the settings as 441 characters
 * ('1' filled, '0' empty), row by row from the top left.
 */
public final class CustomGrid {
    public static final int N = 21;
    /** A plain plus sign, so the Custom shape shows something before anything is drawn. */
    public static final String DEFAULT = plus();

    private static String parsedFrom;
    private static boolean[] parsed;

    private CustomGrid() {}

    /** The saved cells (a copy-safe view: never modify the returned array). */
    public static boolean[] cells() {
        String s = Prefs.Crosshair.CUSTOM_GRID.get();
        if (!s.equals(parsedFrom)) {
            boolean[] c = new boolean[N * N];
            for (int i = 0; i < c.length && i < s.length(); i++) c[i] = s.charAt(i) == '1';
            parsed = c;
            parsedFrom = s;
        }
        return parsed;
    }

    public static void save(boolean[] cells) {
        StringBuilder b = new StringBuilder(N * N);
        for (boolean on : cells) b.append(on ? '1' : '0');
        Prefs.Crosshair.CUSTOM_GRID.set(b.toString());
    }

    /** Sets one cell, and its mirror images when Mirror is on. */
    public static void set(int x, int y, boolean on) {
        boolean[] c = cells().clone();
        c[y * N + x] = on;
        if (Prefs.Crosshair.CUSTOM_MIRROR.on()) {
            int mx = N - 1 - x, my = N - 1 - y;
            c[y * N + mx] = on;
            c[my * N + x] = on;
            c[my * N + mx] = on;
        }
        save(c);
    }

    public static void clear() { save(new boolean[N * N]); }

    /** Copies the spans of a preset (built around (0, 0) at 1 px per cell) into the grid, cropping what doesn't fit. */
    public static void copyFrom(CrosshairShapes.Spans spans) {
        boolean[] c = new boolean[N * N];
        int half = N / 2;
        for (int[] r : spans.fill()) {
            for (int y = r[1]; y < r[3]; y++) {
                for (int x = r[0]; x < r[2]; x++) {
                    int gx = x + half, gy = y + half;
                    if (gx >= 0 && gx < N && gy >= 0 && gy < N) c[gy * N + gx] = true;
                }
            }
        }
        save(c);
    }

    private static String plus() {
        StringBuilder b = new StringBuilder(N * N);
        int h = N / 2;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                boolean arm = (x == h && Math.abs(y - h) >= 2 && Math.abs(y - h) <= 6)
                        || (y == h && Math.abs(x - h) >= 2 && Math.abs(x - h) <= 6);
                b.append(arm ? '1' : '0');
            }
        }
        return b.toString();
    }
}

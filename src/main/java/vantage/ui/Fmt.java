package vantage.ui;

/**
 * A remembered String.format for one place that draws a number every frame. The number usually stays
 * the same for many frames, so formatting (which parses the pattern each time) only happens when it
 * changes. The text is exactly String.format's. Render thread only.
 */
public final class Fmt {
    private String pattern;
    private long a, b;
    private int n = -1;
    private String out;

    /** String.format(pattern, x). */
    public String of(String pattern, double x) {
        long bits = Double.doubleToRawLongBits(x);
        if (n != 1 || out == null || bits != a || !pattern.equals(this.pattern)) {
            out = String.format(pattern, x);
            this.pattern = pattern;
            a = bits;
            n = 1;
        }
        return out;
    }

    /** String.format(pattern, x, y). */
    public String of(String pattern, double x, double y) {
        long ax = Double.doubleToRawLongBits(x), by = Double.doubleToRawLongBits(y);
        if (n != 2 || out == null || ax != a || by != b || !pattern.equals(this.pattern)) {
            out = String.format(pattern, x, y);
            this.pattern = pattern;
            a = ax;
            b = by;
            n = 2;
        }
        return out;
    }

    /** String.format(pattern, x, i) for a pattern such as "%.2f · %d over". */
    public String of(String pattern, double x, int i) {
        long ax = Double.doubleToRawLongBits(x);
        if (n != 3 || out == null || ax != a || i != b || !pattern.equals(this.pattern)) {
            out = String.format(pattern, x, i);
            this.pattern = pattern;
            a = ax;
            b = i;
            n = 3;
        }
        return out;
    }

    /** String.format(pattern, s, x) for a pattern such as "%s %.1f°". */
    public String of(String pattern, String s, double x) {
        long ax = Double.doubleToRawLongBits(x);
        if (n != 4 || out == null || ax != a || !pattern.equals(this.pattern) || !s.equals(text)) {
            out = String.format(pattern, s, x);
            this.pattern = pattern;
            text = s;
            a = ax;
            n = 4;
        }
        return out;
    }

    private String text;
}

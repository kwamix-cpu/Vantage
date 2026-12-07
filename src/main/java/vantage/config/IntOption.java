package vantage.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.function.IntFunction;

/** A whole number in a range, shown as a slider. The formatter turns it into text ("250 ms", "80%"). */
public final class IntOption extends Option<Integer> {
    public final int min, max, step;
    private final IntFunction<String> format;

    public IntOption(String id, String label, String description, int def, int min, int max, int step, IntFunction<String> format) {
        super(id, label, description, def);
        this.min = min;
        this.max = max;
        this.step = Math.max(1, step);
        this.format = format == null ? String::valueOf : format;
    }

    public int i() { return value; }

    /** As a fraction, for options stored as a percentage. */
    public float pct() { return value / 100f; }

    public String text() { return format.apply(value); }

    public String text(int v) { return format.apply(v); }

    @Override protected Integer sanitize(Integer v) {
        if (v == null) return defaultValue;
        return Math.max(min, Math.min(max, v));
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(value); }

    @Override public void fromJson(JsonElement e) {
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) value = sanitize(e.getAsInt());
    }
}

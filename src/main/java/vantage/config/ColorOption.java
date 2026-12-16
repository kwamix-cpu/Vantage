package vantage.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * A colour (ARGB). A value of {@link #ACCENT} means "follow the accent colour", so modules stay in
 * step when the accent changes, until the player picks a colour of their own.
 */
public final class ColorOption extends Option<Integer> {
    public static final int ACCENT = 0;
    public final boolean allowAccent;

    public ColorOption(String id, String label, String description, int def, boolean allowAccent) {
        super(id, label, description, def);
        this.allowAccent = allowAccent;
    }

    /** The colour to draw with. */
    public int argb() {
        int v = get();
        return v == ACCENT ? vantage.ui.Theme.accent() : v;
    }

    @Override protected Integer sanitize(Integer v) {
        if (v == null) return defaultValue;
        if (v == ACCENT) return allowAccent ? ACCENT : defaultValue;
        return v | 0xFF000000;
    }

    @Override public JsonElement toJson() {
        return new JsonPrimitive(value == ACCENT ? "accent" : String.format("#%06X", value & 0xFFFFFF));
    }

    @Override public void fromJson(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return;
        String s = e.getAsString().trim();
        if (s.equalsIgnoreCase("accent")) { value = sanitize(ACCENT); return; }
        try {
            value = sanitize(0xFF000000 | Integer.parseInt(s.replace("#", ""), 16));
        } catch (NumberFormatException ignored) {
        }
    }
}

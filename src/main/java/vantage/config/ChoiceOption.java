package vantage.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** One of a fixed list of choices, shown as a "< value >" cycler. Saved by name so reordering is safe. */
public final class ChoiceOption extends Option<Integer> {
    public final String[] names;

    public ChoiceOption(String id, String label, String description, int def, String... names) {
        super(id, label, description, def);
        this.names = names;
    }

    public int i() { return value; }

    public String text() { return names[value]; }

    public void next() { set((value + 1) % names.length); }

    public void previous() { set((value + names.length - 1) % names.length); }

    @Override protected Integer sanitize(Integer v) {
        if (v == null || v < 0 || v >= names.length) return defaultValue;
        return v;
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(names[value]); }

    @Override public void fromJson(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return;
        if (e.getAsJsonPrimitive().isNumber()) { value = sanitize(e.getAsInt()); return; }
        String s = e.getAsString();
        for (int i = 0; i < names.length; i++) if (names[i].equalsIgnoreCase(s)) value = i;
    }
}

package vantage.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class BoolOption extends Option<Boolean> {
    public BoolOption(String id, String label, String description, boolean def) {
        super(id, label, description, def);
    }

    public boolean on() { return value; }

    public void toggle() { set(!value); }

    @Override public JsonElement toJson() { return new JsonPrimitive(value); }

    @Override public void fromJson(JsonElement e) {
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) value = e.getAsBoolean();
    }
}

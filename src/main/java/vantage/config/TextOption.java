package vantage.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Free text (set with a command, shown read-only in the menu), e.g. the ffmpeg path. */
public final class TextOption extends Option<String> {
    public TextOption(String id, String label, String description, String def) {
        super(id, label, description, def);
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(value); }

    @Override public void fromJson(JsonElement e) {
        if (e != null && e.isJsonPrimitive()) value = e.getAsString();
    }
}

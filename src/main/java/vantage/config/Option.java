package vantage.config;

import com.google.gson.JsonElement;

/**
 * One setting: an id (its key in the config file), a label and a one-line description for the menu,
 * and a default it can always be reset to. Every option registers itself with {@link Settings}.
 */
public abstract class Option<T> {
    public final String id;
    public final String label;
    public final String description;
    public final T defaultValue;
    protected T value;

    protected Option(String id, String label, String description, T defaultValue) {
        this.id = id;
        this.label = label;
        this.description = description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        Settings.register(this);
    }

    public T get() { return value; }

    public void set(T v) {
        T fixed = sanitize(v);
        if (!fixed.equals(value)) {
            value = fixed;
            Settings.markDirty();
        }
    }

    public boolean isDefault() { return value.equals(defaultValue); }

    public void reset() { set(defaultValue); }

    /** Brings a value into range (used for loaded and set values). */
    protected T sanitize(T v) { return v == null ? defaultValue : v; }

    public abstract JsonElement toJson();

    /** Reads a saved value; anything unreadable keeps the default. */
    public abstract void fromJson(JsonElement e);
}

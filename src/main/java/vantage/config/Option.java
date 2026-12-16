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
    /** A value the Vantage team locked this option to for everyone (client.json "locks"), or null. Your own value is kept underneath. */
    private volatile T forced;
    /** A soft lock only changes the default: players who picked their own value keep it. */
    private volatile boolean soft;
    /** Why the Vantage team locked it, shown on the locked row, or null. */
    private volatile String note;

    protected Option(String id, String label, String description, T defaultValue) {
        this.id = id;
        this.label = label;
        this.description = description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
        Settings.register(this);
    }

    /** The value in use: the locked one while the Vantage team has locked this option, otherwise yours. */
    public T get() {
        T f = forced;
        if (f == null) return value;
        return soft && !value.equals(defaultValue) ? value : f;
    }

    /** True while the Vantage team has locked this option for everyone. */
    public boolean locked() { return forced != null && !soft; }

    /** True while the Vantage team has changed this option's default for everyone who hasn't picked their own. */
    public boolean remoteDefault() { return forced != null && soft; }

    /** The Vantage team's reason for the lock, or null. */
    public String lockNote() { return note; }

    /** Locks (soft false) or changes the default (soft true), with an optional note for players. */
    public void lock(JsonElement e, boolean soft, String note) {
        lock(e);
        this.soft = soft;
        this.note = note == null || note.isBlank() ? null : note;
    }

    /** Your own value, saved to your settings file, even while the option is locked. */
    public T own() { return value; }

    /**
     * Locks this option to a value read the same way as the settings file (null unlocks). Only values the option
     * itself accepts can be locked: it goes through fromJson and sanitize like a saved setting. Game thread only.
     */
    public void lock(JsonElement e) {
        if (e == null || e.isJsonNull()) { forced = null; return; }
        T mine = value;
        try {
            value = defaultValue;
            fromJson(e);
            forced = sanitize(value);
        } catch (Throwable t) {
            forced = null;
        } finally {
            value = mine;
        }
    }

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

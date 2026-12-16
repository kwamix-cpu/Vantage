package vantage.ui.pages;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.Minecraft;
import vantage.badge.Presence;
import vantage.badge.Roles;
import vantage.compat.Mc;
import vantage.config.BoolOption;
import vantage.config.ChoiceOption;
import vantage.config.ColorOption;
import vantage.config.IntOption;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.config.TextOption;
import vantage.remote.GitHubFiles;
import vantage.remote.ModMode;
import vantage.remote.Remote;
import vantage.remote.Updater;
import vantage.ui.Layout;
import vantage.ui.MenuScreen;
import vantage.ui.Page;
import vantage.ui.Theme;
import vantage.ui.Widgets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Staff page, only in the sidebar for Vantage staff (roles.json). Staff get the Mod Mode switch. The owner gets tabs
 * for live control of every Vantage client, saved straight to roles.json and client.json in the repo with the owner's
 * own GitHub token: Mod Mode tags, Vantage players on your server, roles, setting locks, news and updates.
 */
public final class StaffPage extends Page {
    private static final Roles.Role[] ROLES = Roles.Role.values();
    private static final String[] ROLE_NAMES = {"Owner", "Manager", "Dev", "Admin", "Mod", "Creator", "Member"};
    private static final String[] OWNER_TABS = {"Mod Mode", "Players", "Roles", "Locks", "News", "Updates"};
    private static final int MOD = 0, PLAYERS = 1, ROLES_TAB = 2, LOCKS = 3, NEWS = 4, UPDATES = 5;
    private static final String[] MC = {"All versions", "1.21.11", "26.2"};
    private static final String[] EXPIRES = {"Never", "1 hour", "1 day", "7 days", "30 days"};
    private static final long[] EXPIRES_MS = {0, 3_600_000L, 86_400_000L, 7 * 86_400_000L, 30 * 86_400_000L};
    private static final String[] TAG_COLORS = {"Role colour", "Red", "Gold", "Green", "Aqua", "Purple", "White"};
    private static final int[] TAG_COLOR_RGB = {-1, 0xFF5555, 0xFFAA00, 0x55FF55, 0x55FFFF, 0xAA55FF, 0xFFFFFF};

    private int tab;

    // what's loaded from GitHub and being edited (game thread, except where the worker hands results back)
    private static JsonObject roles, client;
    private static String rolesSha, clientSha;
    private static boolean rolesChanged, clientChanged;
    private static volatile boolean working;
    private static volatile String status = "";

    // Roles tab
    private static String addName = "";
    private static int addRole = Roles.Role.MOD.ordinal();
    // Mod Mode tab
    /** The slot open in Your HUD elements. */
    private static int customSlot;
    private static String tagName = "", tagText = "";
    private static int tagColor;
    // News tab
    private static String announce = "", minVersion = "", minText = "";
    private static int newsStyle, newsMc, newsExpires;
    // Locks tab: the lock being edited
    private static String lockQuery = "";
    private static Option<?> editing;
    private static JsonElement draftValue;
    private static int draftMode, draftMc, draftWho, draftExpires;
    private static long draftKeepUntil;
    private static String draftBelow = "", draftNote = "";

    @Override public String title() { return "Staff"; }

    @Override public Theme.Icon icon() { return Theme.Icon.SHIELD; }

    @Override public String subtitle() { return owner() ? "Mod Mode and live control of every Vantage client" : "Mod Mode"; }

    @Override public List<String> tabs() { return owner() ? List.of(OWNER_TABS) : null; }

    @Override public int selectedTab() { return owner() ? tab : 0; }

    @Override public void selectTab(int i) { tab = Math.max(0, Math.min(OWNER_TABS.length - 1, i)); }

    static boolean visible() { return Roles.isStaff(Roles.mine()); }

    private static boolean owner() { return Roles.mine() == Roles.Role.OWNER; }

    @Override public void build(MenuScreen s, Layout l) {
        if (!owner()) { modMode(s, l); return; }
        if (tab != MOD && tab != UPDATES) githubBar(s, l);
        switch (tab) {
            case PLAYERS -> players(s, l);
            case ROLES_TAB -> roles(s, l);
            case LOCKS -> locks(s, l);
            case NEWS -> news(s, l);
            case UPDATES -> updates(s, l);
            default -> modMode(s, l);
        }
    }

    // ------------------------------------------------------------------ Mod Mode

    private void modMode(MenuScreen s, Layout l) {
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Mod Mode", "seen by every Vantage player");
        a.add(new Widgets.ActionRow("Mod Mode", "Shows a tag above your name to Vantage players. Also /vantage modmode.",
                Prefs.Updates.MOD_MODE.on() ? "Turn off" : "Turn on", !Prefs.Updates.MOD_MODE.on(), () -> {
            ModMode.set(!Prefs.Updates.MOD_MODE.on());
            s.toast(Prefs.Updates.MOD_MODE.on() ? "Mod Mode on." : "Mod Mode off.");
            s.requestRebuild();
        }));
        a.add(new Widgets.Note(() -> "Others see it at their next check-in (within about two minutes). Only players listed as staff in roles.json can show it."));
        a.end();
        if (!owner()) { l.join(a, b); return; }

        a.card("Edit the menu", "client.json");
        a.add(new Widgets.ActionRow("Menu edit mode", "Rename any text in this menu, drag sidebar pages, cards and HUD tiles to new places, "
                + "and hide them. Save for everyone sends it to every Vantage player.",
                vantage.ui.MenuEdits.editing() ? "Editing" : "Edit menu", true, () -> {
            if (!Prefs.Updates.MOD_MODE.on()) { s.toast("Turn Mod Mode on first."); return; }
            vantage.ui.MenuEdits.start();
            s.toast("Editing the menu. Right-click any text to rename it, drag pages, cards and HUD tiles to move them.");
        }));
        a.add(new Widgets.Note(() -> "Live now: " + vantage.ui.MenuEdits.summaryLive() + ". Needs Mod Mode on, and your GitHub token to save. "
                + "HUD words: Edit layout, then Edit text."));
        a.end();

        a.card("Your HUD elements", "new for every player");
        String[] slots = new String[vantage.ui.MenuEdits.SLOTS];
        for (int i = 0; i < slots.length; i++) slots[i] = (vantage.ui.MenuEdits.custom(i, 1).isBlank() ? "+" : "") + (i + 1);
        a.add(new Widgets.Chips(slots, () -> customSlot, i -> { customSlot = i; Widgets.TextBox.focused = null; s.requestRebuild(); }));
        int slot = customSlot;
        a.add(new Widgets.TextBox("staff.customName" + slot, "Name in the menu, like Server info",
                () -> vantage.ui.MenuEdits.custom(slot, 0), v -> { if (!vantage.ui.MenuEdits.setCustom(slot, 0, v)) s.toast("Turn Mod Mode on first."); },
                32, Theme.Icon.HUD));
        a.add(new Widgets.TextBox("staff.customText" + slot, "Text, like Ping {ping} ms | {server}",
                () -> vantage.ui.MenuEdits.custom(slot, 1), v -> { if (!vantage.ui.MenuEdits.setCustom(slot, 1, v)) s.toast("Turn Mod Mode on first."); },
                160, Theme.Icon.PAGE));
        a.add(new Widgets.TextBox("staff.customDesc" + slot, "What it's for (shown when pointing at it)",
                () -> vantage.ui.MenuEdits.custom(slot, 2), v -> { if (!vantage.ui.MenuEdits.setCustom(slot, 2, v)) s.toast("Turn Mod Mode on first."); },
                120, Theme.Icon.BULB));
        a.row(new Widgets.Button(() -> "Remove element " + (slot + 1), Theme.Icon.TRASH, false,
                () -> !vantage.ui.MenuEdits.custom(slot, 1).isBlank(), () -> { vantage.ui.MenuEdits.clearCustom(slot); s.requestRebuild(); }));
        a.add(new Widgets.Note(() -> "Each element is a new HUD element for every player, on by default, with its own size, colour, background "
                + "and place they can change (and you can set those for everyone from its settings page). | starts a new line. Values: {"
                + String.join("} {", vantage.hud.CustomText.VALUES) + "}. Typing starts editing; Save for everyone at the top sends it."));
        a.end();

        b.card("Mod Mode tags", "roles.json");
        if (roles == null) {
            b.add(new Widgets.Note(() -> "Load from GitHub (on the Players, Roles, Locks or News tab) to give a staff member their own tag text and colour."));
            b.end();
            l.join(a, b);
            return;
        }
        if (tagName.isEmpty()) tagName = Minecraft.getInstance().getUser().getName();
        b.add(new Widgets.TextBox("staff.tagName", "Staff member", () -> tagName, v -> tagName = v.trim(), 16, Theme.Icon.PEOPLE));
        b.add(new Widgets.TextBox("staff.tagText", "Tag text, like OWNER MODE", () -> tagText, v -> tagText = v, 24, Theme.Icon.PAGE));
        b.add(new Widgets.Chips(TAG_COLORS, () -> tagColor, i -> { tagColor = i; s.requestRebuild(); }));
        b.row(new Widgets.Button(() -> "Set tag", Theme.Icon.SHIELD, true, () -> !tagName.isEmpty(), () -> {
                    JsonObject m = roles.get("modmode") instanceof JsonObject x ? x : new JsonObject();
                    JsonObject t = new JsonObject();
                    t.addProperty("text", tagText.isBlank() ? "MOD MODE" : tagText.trim());
                    if (TAG_COLOR_RGB[tagColor] >= 0) t.addProperty("color", String.format("#%06X", TAG_COLOR_RGB[tagColor]));
                    removeKey(m, tagName);
                    m.add(tagName, t);
                    roles.add("modmode", m);
                    rolesChanged = true;
                    s.toast("Tag set for " + tagName + " (not saved yet).");
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Back to MOD MODE", Theme.Icon.RESET, false, () -> !tagName.isEmpty(), () -> {
                    if (roles.get("modmode") instanceof JsonObject m) { removeKey(m, tagName); rolesChanged = true; }
                    s.requestRebuild();
                }));
        b.add(new Widgets.Note(() -> "Save to GitHub on another tab to send tag changes."));
        if (roles.get("modmode") instanceof JsonObject m) {
            for (var e : m.entrySet()) {
                String name = e.getKey();
                String text = e.getValue() instanceof JsonObject o && o.has("text") ? o.get("text").getAsString() : "MOD MODE";
                b.add(new Widgets.ActionRow(name, text, "Edit", false, () -> {
                    tagName = name;
                    tagText = text;
                    s.requestRebuild();
                }));
            }
        }
        b.end();
        l.join(a, b);
    }

    private static void removeKey(JsonObject o, String name) {
        for (String k : new ArrayList<>(o.keySet())) if (k.equalsIgnoreCase(name)) o.remove(k);
    }

    // ------------------------------------------------------------------ GitHub bar

    private static void githubBar(MenuScreen s, Layout l) {
        l.card("GitHub", GitHubFiles.hasToken() ? "token saved on this PC" : "no token yet");
        if (!GitHubFiles.hasToken()) {
            l.add(new Widgets.Note(() -> "Make a fine-grained token on GitHub (Settings > Developer settings) with Contents: Read and write on "
                    + Updater.REPO + " only (add Actions: Read and write for the Release button), copy it, then press Paste token. It stays on this PC."));
        }
        l.row(new Widgets.Button(() -> GitHubFiles.hasToken() ? "Forget token" : "Paste token", Theme.Icon.KEYS, !GitHubFiles.hasToken(), () -> true, () -> {
                    if (GitHubFiles.hasToken()) {
                        try { GitHubFiles.forgetToken(); } catch (Exception ignored) {}
                        s.toast("Token removed from this PC.");
                    } else {
                        String t = Minecraft.getInstance().keyboardHandler.getClipboard().trim();
                        if (!t.startsWith("github_pat_") && !t.startsWith("ghp_")) { s.toast("Copy a GitHub token first (starts with github_pat_)."); return; }
                        try {
                            GitHubFiles.saveToken(t);
                            Minecraft.getInstance().keyboardHandler.setClipboard("");
                            s.toast("Token saved. Press Load to start editing.");
                        } catch (Exception e) {
                            s.toast("Couldn't save the token: " + e.getMessage());
                        }
                    }
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> roles == null ? "Load from GitHub" : "Reload", Theme.Icon.RESET, roles == null,
                        () -> !working, StaffPage::load),
                new Widgets.Button(() -> "Save to GitHub" + (rolesChanged || clientChanged ? " *" : ""), Theme.Icon.PAGE, true,
                        () -> !working && GitHubFiles.hasToken() && (rolesChanged || clientChanged), StaffPage::save));
        if (!status.isEmpty()) l.add(new Widgets.Note(() -> status));
        l.end();
    }

    private static boolean needLoad(Layout l, String what) {
        if (roles != null) return false;
        l.card(what);
        l.add(new Widgets.Note(() -> "Press Load from GitHub above to start. Changes reach every Vantage player within about 10 minutes, no new jar needed."));
        l.end();
        return true;
    }

    // ------------------------------------------------------------------ Players

    /** Vantage players you can see right now: you, plus everyone the check-in server says runs Vantage. */
    private void players(MenuScreen s, Layout l) {
        l.card("Vantage players here", "you and everyone checked in around you");
        Minecraft mc = Minecraft.getInstance();
        List<String[]> rows = new ArrayList<>(); // name, uuid
        if (mc.player != null) rows.add(new String[]{mc.player.getName().getString(), mc.player.getUUID().toString()});
        var conn = mc.getConnection();
        for (UUID id : Presence.onlineIds()) {
            String n = null;
            if (conn != null && conn.getPlayerInfo(id) != null) n = conn.getPlayerInfo(id).getProfile().name();
            if (n == null && mc.level != null && mc.level.getPlayerByUUID(id) != null) n = mc.level.getPlayerByUUID(id).getName().getString();
            if (n != null) rows.add(new String[]{n, id.toString()});
        }
        if (rows.isEmpty()) l.add(new Widgets.Note(() -> "Join a server to see the Vantage players around you."));
        String[] choices = new String[ROLE_NAMES.length + 1];
        System.arraycopy(ROLE_NAMES, 0, choices, 0, ROLE_NAMES.length);
        choices[ROLE_NAMES.length] = "None";
        for (String[] r : rows) {
            String name = r[0];
            UUID id = UUID.fromString(r[1]);
            Roles.Role role = listedRole(name);
            boolean mod = Presence.isMod(id) || (mc.player != null && mc.player.getUUID().equals(id) && ModMode.active());
            l.add(new Widgets.InfoRow(name, (role != null ? ROLE_NAMES[role.ordinal()] : "Vantage player") + (mod ? ", Mod Mode on" : ""),
                    () -> role != null ? ROLE_NAMES[role.ordinal()] : "No role", () -> role == null ? Theme.DIM : 0xFF000000 | role.color));
            if (roles != null) {
                l.add(new Widgets.Chips(choices, () -> {
                    Roles.Role lr = listedRole(name);
                    return lr == null ? ROLE_NAMES.length : lr.ordinal();
                }, i -> {
                    setRole(name, i >= ROLES.length ? null : ROLES[i]);
                    s.toast(name + (i >= ROLES.length ? " has no role" : " is now " + ROLE_NAMES[i]) + " (not saved yet).");
                    s.requestRebuild();
                }));
            }
        }
        if (roles == null && !rows.isEmpty()) l.add(new Widgets.Note(() -> "Load from GitHub above to change roles from here."));
        l.end();
    }

    /** The role a name has in the loaded roles.json (or the live list when nothing's loaded), or null. */
    private static Roles.Role listedRole(String name) {
        if (roles == null) return Roles.listed(name);
        for (Roles.Role r : ROLES) {
            if (!(roles.get(r.key) instanceof JsonArray arr)) continue;
            for (JsonElement n : arr) if (n.isJsonPrimitive() && n.getAsString().equalsIgnoreCase(name)) return r;
        }
        return null;
    }

    // ------------------------------------------------------------------ Roles

    private void roles(MenuScreen s, Layout l) {
        if (needLoad(l, "Roles & badges")) return;
        l.card("Roles & badges", "roles.json");
        l.add(new Widgets.TextBox("staff.addName", "Player name", () -> addName, v -> addName = v.trim(), 16, Theme.Icon.PEOPLE));
        l.add(new Widgets.Chips(ROLE_NAMES, () -> addRole, i -> { addRole = i; s.requestRebuild(); }));
        l.add(new Widgets.Button(() -> addName.isEmpty() ? "Type a name to add" : "Make " + addName + " " + ROLE_NAMES[addRole],
                Theme.Icon.PEOPLE, true, () -> !addName.isEmpty(), () -> {
            setRole(addName, ROLES[addRole]);
            s.toast(addName + " is now " + ROLE_NAMES[addRole] + " (not saved yet).");
            addName = "";
            s.requestRebuild();
        }));
        l.end();
        Layout[] c = l.columns();
        int i = 0;
        for (Roles.Role r : ROLES) {
            if (!(roles.get(r.key) instanceof JsonArray arr) || arr.isEmpty()) continue;
            Layout col = c[i++ % c.length];
            col.card(ROLE_NAMES[r.ordinal()], arr.size() + (arr.size() == 1 ? " player" : " players"));
            for (JsonElement n : arr) {
                if (!n.isJsonPrimitive()) continue;
                String name = n.getAsString();
                col.add(new Widgets.ActionRow(name, ROLE_NAMES[r.ordinal()], "Remove", false, () -> {
                    setRole(name, null);
                    s.toast(name + " removed (not saved yet).");
                    s.requestRebuild();
                }));
            }
            col.end();
        }
        l.join(c);
    }

    // ------------------------------------------------------------------ Locks

    private void locks(MenuScreen s, Layout l) {
        if (needLoad(l, "Lock a setting for everyone")) return;
        JsonObject locks = client.get("locks") instanceof JsonObject o ? o : new JsonObject();
        if (editing != null) lockEditor(s, l, locks);

        l.card("Find a setting", "then lock it or change its default");
        l.add(new Widgets.TextBox("staff.lockQuery", "Search settings", () -> lockQuery, v -> { lockQuery = v; s.requestRebuild(); }, 32, Theme.Icon.SEARCH));
        for (Option<?> o : matches()) {
            boolean has = locks.has(o.id);
            l.add(new Widgets.ActionRow(o.label, has ? summary(Remote.Lock.parse(locks.get(o.id))) : "Yours: " + Widgets.shown(o),
                    has ? "Edit" : "Lock", !has, () -> { edit(o, locks.get(o.id)); s.requestRebuild(); }));
        }
        if (lockQuery.isBlank()) l.add(new Widgets.Note(() -> "Type part of a setting's name, like watermark or crosshair."));
        l.end();

        l.card("Locked for everyone", locks.size() + (locks.size() == 1 ? " setting" : " settings"));
        if (locks.size() == 0) l.add(new Widgets.Note(() -> "Nothing is locked."));
        for (var e : locks.entrySet()) {
            Option<?> o = option(e.getKey());
            Remote.Lock lk = Remote.Lock.parse(e.getValue());
            l.add(new Widgets.ActionRow(o != null ? o.label : e.getKey(), summary(lk), o != null ? "Edit" : "Remove", false, () -> {
                if (o != null) edit(o, e.getValue());
                else { locks.remove(e.getKey()); putLocks(locks); }
                s.requestRebuild();
            }));
        }
        l.end();
    }

    /** What a lock does, in one line. */
    private static String summary(Remote.Lock lk) {
        if (lk == null) return "Not a valid lock";
        StringBuilder b = new StringBuilder(lk.soft() ? "Default " : "Locked at ").append(lk.value());
        if (!lk.mc().isEmpty()) b.append(", ").append(String.join("/", lk.mc()));
        if (lk.playersOnly()) b.append(", not staff");
        if (lk.below() != null) b.append(", below ").append(lk.below());
        if (lk.until() > 0) {
            long left = lk.until() - System.currentTimeMillis();
            b.append(left <= 0 ? ", expired" : ", ends in " + duration(left));
        }
        if (lk.note() != null) b.append(" (").append(lk.note()).append(")");
        return b.toString();
    }

    private static String duration(long ms) {
        long h = ms / 3_600_000L;
        if (h >= 48) return (h / 24) + " days";
        if (h >= 1) return h + "h";
        return Math.max(1, ms / 60_000L) + " min";
    }

    private static void edit(Option<?> o, JsonElement existing) {
        editing = o;
        Remote.Lock lk = Remote.Lock.parse(existing);
        if (lk != null) {
            draftValue = lk.value();
            draftMode = lk.soft() ? 1 : 0;
            draftMc = lk.mc().size() == 1 ? java.util.Arrays.asList(MC).indexOf(lk.mc().get(0)) : 0;
            if (draftMc < 0) draftMc = 0;
            draftWho = lk.playersOnly() ? 1 : 0;
            draftBelow = lk.below() == null ? "" : lk.below();
            draftNote = lk.note() == null ? "" : lk.note();
            draftKeepUntil = lk.until();
            draftExpires = lk.until() > 0 ? -1 : 0; // -1 keeps the end time it has
        } else {
            draftValue = o.toJson(); // your own value, to start from
            draftMode = draftMc = draftWho = 0;
            draftBelow = draftNote = "";
            draftKeepUntil = 0;
            draftExpires = 0;
        }
    }

    private void lockEditor(MenuScreen s, Layout l, JsonObject locks) {
        Option<?> o = editing;
        l.card("Lock: " + o.label, o.id);
        l.add(new Widgets.Note(() -> o.description));
        l.add(new Widgets.Heading("Value", "what everyone gets"));
        valueEditor(s, l, o);
        l.add(new Widgets.Heading("How", null));
        l.add(new Widgets.Chips(new String[]{"Lock it", "Only change the default"}, () -> draftMode, i -> { draftMode = i; s.requestRebuild(); }));
        l.add(new Widgets.Note(() -> draftMode == 0 ? "Players can't change it until you unlock it."
                : "Players who never changed this setting get your value; anyone who picked their own keeps it."));
        l.add(new Widgets.Heading("Who", null));
        l.add(new Widgets.Chips(new String[]{"Everyone", "Players, not staff"}, () -> draftWho, i -> { draftWho = i; s.requestRebuild(); }));
        l.add(new Widgets.Chips(MC, () -> draftMc, i -> { draftMc = i; s.requestRebuild(); }));
        l.add(new Widgets.TextBox("staff.below", "Only Vantage versions below... (empty: every version)", () -> draftBelow, v -> draftBelow = v.trim(), 20, Theme.Icon.PAGE));
        l.add(new Widgets.Heading("Ends", draftExpires < 0 ? "now ends in " + duration(Math.max(0, draftKeepUntil - System.currentTimeMillis())) : null));
        l.add(new Widgets.Chips(EXPIRES, () -> draftExpires, i -> { draftExpires = i; s.requestRebuild(); }));
        l.add(new Widgets.TextBox("staff.note", "Note players see on the locked setting (optional)", () -> draftNote, v -> draftNote = v, 80, Theme.Icon.PAGE));
        l.row(new Widgets.Button(() -> locks.has(o.id) ? "Update lock" : "Lock for everyone", Theme.Icon.SHIELD, true, () -> draftValue != null, () -> {
                    long until = draftExpires < 0 ? draftKeepUntil : draftExpires == 0 ? 0 : System.currentTimeMillis() + EXPIRES_MS[draftExpires];
                    String below = draftBelow.isBlank() ? null : draftBelow.trim();
                    if (below != null && !Updater.newer(below, "0.0.1")) { s.toast("That isn't a version number, like 1.3.7."); return; }
                    Remote.Lock lk = new Remote.Lock(draftValue, draftMode == 1, draftMc == 0 ? List.of() : List.of(MC[draftMc]),
                            draftWho == 1, below, until, draftNote.isBlank() ? null : draftNote.trim());
                    // a plain lock stays a plain value, so older Vantage versions read it too
                    boolean plain = !lk.soft() && lk.mc().isEmpty() && !lk.playersOnly() && below == null && until == 0 && lk.note() == null;
                    locks.add(o.id, plain ? draftValue : lk.toJson());
                    putLocks(locks);
                    editing = null;
                    s.toast(o.label + (lk.soft() ? " default changed" : " locked") + " (not saved yet).");
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Unlock", Theme.Icon.TRASH, false, () -> locks.has(o.id), () -> {
                    locks.remove(o.id);
                    putLocks(locks);
                    editing = null;
                    s.toast(o.label + " unlocked (not saved yet).");
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Cancel", Theme.Icon.BACK, false, () -> true, () -> { editing = null; s.requestRebuild(); }));
        l.end();
    }

    /** A control for the lock's value, by the kind of setting. Only values the setting itself offers. */
    private static void valueEditor(MenuScreen s, Layout l, Option<?> o) {
        if (o instanceof BoolOption) {
            l.add(new Widgets.Chips(new String[]{"Off", "On"}, () -> draftValue.isJsonPrimitive() && draftValue.getAsJsonPrimitive().isBoolean() && draftValue.getAsBoolean() ? 1 : 0,
                    i -> { draftValue = new JsonPrimitive(i == 1); s.requestRebuild(); }));
        } else if (o instanceof ChoiceOption ch) {
            l.add(new Widgets.Chips(ch.names, () -> {
                String v = draftValue.isJsonPrimitive() ? draftValue.getAsString() : "";
                for (int i = 0; i < ch.names.length; i++) if (ch.names[i].equalsIgnoreCase(v)) return i;
                return 0;
            }, i -> { draftValue = new JsonPrimitive(ch.names[i]); s.requestRebuild(); }));
        } else if (o instanceof IntOption io) {
            java.util.function.IntSupplier cur = () -> {
                try { return Math.max(io.min, Math.min(io.max, draftValue.getAsInt())); } catch (Exception e) { return io.defaultValue; }
            };
            java.util.function.IntConsumer put = v -> { draftValue = new JsonPrimitive(Math.max(io.min, Math.min(io.max, v))); s.requestRebuild(); };
            l.row(new Widgets.Button(() -> "-" + io.step * 10, null, false, () -> true, () -> put.accept(cur.getAsInt() - io.step * 10)),
                    new Widgets.Button(() -> "-" + io.step, null, false, () -> true, () -> put.accept(cur.getAsInt() - io.step)),
                    new Widgets.Button(() -> io.text(cur.getAsInt()), null, true, () -> true, () -> {}),
                    new Widgets.Button(() -> "+" + io.step, null, false, () -> true, () -> put.accept(cur.getAsInt() + io.step)),
                    new Widgets.Button(() -> "+" + io.step * 10, null, false, () -> true, () -> put.accept(cur.getAsInt() + io.step * 10)));
        } else if (o instanceof ColorOption co) {
            l.add(new Widgets.TextBox("staff.lockColor", "#RRGGBB" + (co.allowAccent ? " or accent" : ""),
                    () -> draftValue.isJsonPrimitive() ? draftValue.getAsString() : "", v -> draftValue = new JsonPrimitive(v.trim()), 8, Theme.Icon.BRUSH));
        } else if (o instanceof TextOption) {
            l.add(new Widgets.TextBox("staff.lockText", "Text", () -> draftValue.isJsonPrimitive() ? draftValue.getAsString() : "",
                    v -> draftValue = new JsonPrimitive(v), 120, Theme.Icon.PAGE));
        }
        l.add(new Widgets.Button(() -> "Use my value (" + Widgets.shown(o) + ")", Theme.Icon.RESET, false, () -> true, () -> {
            draftValue = o.toJson();
            s.requestRebuild();
        }));
    }

    private static void putLocks(JsonObject locks) {
        if (locks.size() == 0) client.remove("locks"); else client.add("locks", locks);
        clientChanged = true;
    }

    private static Option<?> option(String id) {
        for (Option<?> o : Settings.all()) if (o.id.equals(id)) return o;
        return null;
    }

    /** Settings that match the search (up to 12). Hidden ones, auto-update and Mod Mode are left out. */
    private static List<Option<?>> matches() {
        List<Option<?>> out = new ArrayList<>();
        String q = lockQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return out;
        for (Option<?> o : Settings.all()) {
            if (o.label.isEmpty() || o == Prefs.Updates.AUTO_UPDATE || o == Prefs.Updates.MOD_MODE) continue;
            if (o.label.toLowerCase(Locale.ROOT).contains(q) || o.id.toLowerCase(Locale.ROOT).contains(q)) out.add(o);
            if (out.size() >= 12) break;
        }
        return out;
    }

    // ------------------------------------------------------------------ News

    private void news(MenuScreen s, Layout l) {
        if (needLoad(l, "News")) return;
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Announcement", "client.json");
        String now = client.get("announcement") instanceof JsonObject an && an.has("text") ? an.get("text").getAsString() : null;
        a.add(new Widgets.Note(() -> now == null ? "No announcement right now." : "Now: " + now));
        a.add(new Widgets.TextBox("staff.announce", "Type a message, or paste one", () -> announce, v -> announce = v, 240, Theme.Icon.PAGE));
        a.add(new Widgets.Chips(new String[]{"Chat", "Chat + on screen"}, () -> newsStyle, i -> { newsStyle = i; s.requestRebuild(); }));
        a.add(new Widgets.Chips(MC, () -> newsMc, i -> { newsMc = i; s.requestRebuild(); }));
        a.add(new Widgets.Heading("Stops showing after", "for players who haven't seen it yet"));
        a.add(new Widgets.Chips(EXPIRES, () -> newsExpires, i -> { newsExpires = i; s.requestRebuild(); }));
        a.row(new Widgets.Button("Paste", Theme.Icon.PAGE, false, () -> {
                    announce = Minecraft.getInstance().keyboardHandler.getClipboard().replace('\n', ' ').trim();
                    if (announce.length() > 240) announce = announce.substring(0, 240);
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Post", Theme.Icon.PLAY, true, () -> !announce.isBlank(), () -> {
                    JsonObject an = new JsonObject();
                    an.addProperty("id", String.valueOf(System.currentTimeMillis()));
                    an.addProperty("text", announce.trim());
                    if (newsStyle == 1) an.addProperty("style", "screen");
                    if (newsMc > 0) { JsonArray m = new JsonArray(); m.add(MC[newsMc]); an.add("mc", m); }
                    if (newsExpires > 0) an.addProperty("until", System.currentTimeMillis() + EXPIRES_MS[newsExpires]);
                    client.add("announcement", an);
                    clientChanged = true;
                    announce = "";
                    s.toast("Announcement ready. Save to GitHub to send it.");
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Clear", Theme.Icon.TRASH, false, () -> client.has("announcement"), () -> {
                    client.remove("announcement");
                    clientChanged = true;
                    s.requestRebuild();
                }));
        a.end();

        b.card("Ask old versions to update", "client.json");
        String min = client.get("min_version") instanceof JsonElement e && e.isJsonPrimitive() ? e.getAsString() : null;
        b.add(new Widgets.Note(() -> min == null ? "Every version is fine right now."
                : "Players on versions below " + min + " are told to update when they join a world, and their auto-update checks right away."));
        if (minVersion.isEmpty() && min != null) minVersion = min;
        b.add(new Widgets.TextBox("staff.minVersion", "Lowest version, like 1.3.6", () -> minVersion, v -> minVersion = v.trim(), 20, Theme.Icon.PAGE));
        b.add(new Widgets.TextBox("staff.minText", "Message (optional)", () -> minText, v -> minText = v, 120, Theme.Icon.PAGE));
        b.row(new Widgets.Button(() -> "My version", Theme.Icon.RESET, false, () -> true, () -> {
                    String v = vantage.Vantage.VERSION;
                    int plus = v.indexOf('+');
                    minVersion = plus >= 0 ? v.substring(0, plus) : v;
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Set", Theme.Icon.SHIELD, true, () -> !minVersion.isBlank(), () -> {
                    if (!Updater.newer(minVersion, "0.0.1")) { s.toast("That isn't a version number, like 1.3.6."); return; }
                    client.addProperty("min_version", minVersion);
                    if (minText.isBlank()) client.remove("min_text"); else client.addProperty("min_text", minText.trim());
                    clientChanged = true;
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Clear", Theme.Icon.TRASH, false, () -> client.has("min_version"), () -> {
                    client.remove("min_version");
                    client.remove("min_text");
                    minVersion = "";
                    clientChanged = true;
                    s.requestRebuild();
                }));
        b.end();
        l.join(a, b);
    }

    // ------------------------------------------------------------------ Updates

    private void updates(MenuScreen s, Layout l) {
        githubBar(s, l);
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];
        a.card("Updates", "every player");
        a.add(new Widgets.InfoRow("This client", "Players on auto-update get each release you publish when they next restart.",
                () -> vantage.Vantage.VERSION));
        a.add(new Widgets.ActionRow("Latest release", Updater.status(), "Check", false, () -> {
            Updater.checkNow();
            s.toast("Checking GitHub for the latest release...");
        }));
        a.add(new Widgets.InfoRow("Live config", "client.json, fetched every 5 minutes by every Vantage client",
                () -> Remote.fetchedAt() == 0 ? "not fetched yet" : ((System.currentTimeMillis() - Remote.fetchedAt()) / 60000) + " min ago"));
        a.add(new Widgets.ActionRow("Fetch live config now", "See saved changes on this client straight away", "Fetch", false, () -> {
            Remote.refresh();
            s.toast("Fetching client.json...");
        }));
        a.end();
        release(s, b);
        l.join(a, b);
    }

    // ------------------------------------------------------------------ Release

    private static String relMain, relVersion = "", relLine = "", relStatus = "";
    private static final List<String> relNotes = new ArrayList<>();
    private static boolean relConfirm;

    /**
     * Publishes a release from the game: saves the version and release notes to main, then starts the repo's release
     * workflow, which builds the jar for every Minecraft version and publishes them together. Players on auto-update
     * get it when they next restart. Pressing Release (twice, to confirm) is the owner saying "release".
     */
    private static void release(MenuScreen s, Layout l) {
        l.card("Release", "publishes to every player");
        if (relMain == null) {
            l.add(new Widgets.Note(() -> "Publish what's on main as a GitHub release, built for every Minecraft version. Players on auto-update get it when they restart."));
            l.add(new Widgets.Button(() -> working ? "Loading..." : "Load release info", Theme.Icon.RESET, true, () -> !working, () -> {
                working = true;
                relStatus = "";
                run(() -> {
                    GitHubFiles.Text props = GitHubFiles.loadText("gradle.properties");
                    String v = modVersion(props.text());
                    Minecraft.getInstance().execute(() -> {
                        relMain = v;
                        relVersion = v == null ? "" : v.replaceFirst("-.*$", ""); // 1.3.7-beta.1 -> 1.3.7
                    });
                });
            }));
            if (!relStatus.isEmpty()) l.add(new Widgets.Note(() -> relStatus));
            l.end();
            return;
        }
        l.add(new Widgets.InfoRow("On main now", "The code that gets released: everything merged so far", () -> relMain));
        l.add(new Widgets.TextBox("staff.relVersion", "Version to release, like 1.3.7", () -> relVersion, v -> { relVersion = v.trim(); relConfirm = false; }, 24, Theme.Icon.PAGE));
        String latest = Updater.latest();
        if (latest != null && latest.replaceFirst("\\+.*$", "").equals(relVersion))
            l.add(new Widgets.Note(() -> relVersion + " is already released: releasing again only replaces its jars."));
        if (relVersion.contains("-")) l.add(new Widgets.Note(() -> "This is a beta version number. Players on auto-update will still get it."));
        l.add(new Widgets.Heading("Release notes", "one change per line, no names or PR numbers"));
        l.add(new Widgets.TextBox("staff.relLine", "Add a line, like: Mod Mode tags can have their own colour", () -> relLine, v -> relLine = v, 160, Theme.Icon.PAGE));
        l.row(new Widgets.Button(() -> "Add line", Theme.Icon.PAGE, false, () -> !relLine.isBlank(), () -> {
                    relNotes.add(relLine.trim().replaceFirst("^[-*] *", ""));
                    relLine = "";
                    relConfirm = false;
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Paste line", Theme.Icon.PAGE, false, () -> true, () -> {
                    relLine = Minecraft.getInstance().keyboardHandler.getClipboard().replace('\n', ' ').trim();
                    if (relLine.length() > 160) relLine = relLine.substring(0, 160);
                    s.requestRebuild();
                }));
        for (int i = 0; i < relNotes.size(); i++) {
            int k = i;
            l.add(new Widgets.ActionRow("- " + relNotes.get(i), "", "Remove", false, () -> {
                relNotes.remove(k);
                relConfirm = false;
                s.requestRebuild();
            }));
        }
        if (relNotes.isEmpty()) l.add(new Widgets.Note(() -> "No lines yet. With none, the notes already saved for this version on GitHub are used, if there are any."));
        l.add(new Widgets.Button(() -> working ? "Working..." : relConfirm ? "Sure? Release " + relVersion + " to every player" : "Release " + relVersion,
                Theme.Icon.PLAY, true, () -> !working && GitHubFiles.hasToken() && Updater.newer(relVersion, "0.0.1"), () -> {
            if (!relConfirm) { relConfirm = true; s.requestRebuild(); return; }
            relConfirm = false;
            publish(relVersion, List.copyOf(relNotes));
        }));
        if (!GitHubFiles.hasToken()) l.add(new Widgets.Note(() -> "Paste your GitHub token first. It also needs Actions: Read and write to start the release."));
        if (!relStatus.isEmpty()) l.add(new Widgets.Note(() -> relStatus));
        l.end();
    }

    private static String modVersion(String props) {
        if (props == null) return null;
        for (String line : props.split("\n")) {
            String t = line.trim();
            if (t.startsWith("mod_version=")) return t.substring("mod_version=".length()).trim();
        }
        return null;
    }

    private static void publish(String version, List<String> lines) {
        working = true;
        relStatus = "Releasing " + version + "...";
        run(() -> {
            // 1. the version on main
            GitHubFiles.Text props = GitHubFiles.loadText("gradle.properties");
            String onMain = modVersion(props.text());
            if (onMain == null) throw new IllegalStateException("couldn't find mod_version in gradle.properties");
            if (!onMain.equals(version)) {
                String text = props.text().replaceFirst("(?m)^mod_version=.*$", "mod_version=" + version);
                GitHubFiles.saveText("gradle.properties", text, props.sha(), "Vantage " + version + ": version");
            }
            // 2. the release notes (plain lines, no names or PR numbers)
            String path = ".github/release-notes/v" + version + ".md";
            GitHubFiles.Text old = GitHubFiles.loadText(path);
            if (!lines.isEmpty()) {
                StringBuilder md = new StringBuilder("Vantage " + version + " for Minecraft 26.2 and 1.21.11.\n\n");
                for (String line : lines) md.append("- ").append(line).append('\n');
                GitHubFiles.saveText(path, md.toString(), old.sha(), "Vantage " + version + ": release notes");
            } else if (old.text() == null) {
                throw new IllegalStateException("add at least one release notes line first");
            }
            // 3. build every Minecraft version and publish
            GitHubFiles.startRelease();
            Minecraft.getInstance().execute(() -> {
                relMain = version;
                relNotes.clear();
                relStatus = "Release started. Vantage " + version + " is on GitHub in about 3 minutes, and players get it when they restart.";
            });
        });
    }

    // ------------------------------------------------------------------ saving

    /** Moves a name to a role (null removes it from every role). Keeps every other key in roles.json. */
    private static void setRole(String name, Roles.Role role) {
        for (Roles.Role r : ROLES) {
            if (!(roles.get(r.key) instanceof JsonArray arr)) continue;
            JsonArray kept = new JsonArray();
            for (JsonElement n : arr) if (!n.isJsonPrimitive() || !n.getAsString().equalsIgnoreCase(name)) kept.add(n);
            roles.add(r.key, kept);
        }
        if (role != null) {
            JsonArray arr = roles.get(role.key) instanceof JsonArray x ? x : new JsonArray();
            arr.add(name);
            roles.add(role.key, arr);
        }
        rolesChanged = true;
    }

    private static void load() {
        working = true;
        status = "Loading from GitHub...";
        run(() -> {
            GitHubFiles.Loaded r = GitHubFiles.load("roles.json"), c = GitHubFiles.load("client.json");
            Minecraft.getInstance().execute(() -> {
                roles = r.json();
                rolesSha = r.sha();
                client = c.json();
                clientSha = c.sha();
                rolesChanged = clientChanged = false;
                editing = null;
                status = "Loaded. Edit, then Save to GitHub.";
            });
        });
    }

    private static void save() {
        working = true;
        status = "Saving to GitHub...";
        JsonObject r = rolesChanged ? roles.deepCopy() : null, c = clientChanged ? client.deepCopy() : null;
        String rs = rolesSha, cs = clientSha;
        run(() -> {
            String nr = r != null ? GitHubFiles.save("roles.json", r, rs, "Update roles from the Staff page") : rs;
            String nc = c != null ? GitHubFiles.save("client.json", c, cs, "Update client config from the Staff page") : cs;
            Minecraft.getInstance().execute(() -> {
                rolesSha = nr;
                clientSha = nc;
                if (r != null) { rolesChanged = false; Roles.useNow(r); }
                if (c != null) { clientChanged = false; Remote.use(c); }
                status = "Saved. Every Vantage player gets it within about 10 minutes.";
            });
        });
    }

    /** Runs GitHub work off the game thread, then rebuilds the menu if it's still open. */
    private static void run(ThrowingRunnable job) {
        Thread t = new Thread(() -> {
            try {
                job.run();
            } catch (Throwable e) {
                status = "Failed: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                relStatus = status;
            } finally {
                working = false;
                Minecraft.getInstance().execute(() -> { if (Mc.screen() instanceof MenuScreen ms) ms.requestRebuild(); });
            }
        }, "Vantage staff");
        t.setDaemon(true);
        t.start();
    }

    private interface ThrowingRunnable { void run() throws Exception; }
}

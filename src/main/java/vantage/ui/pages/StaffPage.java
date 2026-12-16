package vantage.ui.pages;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import vantage.badge.Roles;
import vantage.compat.Mc;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.config.Settings;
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

/**
 * Staff page, only in the sidebar for Vantage staff (roles.json). Staff get the Mod Mode switch. The owner also gets
 * live control of every Vantage client: roles and badges, announcements, and locking any setting for everyone, saved
 * straight to roles.json and client.json in the repo with the owner's own GitHub token.
 */
public final class StaffPage extends Page {
    private static final Roles.Role[] ROLES = Roles.Role.values();
    private static final String[] ROLE_NAMES = {"Owner", "Manager", "Dev", "Admin", "Mod", "Creator", "Member"};

    // what's loaded from GitHub and being edited (game thread, except where the worker hands results back)
    private static JsonObject roles, client;
    private static String rolesSha, clientSha;
    private static boolean rolesChanged, clientChanged;
    private static volatile boolean working;
    private static volatile String status = "";

    private static String addName = "", announce = "", lockQuery = "";
    private static int addRole = Roles.Role.MOD.ordinal();

    @Override public String title() { return "Staff"; }

    @Override public Theme.Icon icon() { return Theme.Icon.SHIELD; }

    @Override public String subtitle() {
        return owner() ? "Mod Mode and live control of every Vantage client" : "Mod Mode";
    }

    static boolean visible() { return Roles.isStaff(Roles.mine()); }

    private static boolean owner() { return Roles.mine() == Roles.Role.OWNER; }

    @Override public void build(MenuScreen s, Layout l) {
        Layout[] c = l.columns();
        Layout a = c[0], b = c[1];

        a.card("Mod Mode", "seen by every Vantage player");
        a.add(new Widgets.ActionRow("Mod Mode", "Shows MOD MODE above your name to Vantage players. Also /vantage modmode.",
                Prefs.Updates.MOD_MODE.on() ? "Turn off" : "Turn on", !Prefs.Updates.MOD_MODE.on(), () -> {
            ModMode.set(!Prefs.Updates.MOD_MODE.on());
            s.toast(Prefs.Updates.MOD_MODE.on() ? "Mod Mode on." : "Mod Mode off.");
            s.requestRebuild();
        }));
        a.add(new Widgets.Note(() -> "Others see it at their next check-in (within about two minutes). Only players listed as staff in roles.json can show it."));
        a.end();

        if (!owner()) {
            l.join(a, b);
            return;
        }

        a.card("GitHub", "owner only");
        a.add(new Widgets.InfoRow("Token", "A GitHub token that can write to " + Updater.REPO + ". Kept only on this PC.",
                () -> GitHubFiles.hasToken() ? "Saved" : "Not set", () -> GitHubFiles.hasToken() ? 0xFF55FF55 : Theme.DIM));
        a.row(new Widgets.Button("Paste token", Theme.Icon.KEYS, !GitHubFiles.hasToken(), () -> {
                    String t = Minecraft.getInstance().keyboardHandler.getClipboard().trim();
                    if (!t.startsWith("github_pat_") && !t.startsWith("ghp_")) { s.toast("Copy a GitHub token first (starts with github_pat_)."); return; }
                    try {
                        GitHubFiles.saveToken(t);
                        Minecraft.getInstance().keyboardHandler.setClipboard("");
                        s.toast("Token saved. Press Load to start editing.");
                    } catch (Exception e) {
                        s.toast("Couldn't save the token: " + e.getMessage());
                    }
                    s.requestRebuild();
                }),
                new Widgets.Button("Forget token", Theme.Icon.TRASH, false, () -> {
                    try { GitHubFiles.forgetToken(); } catch (Exception ignored) {}
                    s.toast("Token removed from this PC.");
                    s.requestRebuild();
                }));
        a.row(new Widgets.Button(() -> roles == null ? "Load from GitHub" : "Reload", Theme.Icon.RESET, roles == null,
                        () -> !working && GitHubFiles.hasToken(), StaffPage::load),
                new Widgets.Button(() -> "Save to GitHub" + (rolesChanged || clientChanged ? " *" : ""), Theme.Icon.PAGE, true,
                        () -> !working && (rolesChanged || clientChanged), StaffPage::save));
        a.add(new Widgets.Note(() -> status.isEmpty()
                ? "Make a fine-grained token on GitHub (Settings > Developer settings) with Contents: Read and write on " + Updater.REPO + " only, copy it, then press Paste token."
                : status));
        a.end();

        a.card("Updates", "every player");
        a.add(new Widgets.InfoRow("This client", "Players on auto-update get each release you publish when they next restart.",
                () -> vantage.Vantage.VERSION));
        a.add(new Widgets.ActionRow("Latest release", Updater.status(), "Check", false, () -> {
            Updater.checkNow();
            s.toast("Checking GitHub for the latest release...");
        }));
        a.end();

        if (roles == null) {
            b.card("Live control");
            b.add(new Widgets.Note(() -> "Load from GitHub to edit roles, announcements and setting locks. Changes reach every Vantage player within about 10 minutes, no new jar needed."));
            b.end();
            l.join(a, b);
            return;
        }

        // roles and badges
        b.card("Roles & badges", "roles.json");
        b.add(new Widgets.TextBox("staff.addName", "Player name", () -> addName, v -> addName = v.trim(), 16, Theme.Icon.PEOPLE));
        b.add(new Widgets.Chips(ROLE_NAMES, () -> addRole, i -> { addRole = i; s.requestRebuild(); }));
        b.add(new Widgets.Button(() -> addName.isEmpty() ? "Type a name to add" : "Make " + addName + " " + ROLE_NAMES[addRole],
                Theme.Icon.PEOPLE, true, () -> !addName.isEmpty(), () -> {
            setRole(addName, ROLES[addRole]);
            s.toast(addName + " is now " + ROLE_NAMES[addRole] + " (not saved yet).");
            addName = "";
            s.requestRebuild();
        }));
        for (Roles.Role r : ROLES) {
            if (!(roles.get(r.key) instanceof JsonArray arr)) continue;
            for (JsonElement n : arr) {
                if (!n.isJsonPrimitive()) continue;
                String name = n.getAsString();
                b.add(new Widgets.ActionRow(name, ROLE_NAMES[r.ordinal()], "Remove", false, () -> {
                    setRole(name, null);
                    s.toast(name + " removed (not saved yet).");
                    s.requestRebuild();
                }));
            }
        }
        b.end();

        // announcement
        b.card("Announcement", "client.json");
        String now = Remote.announcement();
        b.add(new Widgets.Note(() -> now == null ? "No announcement right now." : "Now: " + now));
        b.add(new Widgets.TextBox("staff.announce", "Type a message, or paste one", () -> announce, v -> announce = v, 240, Theme.Icon.PAGE));
        b.row(new Widgets.Button("Paste", Theme.Icon.PAGE, false, () -> {
                    announce = Minecraft.getInstance().keyboardHandler.getClipboard().replace('\n', ' ').trim();
                    if (announce.length() > 240) announce = announce.substring(0, 240);
                    s.requestRebuild();
                }),
                new Widgets.Button(() -> "Post", Theme.Icon.PLAY, true, () -> !announce.isBlank(), () -> {
                    JsonObject an = new JsonObject();
                    an.addProperty("id", String.valueOf(System.currentTimeMillis()));
                    an.addProperty("text", announce.trim());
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
        b.end();

        // setting locks
        l.join(a, b);
        l.card("Lock a setting for everyone", "client.json");
        l.add(new Widgets.Note(() -> "Set it how you want on your own client first, then lock it: every Vantage player gets your value and can't change it until you unlock it. Use it to switch off a feature that's broken. Auto-update can't be locked."));
        l.add(new Widgets.TextBox("staff.lockQuery", "Find a setting", () -> lockQuery, v -> { lockQuery = v; s.requestRebuild(); }, 32, Theme.Icon.SEARCH));
        JsonObject locks = client.get("locks") instanceof JsonObject o ? o : new JsonObject();
        for (Option<?> o : matches()) {
            boolean locked = locks.has(o.id);
            l.add(new Widgets.ActionRow(o.label, locked ? "Locked at " + locks.get(o.id) : "Yours: " + Widgets.shown(o),
                    locked ? "Unlock" : "Lock", !locked, () -> {
                JsonObject lk = client.get("locks") instanceof JsonObject x ? x : new JsonObject();
                if (lk.has(o.id)) lk.remove(o.id);
                else lk.add(o.id, o.toJson());
                if (lk.size() == 0) client.remove("locks"); else client.add("locks", lk);
                clientChanged = true;
                s.requestRebuild();
            }));
        }
        if (lockQuery.isBlank()) {
            for (var e : locks.entrySet()) {
                l.add(new Widgets.ActionRow(label(e.getKey()), "Locked at " + e.getValue(), "Unlock", false, () -> {
                    locks.remove(e.getKey());
                    if (locks.size() == 0) client.remove("locks"); else client.add("locks", locks);
                    clientChanged = true;
                    s.requestRebuild();
                }));
            }
        }
        l.end();
    }

    private static String label(String id) {
        for (Option<?> o : Settings.all()) if (o.id.equals(id)) return o.label.isEmpty() ? id : o.label;
        return id;
    }

    /** Settings that match the search (up to 10). Hidden ones, auto-update and Mod Mode are left out. */
    private static List<Option<?>> matches() {
        List<Option<?>> out = new ArrayList<>();
        String q = lockQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return out;
        for (Option<?> o : Settings.all()) {
            if (o.label.isEmpty() || o == Prefs.Updates.AUTO_UPDATE || o == Prefs.Updates.MOD_MODE) continue;
            if (o.label.toLowerCase(Locale.ROOT).contains(q) || o.id.toLowerCase(Locale.ROOT).contains(q)) out.add(o);
            if (out.size() >= 10) break;
        }
        return out;
    }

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
                status = "Loaded. Edit below, then Save to GitHub.";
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

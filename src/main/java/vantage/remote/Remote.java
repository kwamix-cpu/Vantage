package vantage.remote;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import vantage.Vantage;
import vantage.compat.Mc;
import vantage.config.Option;
import vantage.config.Prefs;
import vantage.config.Settings;
import vantage.config.TextOption;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Live control of every Vantage client from client.json on the main branch of the Vantage repo, so the owner can
 * change things without a new jar. Only whoever can push to the repo can change it (the in-game Staff page does that
 * with the owner's GitHub token). It can:
 * <ul>
 *   <li>lock any setting for everyone ("locks"), e.g. turn a broken feature off. Only values the setting already
 *       offers can be locked, the same as picking them in the menu. Each lock is either a plain value, or
 *       {"value": v, "mode": "lock"|"default", "mc": ["26.2"], "who": "everyone"|"players", "below": "1.3.7",
 *       "until": epoch ms, "note": "why"}: "default" only changes the setting for players who never changed it,
 *       "players" leaves staff out, "below" only reaches older Vantage versions, and "until" makes it expire.</li>
 *   <li>edit the menu itself ("menu": new words, order and hidden pages, cards and HUD tiles; see MenuEdits).</li>
 *   <li>post an announcement ("announcement": {"id", "text", "style": "chat"|"screen", "until", "mc"}), shown once.</li>
 *   <li>ask old clients to update ("min_version": "1.3.6", "min_text": "...").</li>
 * </ul>
 */
public final class Remote {
    private Remote() {}

    public static final String URL = "https://raw.githubusercontent.com/" + Updater.REPO + "/main/client.json";

    /** The last announcement you were shown, so each one shows once. Not on any page. */
    private static final TextOption SEEN = new TextOption("updates.seenAnnouncement", "", "", "");

    /** The last client.json read (fetched, or saved from the Staff page), or an empty object. */
    private static volatile JsonObject current = new JsonObject();
    /** Waiting to be applied on the game thread. */
    private static volatile JsonObject pending;
    private static volatile long fetchedAt;

    public static JsonObject current() { return current.deepCopy(); }

    public static long fetchedAt() { return fetchedAt; }

    public static void init() {
        ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Vantage remote config");
            t.setDaemon(true);
            return t;
        });
        ex.scheduleWithFixedDelay(Remote::fetch, 2, 5 * 60, TimeUnit.SECONDS);
    }

    /** Fetch again now (after the Staff page saved, say). */
    public static void refresh() {
        Thread t = new Thread(Remote::fetch, "Vantage remote config");
        t.setDaemon(true);
        t.start();
    }

    /** One client for every fetch: each new one starts its own threads, which then hang around until collected. */
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private static void fetch() {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(URL + "?t=" + System.currentTimeMillis() / 60000))
                    .timeout(Duration.ofSeconds(15)).header("User-Agent", "Vantage").GET().build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 404) { use(new JsonObject()); return; } // no client.json: nothing locked
            if (res.statusCode() != 200) return;
            JsonElement j = JsonParser.parseString(res.body());
            if (j.isJsonObject()) use(j.getAsJsonObject());
        } catch (Throwable t) {
            Vantage.LOG.debug("couldn't fetch Vantage's client.json, keeping the last one", t);
        }
    }

    /** Takes a new client.json; applied on the next game tick. */
    public static void use(JsonObject j) {
        fetchedAt = System.currentTimeMillis();
        pending = j;
    }

    private static long appliedAt;

    /** Game thread, every tick. */
    public static void tick(Minecraft mc) {
        JsonObject j = pending;
        long now = System.currentTimeMillis();
        if (j != null) {
            pending = null;
            current = j;
            applyLocks(j);
            vantage.ui.MenuEdits.useLive(j.get("menu"));
            appliedAt = now;
        } else if (now - appliedAt > 30_000) {
            applyLocks(current); // locks with an end time run out, and your role can change
            appliedAt = now;
        }
        announce(mc);
        minVersion(mc);
    }

    /** One lock, however it was written. */
    public record Lock(JsonElement value, boolean soft, java.util.List<String> mc, boolean playersOnly, String below,
                       long until, String note) {
        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.add("value", value);
            if (soft) o.addProperty("mode", "default");
            if (!mc.isEmpty()) {
                com.google.gson.JsonArray a = new com.google.gson.JsonArray();
                mc.forEach(a::add);
                o.add("mc", a);
            }
            if (playersOnly) o.addProperty("who", "players");
            if (below != null) o.addProperty("below", below);
            if (until > 0) o.addProperty("until", until);
            if (note != null) o.addProperty("note", note);
            return o;
        }

        /** Whether it reaches this client right now. */
        public boolean applies() {
            if (until > 0 && System.currentTimeMillis() > until) return false;
            if (!mc.isEmpty() && !mc.contains(Updater.mcBuild())) return false;
            if (below != null && !Updater.newer(below, Vantage.VERSION)) return false;
            return !playersOnly || !vantage.badge.Roles.isStaff(vantage.badge.Roles.mine());
        }

        public static Lock parse(JsonElement e) {
            if (e == null || e.isJsonNull()) return null;
            if (!(e instanceof JsonObject o)) return new Lock(e, false, java.util.List.of(), false, null, 0, null);
            if (!o.has("value")) return null;
            java.util.List<String> mc = new java.util.ArrayList<>();
            if (o.get("mc") instanceof com.google.gson.JsonArray a) for (JsonElement m : a) if (m.isJsonPrimitive()) mc.add(m.getAsString());
            long until = o.get("until") instanceof JsonElement u && u.isJsonPrimitive() ? u.getAsLong() : 0;
            return new Lock(o.get("value"), "default".equals(str(o, "mode")), mc, "players".equals(str(o, "who")),
                    str(o, "below"), until, str(o, "note"));
        }
    }

    static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        if (e == null || !e.isJsonPrimitive()) return null;
        String s = e.getAsString().trim();
        return s.isEmpty() ? null : s;
    }

    private static void applyLocks(JsonObject j) {
        JsonObject locks = j.get("locks") instanceof JsonObject o ? o : new JsonObject();
        for (Option<?> o : Settings.all()) {
            if (o == SEEN || o == Prefs.Updates.AUTO_UPDATE) continue; // never lock anyone out of turning updates off
            Lock l = null;
            try {
                l = Lock.parse(locks.get(o.id));
            } catch (Throwable t) {
                Vantage.LOG.debug("bad lock for {}", o.id, t);
            }
            boolean was = o.locked();
            if (l == null || !l.applies()) o.lock(null, false, null);
            else o.lock(l.value(), l.soft(), l.note());
            if (was != o.locked()) Settings.markDirty();
        }
    }

    /** The announcement's text, or null for none. */
    public static String announcement() {
        if (!(current.get("announcement") instanceof JsonObject a)) return null;
        JsonElement t = a.get("text");
        if (t == null || !t.isJsonPrimitive()) return null;
        String s = t.getAsString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String announcementId() {
        if (!(current.get("announcement") instanceof JsonObject a)) return "";
        JsonElement id = a.get("id");
        return id != null && id.isJsonPrimitive() ? id.getAsString() : String.valueOf(announcement());
    }

    private static void announce(Minecraft mc) {
        if (mc.player == null || !Prefs.Updates.ANNOUNCEMENTS.on()) return;
        String text = announcement();
        if (text == null || !(current.get("announcement") instanceof JsonObject a)) return;
        String id = announcementId();
        if (id.equals(SEEN.get())) return;
        // expired, or for another Minecraft version: never shown
        if (a.get("until") instanceof JsonElement u && u.isJsonPrimitive() && u.getAsLong() > 0 && System.currentTimeMillis() > u.getAsLong()) return;
        if (a.get("mc") instanceof com.google.gson.JsonArray ma && !ma.isEmpty()) {
            boolean mine = false;
            for (JsonElement m : ma) if (m.isJsonPrimitive() && m.getAsString().equals(Updater.mcBuild())) mine = true;
            if (!mine) return;
        }
        SEEN.set(id);
        Mc.chat(Component.literal("§5[Vantage] §d§lNews§r§f " + text));
        if ("screen".equals(str(a, "style"))) {
            Mc.title(Component.literal("Vantage").withStyle(st -> st.withColor(0x22C3E6).withBold(true)), Component.literal(text));
        }
    }

    private static String toldMin;
    /** The min_version last compared with this version, and whether this version is older: compared once, not every tick. */
    private static String checkedMin;
    private static boolean belowMin;

    /** Clients older than "min_version" are asked to update once per version, and checked for one straight away. */
    private static void minVersion(Minecraft mc) {
        if (mc.player == null) return;
        String min = str(current, "min_version");
        if (min == null || min.equals(toldMin)) return;
        if (!min.equals(checkedMin)) {
            checkedMin = min;
            belowMin = Updater.newer(min, Vantage.VERSION);
        }
        if (!belowMin) return;
        toldMin = min;
        String why = str(current, "min_text");
        Mc.chat(Component.literal("§5[Vantage] §cThis Vantage is out of date. §f"
                + (why != null ? why : "Please update to " + min + " or newer.")
                + (Prefs.Updates.AUTO_UPDATE.i() != 2 ? " Type /vantage update." : "")));
        if (Prefs.Updates.AUTO_UPDATE.i() == 0) Updater.checkNow();
    }

    /** Every locked setting and the value it's locked to. */
    public static Map<String, JsonElement> locks() {
        Map<String, JsonElement> out = new java.util.TreeMap<>();
        if (current.get("locks") instanceof JsonObject o) for (var e : o.entrySet()) out.put(e.getKey(), e.getValue());
        return out;
    }
}

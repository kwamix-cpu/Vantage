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
 *   <li>lock any setting to a value for everyone ("locks": {"option.id": value}), e.g. turn a broken feature off.
 *       Only values the setting already offers can be locked, the same as picking them in the menu.</li>
 *   <li>post an announcement shown once in chat ("announcement": {"id": "...", "text": "..."}).</li>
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

    private static void fetch() {
        try {
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(URL + "?t=" + System.currentTimeMillis() / 60000))
                    .timeout(Duration.ofSeconds(15)).header("User-Agent", "Vantage").GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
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

    /** Game thread, every tick. */
    public static void tick(Minecraft mc) {
        JsonObject j = pending;
        if (j != null) {
            pending = null;
            current = j;
            applyLocks(j);
        }
        announce(mc);
    }

    private static void applyLocks(JsonObject j) {
        JsonObject locks = j.get("locks") instanceof JsonObject o ? o : new JsonObject();
        for (Option<?> o : Settings.all()) {
            if (o == SEEN || o == Prefs.Updates.AUTO_UPDATE) continue; // never lock anyone out of turning updates off
            JsonElement v = locks.get(o.id);
            boolean was = o.locked();
            o.lock(v);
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
        if (text == null) return;
        String id = announcementId();
        if (id.equals(SEEN.get())) return;
        SEEN.set(id);
        Mc.chat(Component.literal("§5[Vantage] §d§lNews§r§f " + text));
    }

    /** Every locked setting and the value it's locked to. */
    public static Map<String, JsonElement> locks() {
        Map<String, JsonElement> out = new java.util.TreeMap<>();
        if (current.get("locks") instanceof JsonObject o) for (var e : o.entrySet()) out.put(e.getKey(), e.getValue());
        return out;
    }
}

package vantage.badge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import vantage.Vantage;
import vantage.config.Prefs;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Checks in with the Vantage check-in server (presence/ in the repo) so other Vantage players see your grey logo,
 * and learns which players on your tab list run Vantage. Sends Minecraft UUIDs only. The server's address comes
 * from "presence" in roles.json; with none set, nothing is sent.
 */
public final class Presence {
    private Presence() {}

    private static final long EVERY_MS = 3 * 60 * 1000;   // the server forgets you after 6 minutes
    private static final long NEW_PLAYER_MS = 20 * 1000;  // someone new on the tab list: ask again, at most this often
    private static final int MAX_SEE = 300;

    private static volatile Set<UUID> online = Set.of();
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static long lastSync;
    private static Set<UUID> lastAsked = Set.of();
    private static Object lastConnection;
    private static HttpClient http;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                tick(mc);
            } catch (Throwable t) {
                Vantage.LOG.debug("Vantage check-in failed", t);
            }
        });
    }

    /** True if this player checked in from Vantage recently. */
    public static boolean isOnline(UUID id) {
        return id != null && online.contains(id);
    }

    private static void tick(Minecraft mc) {
        ClientPacketListener conn = mc.getConnection();
        String url = Roles.presenceUrl();
        if (conn == null || mc.player == null || url == null || !Prefs.Tweaks.CHECK_IN.on()) {
            if (conn != lastConnection) { online = Set.of(); lastAsked = Set.of(); lastConnection = conn; }
            return;
        }
        if (conn != lastConnection) { online = Set.of(); lastAsked = Set.of(); lastSync = 0; lastConnection = conn; }

        Set<UUID> see = new HashSet<>();
        for (PlayerInfo info : conn.getOnlinePlayers()) {
            if (see.size() >= MAX_SEE) break;
            UUID id = info.getProfile().id();
            if (id != null) see.add(id);
        }
        long now = System.currentTimeMillis();
        boolean due = now - lastSync >= EVERY_MS;
        boolean newcomer = now - lastSync >= NEW_PLAYER_MS && !lastAsked.containsAll(see);
        if (!due && !newcomer) return;
        if (!busy.compareAndSet(false, true)) return;
        lastSync = now;
        lastAsked = see;
        UUID me = mc.player.getUUID();
        Thread t = new Thread(() -> {
            try {
                sync(url, me, see);
            } catch (Throwable e) {
                Vantage.LOG.debug("Vantage check-in failed", e);
            } finally {
                busy.set(false);
            }
        }, "Vantage check-in");
        t.setDaemon(true);
        t.start();
    }

    private static void sync(String url, UUID me, Set<UUID> see) throws Exception {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JsonObject body = new JsonObject();
        body.addProperty("me", hex(me));
        JsonArray arr = new JsonArray();
        for (UUID id : see) arr.add(hex(id));
        body.add("see", arr);
        String base = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/sync")).timeout(Duration.ofSeconds(15))
                .header("content-type", "application/json").header("User-Agent", "Vantage")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) return;
        JsonElement j = JsonParser.parseString(res.body());
        if (!j.isJsonObject() || !j.getAsJsonObject().has("online")) return;
        Set<UUID> got = new HashSet<>();
        for (JsonElement e : j.getAsJsonObject().getAsJsonArray("online")) {
            UUID id = parse(e.getAsString());
            if (id != null) got.add(id);
        }
        online = Set.copyOf(got);
    }

    private static String hex(UUID id) {
        return id.toString().replace("-", "");
    }

    private static UUID parse(String s) {
        if (s == null || s.length() != 32) return null;
        try {
            return new UUID(Long.parseUnsignedLong(s.substring(0, 16), 16), Long.parseUnsignedLong(s.substring(16), 16));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

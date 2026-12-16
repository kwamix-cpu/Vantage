package vantage.badge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import vantage.Vantage;
import vantage.config.Prefs;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Checks in with the Vantage check-in server (presence/ in the repo) so other Vantage players see your grey logo,
 * and learns which players around you run Vantage. Sends Minecraft UUIDs only. The server's address comes
 * from "presence" in roles.json; with none set, nothing is sent.
 */
public final class Presence {
    private Presence() {}

    private static final long EVERY_MS = 2 * 60 * 1000;  // heartbeat; the server forgets you after 6 minutes
    private static final long MIN_GAP_MS = 10 * 1000;    // never ask more often than this
    private static final long RETRY_MS = 30 * 1000;      // someone new nearby who isn't on Vantage yet: ask again...
    private static final int MAX_ASKS = 3;               // ...this many times in all, then wait for the heartbeat
    private static final int MAX_SEE = 300;

    private static volatile Set<UUID> online = Set.of();
    /** Players the server says have Mod Mode on (only shown for staff; see {@link vantage.remote.ModMode}). */
    private static volatile Set<UUID> mods = Set.of();
    /** When the server last said each player was on Vantage. A player stays shown for {@link #KEEP_MS} after that, so
     *  one answer that leaves them out (a server restart, a missed heartbeat) doesn't make their logo blink off. */
    private static final Map<UUID, Long> seenAt = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long KEEP_MS = 6 * 60 * 1000;
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static long lastSync;
    /** Per nearby player: how many times we asked, and when to ask next. Reset on every new connection. */
    private static final Map<UUID, long[]> asks = new HashMap<>();
    private static Object lastConnection;
    private static HttpClient http;
    private static int ticks = 20;

    // for /vantage checkin
    private static volatile String lastResult = "not yet";
    private static volatile long lastResultAt;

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
    /** Everyone the check-in server says runs Vantage right now. */
    public static Set<UUID> onlineIds() {
        return online;
    }

    public static boolean isMod(UUID id) {
        return id != null && mods.contains(id);
    }

    /** Check in at the next second instead of waiting for the heartbeat (Mod Mode was switched). */
    public static void soon() {
        lastSync = 0;
    }

    public static boolean isOnline(UUID id) {
        return id != null && online.contains(id);
    }

    /** One line for /vantage checkin. */
    public static String status() {
        String url = Roles.presenceUrl();
        if (url == null) return "No check-in server set in roles.json yet.";
        if (!Prefs.Tweaks.CHECK_IN.on()) return "Check-in is off (Nametags page).";
        String when = lastResultAt == 0 ? "" : " " + ((System.currentTimeMillis() - lastResultAt) / 1000) + "s ago";
        return "Server " + url + ". Last check-in" + when + ": " + lastResult + ". Vantage players seen: " + online.size() + ".";
    }

    private static void reset() {
        online = Set.of();
        mods = Set.of();
        seenAt.clear();
        TierTags.clear();
        asks.clear();
        lastSync = 0;
        ticks = 20;
    }

    private static void tick(Minecraft mc) {
        ClientPacketListener conn = mc.getConnection();
        String url = Roles.presenceUrl();
        if (conn != lastConnection) { reset(); lastConnection = conn; }
        if (conn == null || mc.player == null || mc.level == null || url == null || !Prefs.Tweaks.CHECK_IN.on()) return;
        // every timer here is in seconds: looking at the players around you once a second is plenty
        if (++ticks < 20) return;
        ticks = 0;

        long now = System.currentTimeMillis();
        UUID me = mc.player.getUUID();
        Set<UUID> near = new HashSet<>();
        boolean someoneDue = false;
        for (net.minecraft.world.entity.player.Player p : mc.level.players()) {
            if (near.size() >= MAX_SEE) break;
            UUID id = p.getUUID();
            if (id.equals(me)) continue;
            near.add(id);
            long[] a = asks.computeIfAbsent(id, k -> new long[] {0, now});
            if (a[0] < MAX_ASKS && now >= a[1] && !online.contains(id)) someoneDue = true;
        }
        boolean heartbeat = now - lastSync >= EVERY_MS;
        boolean due = heartbeat || (someoneDue && now - lastSync >= MIN_GAP_MS);
        if (!due || !busy.compareAndSet(false, true)) return;
        lastSync = now;
        for (UUID id : near) {
            long[] a = asks.get(id);
            if (a != null && now >= a[1]) { a[0]++; a[1] = now + RETRY_MS; }
        }
        if (asks.size() > 2000) asks.keySet().retainAll(near);
        // the heartbeat also asks about everyone on the tab list, for the tab list badges
        Set<UUID> see = new HashSet<>(near);
        if (heartbeat) {
            for (net.minecraft.client.multiplayer.PlayerInfo info : conn.getOnlinePlayers()) {
                if (see.size() >= MAX_SEE) break;
                UUID id = info.getProfile().id();
                if (id != null && !id.equals(me)) see.add(id);
            }
        } else {
            see.addAll(online); // keep the ones we already know
        }
        // your own skill tiers go with the check-in, so other Vantage players can show your tier
        JsonObject rank = Prefs.Tweaks.SHARE_TIER.on() ? TierTags.mineJson() : null;
        boolean mod = vantage.remote.ModMode.active();
        Thread t = new Thread(() -> {
            try {
                sync(url, me, see, rank, mod);
            } catch (Throwable e) {
                lastResult = "failed (" + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()) + ")";
                lastResultAt = System.currentTimeMillis();
                Vantage.LOG.debug("Vantage check-in failed", e);
            } finally {
                busy.set(false);
            }
        }, "Vantage check-in");
        t.setDaemon(true);
        t.start();
    }

    private static void sync(String url, UUID me, Set<UUID> see, JsonObject rank, boolean mod) throws Exception {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JsonObject body = new JsonObject();
        body.addProperty("me", hex(me));
        JsonArray arr = new JsonArray();
        for (UUID id : see) arr.add(hex(id));
        body.add("see", arr);
        if (rank != null) body.add("rank", rank);
        if (mod) body.addProperty("mod", true);
        String base = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        HttpRequest req = HttpRequest.newBuilder(URI.create(base + "/sync")).timeout(Duration.ofSeconds(15))
                .header("content-type", "application/json").header("User-Agent", "Vantage")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        lastResultAt = System.currentTimeMillis();
        if (res.statusCode() != 200) { lastResult = "HTTP " + res.statusCode(); return; }
        JsonElement j = JsonParser.parseString(res.body());
        if (!j.isJsonObject() || !j.getAsJsonObject().has("online")) return;
        Set<UUID> got = new HashSet<>();
        for (JsonElement e : j.getAsJsonObject().getAsJsonArray("online")) {
            UUID id = parse(e.getAsString());
            if (id != null) got.add(id);
        }
        long now = System.currentTimeMillis();
        for (UUID id : got) seenAt.put(id, now);
        seenAt.values().removeIf(t -> now - t > KEEP_MS);
        online = Set.copyOf(seenAt.keySet());
        Set<UUID> m = new HashSet<>();
        if (j.getAsJsonObject().get("mods") instanceof JsonArray ma) {
            for (JsonElement e : ma) {
                UUID id = e.isJsonPrimitive() ? parse(e.getAsString()) : null;
                if (id != null) m.add(id);
            }
        }
        mods = Set.copyOf(m);
        if (j.getAsJsonObject().get("tiers") instanceof JsonElement tj && tj.isJsonObject()) TierTags.read(tj.getAsJsonObject(), online);
        lastResult = "ok";
    }

    private static String hex(UUID id) {
        return id.toString().replace("-", "");
    }

    static UUID parseId(String s) { return parse(s); }

    private static UUID parse(String s) {
        if (s == null || s.length() != 32) return null;
        try {
            return new UUID(Long.parseUnsignedLong(s.substring(0, 16), 16), Long.parseUnsignedLong(s.substring(16), 16));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

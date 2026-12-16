package vantage.badge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import vantage.Vantage;
import vantage.config.Prefs;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The Vantage logo next to a player's nametag, coloured by their role. Roles are handed out by in-game name in
 * roles.json on the main branch of the Vantage repo, so only whoever controls the repo can give anyone a colour.
 * You always see your own badge (grey unless you're listed); anyone listed shows their colour to every Vantage user,
 * and other Vantage players show grey once they check in with the server (see {@link Presence}).
 */
public final class Roles {
    private Roles() {}

    /** Every role, highest first. Colours are the text colours the white logo is tinted with. */
    public enum Role {
        OWNER("owner", 0xAA0000),     // dark red
        MANAGER("manager", 0xAA55FF), // purple
        DEV("dev", 0x55AAFF),         // light blue
        ADMIN("admin", 0xFF5555),     // light red
        MOD("mod", 0x55FF55),         // green
        CREATOR("creator", 0xFFFF55), // yellow: famous players and content creators
        MEMBER("member", 0xAAAAAA);   // grey: everyone else on Vantage

        public final String key;
        public final int color;

        Role(String key, int color) {
            this.key = key;
            this.color = color;
        }
    }

    public static final String URL = "https://raw.githubusercontent.com/kwamix-cpu/vantage/main/roles.json";
    private static final FontDescription FONT = new FontDescription.Resource(Identifier.fromNamespaceAndPath("vantage", "badge"));
    private static final String GLYPH = "";

    /** Lower-case in-game name to role. Swapped whole, so the render thread never sees half a list. */
    private static volatile Map<String, Role> byName = Map.of();
    /** The check-in server's address ("presence" in roles.json), or null for none. */
    private static volatile String presence;

    public static String presenceUrl() { return presence; }

    /** A staff member's own Mod Mode tag ("modmode" in roles.json): its text and colour (-1 for their role colour). */
    public record ModTag(String text, int color) {}

    /** Lower-case name to their Mod Mode tag style. Swapped whole. */
    private static volatile Map<String, ModTag> modTags = Map.of();

    /** This player's own Mod Mode tag style, or null for the standard MOD MODE. */
    public static ModTag modTag(String name) {
        return name == null ? null : modTags.get(name); // case-insensitive map: no lower-case copy every frame
    }

    public static void init() {
        load(bundled());
        Presence.init();
        ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Vantage roles");
            t.setDaemon(true);
            return t;
        });
        ex.scheduleWithFixedDelay(Roles::fetch, 0, 10, TimeUnit.MINUTES);
    }

    /** Staff roles: owner, manager, dev, admin and mod. They can turn on Mod Mode. */
    public static boolean isStaff(Role r) {
        return r != null && r.ordinal() <= Role.MOD.ordinal();
    }

    /** Your own role from roles.json by your signed-in name (works on the title screen too), or null when you're not listed. */
    public static Role mine() {
        Minecraft mc = Minecraft.getInstance();
        String n = mc.player != null ? mc.player.getName().getString() : mc.getUser().getName();
        return n == null ? null : byName.get(n);
    }

    /** The role a name is listed under in roles.json, or null. */
    public static Role listed(String name) {
        return name == null ? null : byName.get(name);
    }

    /** Use a roles.json the Staff page just saved, without waiting for the next fetch. */
    public static void useNow(JsonElement json) { load(json); }

        /** The role a player shows, or null for no badge. */
    public static Role roleOf(Player p) {
        return roleOf(p.getUUID(), p.getName().getString());
    }

    public static Role roleOf(java.util.UUID id, String name) {
        Role r = name == null ? null : byName.get(name); // case-insensitive map: no lower-case copy every frame
        if (r != null) return r;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(id)) return Role.MEMBER;
        return Presence.isOnline(id) ? Role.MEMBER : null;
    }

    /** A tab list entry with the logo before the name (after any rank prefix the server puts there). */
    public static Component decorateTab(net.minecraft.client.multiplayer.PlayerInfo info, Component shown) {
        if (shown == null || info == null || !Prefs.Tweaks.ROLE_BADGES.on() || !Prefs.Tweaks.TAB_BADGES.on()) return shown;
        var profile = info.getProfile();
        if (profile == null) return shown;
        Role r = roleOf(profile.id(), profile.name());
        // the tab list asks for every name every frame while it's open: build each decorated name once
        Component own = label(r, profile.id());
        Deco d = tabDeco.get(info);
        long ver = textNamesVersion();
        if (d != null && d.ver == ver && d.stamp == own && (d.key == shown || d.key.equals(shown))) return d.out;
        Component use = own;
        if (use == null) {
            // Many servers fill the tab list with their own entries (custom layouts): the entry isn't the player,
            // its text just shows their name. Look for a Vantage player's name in it.
            String lower = shown.getString().toLowerCase(Locale.ROOT);
            for (Map.Entry<String, Named> e : textNames.entrySet()) {
                if (ServerTags.indexOfName(lower, e.getKey()) >= 0) { use = label(e.getValue().role, e.getValue().id); break; }
            }
        }
        // 1.3.6-beta.23: the logo leads the whole entry, in front of any server rank, so it lines up for everyone
        Component out = use == null ? shown : Component.empty().append(use).append(shown);
        if (tabDeco.size() > 2048) tabDeco.clear();
        tabDeco.put(info, new Deco(shown, own, ver, out));
        return out;
    }

    /** A decorated name, kept while what it was built from stays the same. Render thread only. */
    private record Deco(Object key, Object stamp, long ver, Component out) {}

    /** A name that should show a logo: its role, and the player's UUID when we know it (for their tier). */
    private record Named(Role role, java.util.UUID id) {}

    /** Lower-case names of everyone who should show a logo (you, listed roles, checked-in players), rebuilt each second. */
    private static Map<String, Named> textNames = Map.of();
    private static long textNamesAt;
    private static long textNamesVer;

    private static long textNamesVersion() {
        long now = System.currentTimeMillis();
        if (now - textNamesAt < 1000) return textNamesVer;
        textNamesAt = now;
        Map<String, Named> m = new java.util.HashMap<>();
        byName.forEach((n, r) -> m.put(n.toLowerCase(Locale.ROOT), new Named(r, null)));
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            String me = mc.player.getName().getString().toLowerCase(Locale.ROOT);
            Named listed = m.get(me);
            m.put(me, new Named(listed != null ? listed.role : Role.MEMBER, mc.player.getUUID()));
        }
        var conn = mc.getConnection();
        for (java.util.UUID id : Presence.onlineIds()) {
            String n = null;
            if (conn != null) {
                var pi = conn.getPlayerInfo(id);
                if (pi != null && pi.getProfile() != null) n = pi.getProfile().name();
            }
            if (n == null && mc.level != null) {
                var pl = mc.level.getPlayerByUUID(id);
                if (pl != null) n = pl.getName().getString();
            }
            if (n != null && !n.isEmpty()) {
                String key = n.toLowerCase(Locale.ROOT);
                Named listed = m.get(key);
                m.put(key, new Named(listed != null ? listed.role : Role.MEMBER, id));
            }
        }
        if (!m.equals(textNames)) {
            textNames = Map.copyOf(m);
            textNamesVer++;
        }
        return textNamesVer;
    }
    private static final Map<Object, Deco> tabDeco = new java.util.WeakHashMap<>();
    private static final Map<Object, Deco> tagDeco = new java.util.WeakHashMap<>();
    private static final Component[] BADGES = new Component[Role.values().length];

    /**
     * Built labels: one map per role, tier colours and separator, keyed by tier ("" for none). Asked for every player's
     * nametag every frame, so finding one builds no key text (1.3.7-beta.4: the key string was made every call).
     */
    @SuppressWarnings("unchecked")
    private static final Map<String, Component>[] LABELS = new Map[Role.values().length * 64];

    /**
     * What goes before a Vantage player's name: the logo in their role colour, then their tier like "HT3 | " when
     * they share one (see {@link TierTags}). The same object comes back while nothing changes, so callers can cache.
     * Null for no role.
     */
    public static Component label(Role r, java.util.UUID id) {
        return r == null ? null : label(r, TierTags.shown(id));
    }

    /** The logo and, when given, a tier: "logo HT3 | ". */
    public static Component label(Role r, String tier) {
        if (r == null) return null;
        int colors = Prefs.Tweaks.TIER_COLORS.i(), sep = Prefs.Tweaks.TIER_SEPARATOR.i();
        int slot = r.ordinal() * 64 + (colors & 7) * 8 + (sep & 7);
        Map<String, Component> built = LABELS[slot];
        if (built == null) LABELS[slot] = built = new java.util.concurrent.ConcurrentHashMap<>();
        String key = tier == null ? "" : tier;
        Component c = built.get(key);
        if (c != null) return c;
        net.minecraft.network.chat.MutableComponent m = Component.empty().append(badge(r)).append(" ");
        if (tier != null) {
            int col = colors == 1 ? r.color : colors == 2 ? 0xFFFFFF : TierTags.color(tier);
            Style ts = Style.EMPTY.withColor(col), gray = Style.EMPTY.withColor(0xAAAAAA);
            switch (sep) {
                case 1 -> m.append(Component.literal(tier).withStyle(ts)).append(Component.literal(" \u2022 ").withStyle(gray));
                case 2 -> m.append(Component.literal("[").withStyle(gray)).append(Component.literal(tier).withStyle(ts))
                        .append(Component.literal("] ").withStyle(gray));
                case 3 -> m.append(Component.literal(tier + " ").withStyle(ts));
                default -> m.append(Component.literal(tier).withStyle(ts)).append(Component.literal(" | ").withStyle(gray));
            }
        }
        built.put(key, m);
        return m;
    }

    /** The logo tinted for a role. */
    public static Component badge(Role r) {
        Component b = BADGES[r.ordinal()];
        if (b == null) BADGES[r.ordinal()] = b = Component.literal(GLYPH).withStyle(Style.EMPTY.withFont(FONT).withColor(r.color));
        return b;
    }

    /**
     * The nametag with the logo in front, or the nametag as it was. Works for the game's own player tags and for tags
     * the server draws itself (an armour stand riding or standing over the player; see {@link ServerTags}).
     */
    public static Component decorate(Entity e, Component name) {
        if (name == null || !Prefs.Tweaks.ROLE_BADGES.on()) return name;
        if (e instanceof Player p) {
            if (ServerTags.hasServerTag(p)) return name; // the logo is in the server's tag already
            Role r = roleOf(p);
            if (r == null) return name;
            // 1.3.7-beta.4: the same decorated name comes back while the name and logo stay the same, so the game
            // keeps its text layout and health / ping after the name isn't rebuilt every frame
            Component l = label(r, p.getUUID());
            Deco d = tagDeco.get(e);
            if (d != null && d.stamp == l && (d.key == name || d.key.equals(name))) return d.out;
            if (tagDeco.size() > 4096) tagDeco.clear();
            Component out = Component.empty().append(l).append(name);
            tagDeco.put(e, new Deco(name, l, 0, out));
            return out;
        }
        // named mobs, armour stands and other tags: their custom name stays the same object until it changes
        Component key = e.getCustomName();
        Player owner = ServerTags.ownerOf(e, key, name);
        if (owner == null) return name;
        Role r = roleOf(owner);
        if (r == null) return name;
        ServerTags.markSeen(owner);
        Component l = label(r, owner.getUUID());
        if (key == null) return ServerTags.insert(name, owner.getName().getString(), l);
        Deco d = tagDeco.get(e);
        if (d != null && d.key == key && d.stamp == l) return d.out;
        if (tagDeco.size() > 4096) tagDeco.clear();
        Component out = ServerTags.insert(name, owner.getName().getString(), l);
        tagDeco.put(e, new Deco(key, l, 0, out));
        return out;
    }

    /** For a server's text display: the role whose logo goes in it (null for none), and marks the owner as having a server tag. */
    public static Role roleForTag(Entity e, Component text) {
        if (text == null || !Prefs.Tweaks.ROLE_BADGES.on()) return null;
        Player owner = ServerTags.ownerOf(e, text, text);
        if (owner == null) return null;
        ServerTags.markSeen(owner);
        return roleOf(owner);
    }

    /** One client for every fetch: each new one starts its own threads, which then hang around until collected. */
    private static HttpClient http;

    private static void fetch() {
        try {
            if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(15))
                    .header("User-Agent", "Vantage").GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) load(JsonParser.parseString(res.body()));
        } catch (Throwable t) {
            Vantage.LOG.debug("couldn't fetch Vantage roles, keeping the last list", t);
        }
    }

    private static JsonElement bundled() {
        try (InputStream in = Roles.class.getResourceAsStream("/assets/vantage/roles.json")) {
            if (in != null) return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Throwable t) {
            Vantage.LOG.debug("couldn't read the bundled roles", t);
        }
        return new JsonObject();
    }

    private static void load(JsonElement json) {
        byName = parse(json);
        modTags = parseModTags(json);
        String p = null;
        if (json != null && json.isJsonObject() && json.getAsJsonObject().get("presence") instanceof JsonElement e
                && e.isJsonPrimitive()) {
            String s = e.getAsString().trim();
            if (s.startsWith("https://")) p = s;
        }
        // for testing against a local server: -Dvantage.presence=http://127.0.0.1:8787
        String override = System.getProperty("vantage.presence");
        if (override != null && !override.isBlank()) p = override.trim();
        presence = p;
    }

    /** "modmode": {"Name": {"text": "OWNER MODE", "color": "#AA0000"}}. Text is plain, at most 24 characters. */
    static Map<String, ModTag> parseModTags(JsonElement json) {
        Map<String, ModTag> out = new HashMap<>();
        if (json == null || !json.isJsonObject() || !(json.getAsJsonObject().get("modmode") instanceof JsonObject m)) return Map.of();
        for (Map.Entry<String, JsonElement> e : m.entrySet()) {
            if (!(e.getValue() instanceof JsonObject o)) continue;
            String text = o.get("text") instanceof JsonElement t && t.isJsonPrimitive() ? t.getAsString().replace('\u00a7', ' ').trim() : "";
            if (text.length() > 24) text = text.substring(0, 24);
            int color = -1;
            if (o.get("color") instanceof JsonElement c && c.isJsonPrimitive()) {
                try {
                    color = Integer.parseInt(c.getAsString().replace("#", "").trim(), 16) & 0xFFFFFF;
                } catch (NumberFormatException ignored) {
                }
            }
            out.put(e.getKey().toLowerCase(Locale.ROOT), new ModTag(text.isEmpty() ? "MOD MODE" : text, color));
        }
        Map<String, ModTag> any = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        any.putAll(out);
        return java.util.Collections.unmodifiableMap(any);
    }

    /** { "owner": ["Name"], "dev": [...], ... }. A name in two lists keeps the higher role. */
    static Map<String, Role> parse(JsonElement json) {
        Map<String, Role> out = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (json == null || !json.isJsonObject()) return out;
        JsonObject o = json.getAsJsonObject();
        Role[] all = Role.values();
        for (int i = all.length - 1; i >= 0; i--) {
            JsonElement list = o.get(all[i].key);
            if (list == null || !list.isJsonArray()) continue;
            for (JsonElement n : list.getAsJsonArray()) {
                if (n.isJsonPrimitive()) out.put(n.getAsString().trim().toLowerCase(Locale.ROOT), all[i]);
            }
        }
        return java.util.Collections.unmodifiableMap(out);
    }
}

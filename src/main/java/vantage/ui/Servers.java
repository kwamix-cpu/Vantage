package vantage.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
import vantage.config.Prefs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Your saved servers for the main menu's server selector: the same list Minecraft's Multiplayer screen
 * keeps (servers.dat), pinged the same way for the player count, ping and icon, plus the servers you star.
 */
public final class Servers {
    public static final String[] FILTERS = {"Favorites", "Practice", "Minigames", "All"};
    public static final int FAVORITES = 0, PRACTICE = 1, MINIGAMES = 2, ALL = 3;

    private static final String[] PRACTICE_WORDS = {"practice", "prac", "pvp", "duel", "kitpvp", "ffa", "crystal", "tier", "sumo", "boxing", "uhc", "nodebuff", "potpvp"};
    private static final String[] MINIGAME_WORDS = {"minigame", "bedwars", "bed wars", "skywars", "sky wars", "hypixel", "party", "games", "murder", "build battle",
            "survival games", "hunger games", "parkour", "the bridge", "mega walls", "cubecraft", "mineplex", "hive"};

    private static final ExecutorService PINGS = Executors.newFixedThreadPool(5, r -> {
        Thread t = new Thread(r, "Vantage server ping");
        t.setDaemon(true);
        return t;
    });

    private final Minecraft mc = Minecraft.getInstance();
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private ServerList list;
    private final Map<ServerData, FaviconTexture> icons = new HashMap<>();
    private final Map<ServerData, byte[]> iconBytes = new HashMap<>();

    public void load() {
        list = new ServerList(mc);
        list.load();
    }

    public ServerList list() { return list; }

    public List<ServerData> all() {
        List<ServerData> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.size(); i++) out.add(list.get(i));
        return out;
    }

    /** The saved servers shown under a filter tab and matching the search text. */
    public List<ServerData> shown(int filter, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ServerData> out = new ArrayList<>();
        for (ServerData s : all()) {
            if (filter == FAVORITES && !favorite(s)) continue;
            if (filter == PRACTICE && !matches(s, PRACTICE_WORDS)) continue;
            if (filter == MINIGAMES && !matches(s, MINIGAME_WORDS)) continue;
            if (!q.isEmpty() && !(s.name.toLowerCase(Locale.ROOT).contains(q) || s.ip.toLowerCase(Locale.ROOT).contains(q))) continue;
            out.add(s);
        }
        return out;
    }

    private static boolean matches(ServerData s, String[] words) {
        String text = (s.name + " " + s.ip + " " + motd(s)).toLowerCase(Locale.ROOT);
        for (String w : words) if (text.contains(w)) return true;
        return false;
    }

    // ------------------------------------------------------------------ favorites

    private static Set<String> favs() {
        Set<String> out = new LinkedHashSet<>();
        for (String s : Prefs.Appearance.FAV_SERVERS.get().split("\n")) if (!s.isBlank()) out.add(s.trim().toLowerCase(Locale.ROOT));
        return out;
    }

    public static boolean favorite(ServerData s) { return favs().contains(s.ip.trim().toLowerCase(Locale.ROOT)); }

    public static void toggleFavorite(ServerData s) {
        Set<String> f = favs();
        String ip = s.ip.trim().toLowerCase(Locale.ROOT);
        if (!f.remove(ip)) f.add(ip);
        Prefs.Appearance.FAV_SERVERS.set(String.join("\n", f));
        vantage.config.Settings.saveIfDirty();
    }

    // ------------------------------------------------------------------ status

    public static String motd(ServerData s) {
        Component m = s.motd;
        if (m == null) return "";
        String t = m.getString();
        // the first line, without colour codes
        t = t.replaceAll("§.", "");
        int nl = t.indexOf('\n');
        return (nl >= 0 ? t.substring(0, nl) : t).trim();
    }

    /** Starts a ping for every server that hasn't been pinged yet (like opening the Multiplayer screen). */
    public void pingAll() {
        for (ServerData s : all()) ping(s);
    }

    private void ping(ServerData s) {
        if (s.state() != ServerData.State.INITIAL) return;
        s.setState(ServerData.State.PINGING);
        s.motd = Component.empty();
        s.status = Component.empty();
        PINGS.submit(() -> {
            try {
                pinger.pingServer(s, () -> mc.execute(() -> { if (list != null) list.save(); }), () -> {
                    s.setState(s.protocol == net.minecraft.SharedConstants.getCurrentVersion().protocolVersion()
                            ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE);
                }, net.minecraft.server.network.EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
            } catch (Throwable e) {
                s.setState(ServerData.State.UNREACHABLE);
                s.motd = Component.literal("Can't reach the server");
            }
        });
    }

    /** Pings every server again (the Refresh button). */
    public void refresh() {
        pinger.removeAll();
        for (ServerData s : all()) s.setState(ServerData.State.INITIAL);
        pingAll();
    }

    public void tick() { pinger.tick(); }

    public boolean online(ServerData s) { return s.state() == ServerData.State.SUCCESSFUL || s.state() == ServerData.State.INCOMPATIBLE; }

    /** The ping didn't get an answer (Minecraft writes "Can't connect to server" in the MOTD then). */
    public boolean failed(ServerData s) {
        if (s.state() == ServerData.State.UNREACHABLE) return true;
        return s.motd != null && s.motd.getString().equals(Component.translatable("multiplayer.status.cannot_connect").getString());
    }

    public boolean pinging(ServerData s) { return s.state() == ServerData.State.PINGING || s.state() == ServerData.State.INITIAL; }

    /** "1,234 Players", or "" while unknown. */
    public static String players(ServerData s) {
        if (s.players == null) return "";
        return String.format(Locale.ROOT, "%,d", s.players.online()) + (s.players.online() == 1 ? " Player" : " Players");
    }

    /** The server's icon texture, uploaded when its ping brought one; null for the default icon. */
    public net.minecraft.resources.Identifier icon(ServerData s) {
        byte[] b = s.getIconBytes();
        if (b == null) return null;
        FaviconTexture tex = icons.get(s);
        if (tex == null || !Arrays.equals(b, iconBytes.get(s))) {
            try {
                if (tex == null) {
                    tex = FaviconTexture.forServer(mc.getTextureManager(), s.ip);
                    icons.put(s, tex);
                }
                tex.upload(com.mojang.blaze3d.platform.NativeImage.read(b));
                iconBytes.put(s, b);
            } catch (Throwable e) {
                iconBytes.put(s, b);
                return null;
            }
        }
        return tex.textureLocation();
    }

    public void close() {
        pinger.removeAll();
        for (FaviconTexture t : icons.values()) {
            try { t.close(); } catch (Throwable ignored) { }
        }
        icons.clear();
        iconBytes.clear();
    }
}

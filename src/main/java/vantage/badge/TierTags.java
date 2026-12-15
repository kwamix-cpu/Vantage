package vantage.badge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import vantage.coach.CoachMode;
import vantage.coach.Profile;
import vantage.config.Prefs;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Vantage skill tiers next to names, the way tier tag mods show tier lists ("HT3 | Name"). Each Vantage player sends
 * their own skill tiers with their check-in (overall and every kit they've played); you pick which one shows. Since
 * 1.3.6-beta.15 these are Skill Tiers (the ranking system with RR is gone). Written for Vantage after
 * the idea of TierTagger; none of its code is used.
 */
public final class TierTags {
    private TierTags() {}

    /** One player's skill tiers: overall tier and tier per kit (CoachMode name), as "HT3" etc. */
    public record Tiers(String overall, Map<String, String> kits) {}

    private static volatile Map<UUID, Tiers> remote = Map.of();
    private static Tiers mine;
    private static long mineAt;

    /** For the check-in: your own skill tiers. Call on the client thread. */
    public static JsonObject mineJson() {
        Tiers t = mine();
        JsonObject o = new JsonObject();
        if (t.overall != null) o.addProperty("o", t.overall);
        JsonObject k = new JsonObject();
        t.kits.forEach(k::addProperty);
        o.add("k", k);
        return o;
    }

    /** From the check-in server's answer: {"uuid": {"o": "HT3", "k": {"SWORD": "LT2"}}}. */
    static void read(JsonObject tiers, java.util.Set<UUID> online) {
        // keep what we knew about players still online; a check-in only answers for the players it asked about
        Map<UUID, Tiers> out = new HashMap<>();
        remote.forEach((id, t) -> { if (online.contains(id)) out.put(id, t); });
        for (Map.Entry<String, JsonElement> e : tiers.entrySet()) {
            UUID id = Presence.parseId(e.getKey());
            if (id == null || !e.getValue().isJsonObject()) continue;
            JsonObject o = e.getValue().getAsJsonObject();
            String overall = tier(o.get("o"));
            Map<String, String> kits = new HashMap<>();
            if (o.get("k") instanceof JsonElement k && k.isJsonObject()) {
                for (Map.Entry<String, JsonElement> ke : k.getAsJsonObject().entrySet()) {
                    String t = tier(ke.getValue());
                    if (t != null && ke.getKey().length() <= 24) kits.put(ke.getKey(), t);
                }
            }
            out.put(id, new Tiers(overall, Map.copyOf(kits)));
        }
        remote = Map.copyOf(out);
    }

    static void clear() { remote = Map.of(); }

    private static String tier(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return null;
        String s = e.getAsString();
        return index(s) >= 0 ? s : null;
    }

    /** 0 (LT5) .. 14 (HT1), or -1. */
    public static int index(String tier) {
        if (tier == null) return -1;
        for (int i = 0; i < Profile.TIERS.length; i++) if (Profile.TIERS[i].equals(tier)) return i;
        return -1;
    }

    private static Tiers mine() {
        long now = System.currentTimeMillis();
        if (mine != null && now - mineAt < 5000) return mine;
        // your skill tier overall and in each kit you've played (enough fights for a score)
        int all = Profile.snapshot(null).overall;
        Map<String, String> kits = new HashMap<>();
        for (Profile.KitTier t : Profile.kitTiers()) if (t.overall >= 0) kits.put(t.kit.name(), Profile.tier(t.overall));
        mine = new Tiers(all >= 0 ? Profile.tier(all) : null, Map.copyOf(kits));
        mineAt = now;
        return mine;
    }

    /** The tier to show next to this player's name ("HT3"), or null. */
    public static String shown(UUID id) {
        if (id == null || !Prefs.Tweaks.SHOW_TIERS.on()) return null;
        Minecraft mc = Minecraft.getInstance();
        Tiers t = mc.player != null && id.equals(mc.player.getUUID()) ? mine() : remote.get(id);
        if (t == null) return null;
        int pick = Prefs.Tweaks.TIER_SHOWN.i();
        if (pick == 1) return t.overall;
        // 1.3.6-beta.12: a saved choice past the kit list (an older or newer version's) falls back to Highest
        if (pick >= 2 && pick - 2 < CoachMode.values().length) return t.kits.get(CoachMode.values()[pick - 2].name());
        // highest of any kit (or overall)
        String best = t.overall;
        for (String s : t.kits.values()) if (index(s) > index(best)) best = s;
        return best;
    }

    /** Choices for "Tier shown": Highest, Overall, then every kit. */
    public static String[] choices() {
        CoachMode[] ms = CoachMode.values();
        String[] out = new String[ms.length + 2];
        out[0] = "Highest";
        out[1] = "Overall";
        for (int i = 0; i < ms.length; i++) out[i + 2] = ms[i].label;
        return out;
    }

    /** Tier tag colours: gold for tier 1, silver for 2, bronze for 3, muted purple for 4 and 5; HT brighter than LT. */
    public static int color(String tier) {
        int i = index(tier);
        if (i < 0) return 0xD3D3D3;
        int num = i / 3, step = i % 3; // num 0 = tier 5 .. 4 = tier 1; step 0 LT, 1 MT, 2 HT
        int lo, hi;
        switch (num) {
            case 4 -> { lo = 0xD5B355; hi = 0xE8BA3A; }
            case 3 -> { lo = 0xA0A7B2; hi = 0xC4D3E7; }
            case 2 -> { lo = 0xC67B42; hi = 0xF89F5A; }
            case 1 -> { lo = 0x655B79; hi = 0x81749A; }
            default -> { lo = 0x655B79; hi = 0x8F82A8; }
        }
        return step == 2 ? hi : step == 0 ? lo : mix(lo, hi);
    }

    private static int mix(int a, int b) {
        int r = (((a >> 16) & 255) + ((b >> 16) & 255)) / 2;
        int g = (((a >> 8) & 255) + ((b >> 8) & 255)) / 2;
        int bl = ((a & 255) + (b & 255)) / 2;
        return (r << 16) | (g << 8) | bl;
    }
}

package vantage.coach;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumChatFormatting;
import vantage.combat.FightTracker;
import vantage.config.Config;

import java.util.Collection;
import java.util.Locale;

/**
 * Works out which Hypixel mode you're in. On Hypixel it asks the server with /locraw once per world (the answer is
 * hidden from chat) and reads the mode from it, which is exact. Elsewhere, or until the answer comes, it reads the
 * sidebar, then your kit. Never switches mid-fight. A mode you pick by hand stays until the detected mode changes.
 */
public final class ModeDetect {
    private static GameMode detected;
    private static String detectedFrom = "nothing yet";
    private static GameMode pinnedAt;
    private static boolean pinned;
    private static int worldTicks;
    private static boolean asked;
    private static long askedAt;
    private static GameMode fromServer;   // /locraw answer for this world

    private ModeDetect() {}

    public static GameMode detected() { return detected; }

    public static String source() { return detectedFrom; }

    /** The mode fights are graded under right now. */
    public static GameMode current() {
        Config c = Config.get();
        if (!c.autoMode || detected == null || (pinned && detected == pinnedAt)) return GameMode.byName(c.mode);
        return detected;
    }

    public static void manualPick(GameMode m) {
        Config.get().mode = m.name();
        Config.save();
        pinnedAt = detected;
        pinned = true;
    }

    public static void onWorldChange() {
        worldTicks = 0;
        asked = false;
        fromServer = null;
    }

    public static void tick(Minecraft mc) {
        if (mc.thePlayer == null || mc.theWorld == null) return;
        worldTicks++;
        if (!asked && worldTicks == 30 && onHypixel(mc)) {
            asked = true;
            askedAt = System.currentTimeMillis();
            mc.thePlayer.sendChatMessage("/locraw");
        }
        if (worldTicks % 20 != 0) return;
        GameMode now = fromServer;
        String from = "Hypixel /locraw";
        if (now == null) { now = fromSidebar(mc); from = "the sidebar"; }
        if (now == null) { now = fromKit(mc.thePlayer); from = "your kit"; }
        if (now == null || FightTracker.active()) return;
        if (now != detected) {
            detected = now;
            detectedFrom = from;
            if (pinned && now != pinnedAt) pinned = false;
        }
    }

    public static boolean onHypixel(Minecraft mc) {
        if (mc.isSingleplayer() || mc.getCurrentServerData() == null) return false;
        String ip = mc.getCurrentServerData().serverIP;
        return ip != null && ip.toLowerCase(Locale.ROOT).contains("hypixel");
    }

    /** A chat line arrived. Returns true when it was our /locraw answer and should be hidden. */
    public static boolean onChat(String plain) {
        if (!plain.startsWith("{") || !plain.contains("\"server\"")) return false;
        try {
            JsonObject o = new JsonParser().parse(plain).getAsJsonObject();
            String type = o.has("gametype") ? o.get("gametype").getAsString() : "";
            String mode = o.has("mode") ? o.get("mode").getAsString() : "";
            GameMode m = fromLocraw(type, mode);
            if (m != null) fromServer = m;
        } catch (Exception ignored) {
            return false;
        }
        boolean ours = System.currentTimeMillis() - askedAt < 15000;
        return ours && Config.get().hideLocraw;
    }

    static GameMode fromLocraw(String type, String mode) {
        String t = type.toUpperCase(Locale.ROOT), m = mode.toUpperCase(Locale.ROOT);
        if (t.equals("BEDWARS")) return m.isEmpty() || m.equals("LOBBY") ? null : GameMode.BEDWARS;
        if (t.equals("SKYWARS")) return m.isEmpty() || m.equals("LOBBY") ? null : GameMode.SKYWARS;
        if (!t.equals("DUELS") || !m.startsWith("DUELS_")) return null;
        String k = m.substring(6);
        if (k.startsWith("BOWSPLEEF") || k.startsWith("SPLEEF") || k.startsWith("PARKOUR") || k.startsWith("QUAKE")) return null;
        if (k.startsWith("CLASSIC")) return GameMode.CLASSIC;
        if (k.startsWith("SUMO")) return GameMode.SUMO;
        if (k.startsWith("BOXING")) return GameMode.BOXING;
        if (k.startsWith("COMBO")) return GameMode.COMBO;
        if (k.startsWith("POTION") || k.startsWith("NODEBUFF")) return GameMode.NODEBUFF;
        if (k.startsWith("OP")) return GameMode.OP;
        if (k.startsWith("UHC")) return GameMode.UHC;
        if (k.startsWith("BRIDGE") || k.startsWith("CAPTURE")) return GameMode.BRIDGE;
        if (k.startsWith("BOW")) return GameMode.BOW;
        if (k.startsWith("SW")) return GameMode.SKYWARS_DUEL;
        if (k.startsWith("BLITZ")) return GameMode.BLITZ;
        if (k.startsWith("MW")) return GameMode.MEGAWALLS;
        return GameMode.GENERAL;
    }

    /** Reads the sidebar title and a "Mode:" line, as Hypixel shows them. */
    static GameMode fromSidebar(Minecraft mc) {
        Scoreboard sb = mc.theWorld.getScoreboard();
        ScoreObjective obj = sb.getObjectiveInDisplaySlot(1);
        if (obj == null) return null;
        String title = strip(obj.getDisplayName()).toUpperCase(Locale.ROOT);
        if (title.contains("BED WARS")) return GameMode.BEDWARS;
        if (title.contains("SKYWARS")) return GameMode.SKYWARS;
        if (!title.contains("DUELS") && !title.contains("BRIDGE")) return null;
        if (title.contains("BRIDGE")) return GameMode.BRIDGE;
        Collection<Score> scores = sb.getSortedScores(obj);
        for (Score s : scores) {
            ScorePlayerTeam team = sb.getPlayersTeam(s.getPlayerName());
            String line = strip(ScorePlayerTeam.formatPlayerName(team, s.getPlayerName())).toUpperCase(Locale.ROOT);
            int i = line.indexOf("MODE:");
            if (i < 0) continue;
            String m = line.substring(i + 5).trim();
            if (m.contains("BOW SPLEEF") || m.contains("SPLEEF") || m.contains("PARKOUR")) return null;
            if (m.contains("CLASSIC")) return GameMode.CLASSIC;
            if (m.contains("SUMO")) return GameMode.SUMO;
            if (m.contains("BOXING")) return GameMode.BOXING;
            if (m.contains("COMBO")) return GameMode.COMBO;
            if (m.contains("NODEBUFF") || m.contains("NO DEBUFF") || m.contains("POTION")) return GameMode.NODEBUFF;
            if (m.startsWith("OP")) return GameMode.OP;
            if (m.contains("UHC")) return GameMode.UHC;
            if (m.contains("BRIDGE")) return GameMode.BRIDGE;
            if (m.contains("BOW")) return GameMode.BOW;
            if (m.contains("SKYWARS")) return GameMode.SKYWARS_DUEL;
            if (m.contains("BLITZ")) return GameMode.BLITZ;
            if (m.contains("MEGA WALLS")) return GameMode.MEGAWALLS;
        }
        return null;
    }

    /** Last resort, for other servers: what's in your hotbar and armour slots. */
    static GameMode fromKit(EntityPlayer p) {
        boolean sword = false, rod = false, bow = false, gapple = false, lava = false, blocks = false, godApple = false;
        int pots = 0, armour = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.inventory.mainInventory[i];
            if (s == null) continue;
            Item it = s.getItem();
            if (it == Items.diamond_sword || it == Items.iron_sword || it == Items.stone_sword) sword = true;
            else if (it == Items.fishing_rod) rod = true;
            else if (it == Items.bow) bow = true;
            else if (it == Items.golden_apple) { gapple = true; if (s.getMetadata() == 1) godApple = true; }
            else if (it == Items.lava_bucket) lava = true;
            else if (it instanceof ItemPotion && ItemPotion.isSplash(s.getMetadata())) pots++;
            else if (it instanceof net.minecraft.item.ItemBlock) blocks = true;
        }
        for (ItemStack a : p.inventory.armorInventory) if (a != null) armour++;
        if (pots >= 6 && sword) return GameMode.NODEBUFF;
        if (godApple && sword) return GameMode.COMBO;
        if (lava && rod && bow) return GameMode.UHC;
        if (sword && bow && blocks && gapple) return GameMode.BRIDGE;
        if (sword && rod && bow && gapple) return GameMode.OP;
        if (sword && rod && bow) return GameMode.CLASSIC;
        if (bow && !sword) return GameMode.BOW;
        return null;
    }

    static String strip(String s) {
        String t = EnumChatFormatting.getTextWithoutFormattingCodes(s);
        return t == null ? "" : t;
    }
}

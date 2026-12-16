package vantage.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import vantage.badge.Roles;
import vantage.compat.Gfx;
import vantage.compat.Mc;
import vantage.remote.GitHubFiles;
import vantage.remote.ModMode;
import vantage.remote.Remote;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The owner's edits to the menu itself (1.3.7-beta.3): new words for any text, the order of the sidebar, the
 * cards on each page and the HUD page's tiles, and what is hidden. They live in client.json under "menu", so
 * every Vantage player gets them with the rest of the live config:
 * <pre>
 * "menu": {
 *   "text":   {"Overview": "My stats", ...},         exact text in the menu, and what it shows instead
 *   "order":  {"sidebar": ["HUD", ...], "hud": [...], "cards:Settings#0": ["Look", ...]},
 *   "hidden": ["page:Coach", "hud:Reach", "card:Settings#0/Sounds"]
 * }
 * </pre>
 * The owner edits with Mod Mode on: a draft copy is shown while editing, and Save for everyone commits it.
 * Only what the menu shows changes: settings, the HUD in game and every other screen stay as they are.
 */
public final class MenuEdits {
    private MenuEdits() {}

    /** One set of edits. */
    static final class Data {
        final Map<String, String> text = new LinkedHashMap<>();
        /** HUD text (1.3.7-beta.4): exact words an element draws, and what it draws instead, for everyone. */
        final Map<String, String> hud = new LinkedHashMap<>();
        final Map<String, List<String>> order = new LinkedHashMap<>();
        /** The owner's own HUD elements, by slot: {name, text, description}, all "" for an empty slot. */
        final String[][] custom = new String[SLOTS][];
        {
            for (int i = 0; i < SLOTS; i++) custom[i] = new String[]{"", "", ""};
        }

        boolean noCustom() {
            for (String[] c : custom) if (!c[1].isBlank()) return false;
            return true;
        }
        final Set<String> hidden = new LinkedHashSet<>();
        /** The replacement words, so a replacement is never replaced again. */
        final Set<String> values = new HashSet<>(), hudValues = new HashSet<>();

        Data copy() { return parse(toJson()); }

        boolean empty() { return text.isEmpty() && hud.isEmpty() && order.isEmpty() && hidden.isEmpty() && noCustom(); }

        JsonObject toJson() {
            JsonObject o = new JsonObject();
            if (!text.isEmpty()) {
                JsonObject t = new JsonObject();
                text.forEach(t::addProperty);
                o.add("text", t);
            }
            if (!hud.isEmpty()) {
                JsonObject t = new JsonObject();
                hud.forEach(t::addProperty);
                o.add("hud", t);
            }
            if (!order.isEmpty()) {
                JsonObject t = new JsonObject();
                order.forEach((k, v) -> {
                    JsonArray a = new JsonArray();
                    v.forEach(a::add);
                    t.add(k, a);
                });
                o.add("order", t);
            }
            if (!noCustom()) {
                JsonArray a = new JsonArray();
                for (String[] c : custom) {
                    JsonObject e = new JsonObject();
                    if (!c[1].isBlank()) {
                        if (!c[0].isBlank()) e.addProperty("name", c[0]);
                        e.addProperty("text", c[1]);
                        if (!c[2].isBlank()) e.addProperty("desc", c[2]);
                    }
                    a.add(e);
                }
                o.add("custom", a);
            }
            if (!hidden.isEmpty()) {
                JsonArray a = new JsonArray();
                hidden.forEach(a::add);
                o.add("hidden", a);
            }
            return o;
        }

        static Data parse(JsonElement e) {
            Data d = new Data();
            if (!(e instanceof JsonObject o)) return d;
            if (o.get("text") instanceof JsonObject t) {
                for (Map.Entry<String, JsonElement> en : t.entrySet()) {
                    String v = str(en.getValue());
                    if (v != null && !en.getKey().isEmpty() && !v.equals(en.getKey())) d.text.put(en.getKey(), clip(v));
                }
            }
            if (o.get("hud") instanceof JsonObject t) {
                for (Map.Entry<String, JsonElement> en : t.entrySet()) {
                    String v = str(en.getValue());
                    if (v != null && !en.getKey().isEmpty() && !v.equals(en.getKey())) d.hud.put(en.getKey(), clip(v));
                }
            }
            if (o.get("order") instanceof JsonObject t) {
                for (Map.Entry<String, JsonElement> en : t.entrySet()) {
                    if (!(en.getValue() instanceof JsonArray a)) continue;
                    List<String> l = new ArrayList<>();
                    for (JsonElement x : a) { String s = str(x); if (s != null && !l.contains(s)) l.add(s); }
                    if (!l.isEmpty()) d.order.put(en.getKey(), l);
                }
            }
            if (o.get("custom") instanceof JsonArray a)
                for (int i = 0; i < Math.min(a.size(), SLOTS); i++) {
                    JsonElement el = a.get(i);
                    if (el instanceof JsonObject c) {
                        String n = str(c.get("name")), t = str(c.get("text")), ds = str(c.get("desc"));
                        d.custom[i] = new String[]{n == null ? "" : clip(n), t == null ? "" : clip(t), ds == null ? "" : clip(ds)};
                    } else {
                        String t = str(el);
                        if (t != null) d.custom[i] = new String[]{"", clip(t), ""};
                    }
                }
            if (o.get("hidden") instanceof JsonArray a) for (JsonElement x : a) { String s = str(x); if (s != null) d.hidden.add(s); }
            d.values.addAll(d.text.values());
            d.hudValues.addAll(d.hud.values());
            return d;
        }

        private static String str(JsonElement e) {
            return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
        }
    }

    /** Longest replacement text: enough for a description, short of breaking the layout. */
    static final int MAX_TEXT = 160;

    static String clip(String s) { return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s; }

    private static volatile Data live = new Data();
    private static Data draft;
    /** Bumps on every change, so an open menu rebuilds. */
    private static int revision;

    public static int revision() { return revision; }

    private static void bump() { revision++; }

    /** client.json's "menu" (or null for none). Game thread. */
    public static void useLive(JsonElement menu) {
        Data d = Data.parse(menu);
        if (d.toJson().equals(live.toJson())) return;
        live = d;
        bump();
    }

    // ------------------------------------------------------------------ edit mode

    /** The owner, with Mod Mode on. */
    public static boolean allowed() { return ModMode.active() && Roles.mine() == Roles.Role.OWNER; }

    public static boolean editing() { return draft != null && allowed(); }

    public static void start() {
        if (!allowed() || draft != null) return;
        draft = live.copy();
        bump();
    }

    /** Leaves edit mode; unsaved changes are dropped. */
    public static void stop() {
        draft = null;
        lockChanges.clear();
        Widgets.TextBox.focused = null;
        bump();
    }

    /** Edits that aren't saved yet. */
    public static boolean dirty() { return draft != null && (!lockChanges.isEmpty() || !draft.toJson().equals(live.toJson())); }

    // ------------------------------------------------------------------ settings for everyone, from their row

    /** Locks to add (a lock's JSON) or take off (JsonNull) in client.json's "locks" when the draft is saved. */
    private static final Map<String, JsonElement> lockChanges = new LinkedHashMap<>();

    /** Sets everyone's value for this setting to the owner's: locked, or only as the default (soft). */
    static void lockForAll(vantage.config.Option<?> o, boolean soft) {
        if (draft == null) return;
        JsonElement v = o.toJson();
        if (soft) {
            JsonObject l = new JsonObject();
            l.add("value", v);
            l.addProperty("mode", "default");
            v = l;
        }
        lockChanges.put(o.id, v);
        bump();
    }

    static void unlockForAll(vantage.config.Option<?> o) {
        if (draft == null) return;
        if (Remote.locks().containsKey(o.id)) lockChanges.put(o.id, com.google.gson.JsonNull.INSTANCE);
        else lockChanges.remove(o.id);
        bump();
    }

    /** "Locked", "Default" or null: what everyone will have for this setting once saved. */
    static String lockState(String id) {
        JsonElement e = lockChanges.containsKey(id) ? lockChanges.get(id) : Remote.locks().get(id);
        if (e == null || e.isJsonNull()) return null;
        return e instanceof JsonObject o && o.get("mode") != null && "default".equals(o.get("mode").getAsString()) ? "Default" : "Locked";
    }

    static boolean lockPending(String id) { return lockChanges.containsKey(id); }

    /** Back to what everyone has now. */
    public static void undo() {
        if (draft == null) return;
        draft = live.copy();
        lockChanges.clear();
        bump();
    }

    /** No edits at all: the menu as it ships. Saving then clears everyone's. */
    public static void resetAll() {
        if (draft == null) return;
        draft = new Data();
        bump();
    }

    private static Data d() { return draft != null && allowed() ? draft : live; }

    private static volatile boolean saving;

    public static boolean saving() { return saving; }

    /** Commits the draft to client.json's "menu" on main. */
    public static void save() {
        if (draft == null || saving) return;
        if (!GitHubFiles.hasToken()) { toast("Paste your GitHub token on the Staff page first."); return; }
        Data mine = draft.copy();
        Map<String, JsonElement> locks = new LinkedHashMap<>(lockChanges);
        saving = true;
        toast("Saving the menu for everyone...");
        Thread t = new Thread(() -> {
            String msg;
            JsonObject saved = null;
            try {
                GitHubFiles.Loaded c = GitHubFiles.load("client.json");
                JsonObject j = c.json();
                if (mine.empty()) j.remove("menu");
                else j.add("menu", mine.toJson());
                if (!locks.isEmpty()) {
                    JsonObject l = j.get("locks") instanceof JsonObject x ? x : new JsonObject();
                    locks.forEach((k, v) -> { if (v.isJsonNull()) l.remove(k); else l.add(k, v); });
                    if (l.size() == 0) j.remove("locks");
                    else j.add("locks", l);
                }
                GitHubFiles.save("client.json", j, c.sha(), "Edit the Vantage menu");
                saved = j;
                msg = "Saved. Every Vantage player sees the new menu within about 10 minutes.";
            } catch (Throwable e) {
                msg = "Couldn't save: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
            JsonObject j = saved;
            String m = msg;
            Minecraft.getInstance().execute(() -> {
                saving = false;
                if (j != null) {
                    live = mine.copy();
                    locks.forEach((k, v) -> { if (lockChanges.get(k) == v) lockChanges.remove(k); });
                    Remote.use(j);
                    bump();
                }
                toast(m);
            });
        }, "Vantage menu save");
        t.setDaemon(true);
        t.start();
    }

    /** The last thing saving said, and when, for screens without a toast (the HUD editor). */
    public static String message;
    public static long messageAt;

    private static void toast(String s) {
        message = s;
        messageAt = System.currentTimeMillis();
        if (Mc.screen() instanceof MenuScreen ms) ms.toast(s);
    }

    /** The page being built and drawn, for card keys ("Settings#0"), or null where cards don't move (search). */
    static String page;

    // ------------------------------------------------------------------ text

    /** True while the menu draws or lays out, so the new words show only there. */
    private static boolean scope;

    static void scope(boolean on) { scope = on; }

    /** Inside a HUD element's drawing or sizing: its words come from the HUD map instead. */
    private static int hudDepth;

    public static void hud(boolean on) { hudDepth = Math.max(0, hudDepth + (on ? 1 : -1)); }

    public static boolean inHud() { return hudDepth > 0; }

    /** What the menu (or, inside a HUD element, the HUD) shows for this text. */
    public static String t(String s) {
        if (s == null) return s;
        if (hudDepth > 0) {
            Data d = d();
            if (d.hud.isEmpty() || d.hudValues.contains(s)) return s;
            String r = d.hud.get(s);
            if (r == null) return s;
            if (draft != null) SRC.put(r, s);
            return r;
        }
        if (!scope) return s;
        Data d = d();
        if (d.text.isEmpty() || d.values.contains(s)) return s;
        String r = d.text.get(s);
        if (r == null) return s;
        if (draft != null) SRC.put(r, s);
        return r;
    }

    /** t(s) in capitals (titles, card headings, tabs): the capitals still lead back to s for renaming. */
    public static String upper(String s) {
        String u = t(s).toUpperCase(java.util.Locale.ROOT);
        if (scope && draft != null) SRC.put(u, s);
        return u;
    }

    /** What's drawn, cut to fit or wrapped, back to the text it came from: what renaming changes. */
    private static final Map<String, String> SRC = new LinkedHashMap<>(256, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 2048; }
    };

    /** A cut or wrapped piece of s was drawn as shown. */
    static void from(String shown, String s) {
        if (scope && draft != null && shown != null && !shown.equals(s)) SRC.put(shown, SRC.getOrDefault(s, s));
    }

    public static String original(String s) { return SRC.getOrDefault(s, s); }

    // ------------------------------------------------------------------ finding the text under the mouse

    private static boolean probing;

    /** True while edit mode is looking for the text under the mouse: only then is drawn text measured for it. */
    public static boolean probing() { return probing; }
    private static float pmx, pmy;
    /** What hide does for the text being drawn now (a sidebar page, a card, a HUD tile), or null. */
    private static String ctxKey;
    private static final float[] P = new float[2];
    private static String hit, hitKey, lastHit, lastKey;
    private static boolean hitHud, lastHud;
    private static final float[] HIT = new float[4], LAST = new float[4];

    /** Start of a frame: the mouse in GUI units. */
    public static void frame(int mx, int my) {
        lastHit = hit;
        lastKey = hitKey;
        lastHud = hitHud;
        System.arraycopy(HIT, 0, LAST, 0, 4);
        hit = hitKey = null;
        pmx = mx;
        pmy = my;
    }

    /** Text drawn from here on can be picked (only where the mouse isn't over something drawn on top). */
    public static void probing(boolean on) { probing = on && editing(); }

    /** What hiding the text drawn from here on hides, or null. */
    public static void key(String k) { ctxKey = k; }

    /** Text drawn at (x, y, w, h) in the current drawing space. */
    public static void probe(Gfx g, String shown, float x, float y, float w, float h) {
        if (!probing || shown == null || shown.isBlank()) return;
        g.toGui(x, y, P);
        float x1 = P[0], y1 = P[1];
        g.toGui(x + w, y + h, P);
        float x2 = P[0], y2 = P[1];
        if (pmx < x1 - 1 || pmx > x2 + 1 || pmy < y1 - 1 || pmy > y2 + 1) return;
        hit = original(shown);
        hitKey = ctxKey;
        hitHud = hudDepth > 0;
        HIT[0] = x1;
        HIT[1] = y1;
        HIT[2] = x2;
        HIT[3] = y2;
    }

    /** The text under the mouse last frame (its original words), or null. */
    public static String hovered() { return editing() ? lastHit : null; }

    public static String hoveredKey() { return lastKey; }

    /** The hovered text is a HUD element's (a preview in the menu): renaming it changes the HUD. */
    public static boolean hoveredHud() { return lastHud; }

    /** The hovered text's box in GUI units: x1, y1, x2, y2. */
    public static float[] hoveredBox() { return LAST; }

    // ------------------------------------------------------------------ renaming and hiding

    /** The text's own words, or what it's been renamed to. */
    static String current(String original, boolean hud) { return (hud ? d().hud : d().text).getOrDefault(original, original); }

    static boolean renamed(String original, boolean hud) { return (hud ? d().hud : d().text).containsKey(original); }

    static void rename(String original, String to, boolean hud) {
        if (draft == null) return;
        to = clip(to);
        Map<String, String> m = hud ? draft.hud : draft.text;
        if (to.isEmpty() || to.equals(original)) m.remove(original);
        else m.put(original, to);
        draft.values.clear();
        draft.values.addAll(draft.text.values());
        draft.hudValues.clear();
        draft.hudValues.addAll(draft.hud.values());
        bump();
    }

    public static boolean hidden(String key) { return key != null && d().hidden.contains(key); }

    /** Hidden things show (dimmed) while editing, so they can be brought back. */
    public static boolean gone(String key) { return hidden(key) && !editing(); }

    static void setHidden(String key, boolean hide) {
        if (draft == null || key == null) return;
        if (hide) draft.hidden.add(key);
        else draft.hidden.remove(key);
        bump();
    }

    /** Never hidden: the page edit mode is turned off from. */
    static boolean hideable(String key) { return key != null && !key.equals("page:Staff") && !key.startsWith("opt:"); }

    // ------------------------------------------------------------------ order

    /**
     * items in the saved order for group: the ones the order names swap among the places they hold now,
     * in the order's order; the rest keep their places. New pages and cards land where they ship.
     */
    public static <T> List<T> sort(String group, List<T> items, Function<T, String> key) {
        List<String> order = d().order.get(group);
        if (order == null || items.size() < 2) return items;
        Map<String, Integer> at = new HashMap<>();
        for (int i = 0; i < order.size(); i++) at.put(order.get(i), i);
        List<Integer> slots = new ArrayList<>();
        List<T> named = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            String k = key.apply(items.get(i));
            if (k != null && at.containsKey(k)) { slots.add(i); named.add(items.get(i)); }
        }
        if (named.size() < 2) return items;
        named.sort(java.util.Comparator.comparingInt(x -> at.get(key.apply(x))));
        List<T> out = new ArrayList<>(items);
        for (int i = 0; i < slots.size(); i++) out.set(slots.get(i), named.get(i));
        return out;
    }

    /** These keys of group now go in this order (any others in the saved order keep theirs). */
    static void reorder(String group, List<String> keys) {
        if (draft == null) return;
        List<String> o = new ArrayList<>(draft.order.getOrDefault(group, List.of()));
        o.removeAll(keys);
        o.addAll(keys);
        draft.order.put(group, o);
        bump();
    }

    /** How many elements the owner can make. */
    public static final int SLOTS = 8;

    /** Part of the owner's element in a slot: 0 its name, 1 its text, 2 its description. "" for none. */
    public static String custom(int slot, int part) {
        return slot >= 0 && slot < SLOTS ? d().custom[slot][part] : "";
    }

    /** Writes part of an element into the draft, starting edit mode if needed. False when not allowed. */
    public static boolean setCustom(int slot, int part, String text) {
        if (!allowed() || slot < 0 || slot >= SLOTS) return false;
        start();
        draft.custom[slot][part] = clip(text);
        bump();
        return true;
    }

    /** Empties a slot: the element leaves every player's HUD once saved. */
    public static void clearCustom(int slot) {
        if (!allowed() || slot < 0 || slot >= SLOTS) return;
        start();
        draft.custom[slot] = new String[]{"", "", ""};
        bump();
    }

    /** How many edits everyone has now, for the Staff page. */
    public static String summaryLive() {
        Data x = live;
        return x.text.size() + " renamed, " + x.hud.size() + " HUD words, " + x.hidden.size() + " hidden, " + x.order.size() + " reordered";
    }

    // ------------------------------------------------------------------ cards on a page

    /** A card on a page: its background, its title and everything on it. */
    static final class Card {
        final Widgets.CardBg bg;
        final String title;
        final List<Widget> members = new ArrayList<>();
        Card(Widgets.CardBg bg, String title) { this.bg = bg; this.title = title; }
        String key(String page) { return "card:" + page + "/" + title; }
    }

    /** Cards stacked one under another in a column: the cards that can swap places. */
    static final class Run {
        final List<Card> cards = new ArrayList<>();
    }

    /**
     * Puts the cards on a built page in the saved order and takes out hidden ones (shown dimmed while editing).
     * Only cards with a title move, and only among the cards stacked right under one another in their column.
     * Returns the runs, for dragging.
     */
    static List<Run> arrange(List<Widget> ws, String page) {
        List<Card> cards = new ArrayList<>();
        Map<Widget, Card> owner = new HashMap<>();
        for (Widget w : ws) {
            if (!(w instanceof Widgets.CardBg bg) || bg.h <= 0) continue;
            cards.add(new Card(bg, null));
        }
        if (cards.isEmpty()) return List.of();
        for (Widget w : ws) {
            if (w instanceof Widgets.CardBg) continue;
            Card best = null;
            for (Card c : cards) {
                Widgets.CardBg b = c.bg;
                if (w.x >= b.x && w.x + w.w <= b.x + b.w + 1 && w.y >= b.y && w.y < b.y + b.h
                        && (best == null || b.w * b.h < best.bg.w * best.bg.h)) best = c;
            }
            if (best != null) { best.members.add(w); owner.put(w, best); }
        }
        List<Card> titled = new ArrayList<>();
        for (Card c : cards) {
            String title = null;
            int ty = Integer.MAX_VALUE;
            for (Widget m : c.members) if (m instanceof Widgets.Heading h && m.y < ty) { title = h.text; ty = m.y; }
            Card t = new Card(c.bg, title);
            t.members.addAll(c.members);
            titled.add(t);
        }

        // runs: same column, each card right under the one before
        titled.sort(java.util.Comparator.<Card>comparingInt(c -> c.bg.x).thenComparingInt(c -> c.bg.w).thenComparingInt(c -> c.bg.y));
        List<Run> runs = new ArrayList<>();
        Run run = null;
        Card prev = null;
        for (Card c : titled) {
            boolean joins = prev != null && prev.bg.x == c.bg.x && prev.bg.w == c.bg.w
                    && Math.abs(c.bg.y - (prev.bg.y + prev.bg.h + Layout.CARD_GAP)) <= 2;
            if (!joins) { run = new Run(); runs.add(run); }
            run.cards.add(c);
            prev = c;
        }

        Set<Widget> removed = new HashSet<>();
        for (Run r : runs) {
            List<Card> old = new ArrayList<>(r.cards);
            int top = old.get(0).bg.y, oldBottom = old.get(old.size() - 1).bg.y + old.get(old.size() - 1).bg.h;
            List<Card> now = sort("cards:" + page, old, c -> c.title);
            List<Card> shown = new ArrayList<>();
            for (Card c : now) {
                if (c.title != null && gone(c.key(page))) {
                    removed.add(c.bg);
                    removed.addAll(c.members);
                } else {
                    shown.add(c);
                }
            }
            int y = top;
            for (Card c : shown) {
                int dy = y - c.bg.y;
                if (dy != 0) {
                    c.bg.y += dy;
                    for (Widget m : c.members) m.y += dy;
                }
                y += c.bg.h + Layout.CARD_GAP;
            }
            int newBottom = shown.isEmpty() ? top - Layout.CARD_GAP : y - Layout.CARD_GAP;
            int delta = newBottom - oldBottom;
            if (delta != 0) {
                int rx = old.get(0).bg.x, rw = old.get(0).bg.w;
                for (Widget w : ws) {
                    if (owner.containsKey(w) && r.cards.contains(owner.get(w))) continue;
                    if (w instanceof Widgets.CardBg && contains(r, w)) continue;
                    if (w.y >= oldBottom && w.x < rx + rw && w.x + w.w > rx) w.y += delta;
                }
            }
            r.cards.clear();
            r.cards.addAll(shown);
        }
        if (!removed.isEmpty()) ws.removeAll(removed);
        return runs;
    }

    private static boolean contains(Run r, Widget bg) {
        for (Card c : r.cards) if (c.bg == bg) return true;
        return false;
    }
}

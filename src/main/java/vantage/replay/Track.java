package vantage.replay;

import vantage.data.FightRecord;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Growing recording of one fight, one sample per game tick (20 per second): position, look direction,
 * head turn, crouch, swing, hurt flash and held item for you and your opponent, plus hit events.
 * Positions are relative to where the fight started; the absolute start point is kept separately so
 * the 3D replay can put the fighters back in the world, and is never exported.
 */
public final class Track {
    public static final int MAX_SAMPLES = 6000; // 5 minutes

    // flag bits per sample
    public static final int F_YOU_SWING = 1, F_OPP_SWING = 2, F_YOU_CROUCH = 4, F_OPP_CROUCH = 8, F_YOU_HURT = 16, F_OPP_HURT = 32;

    /** One fighter at one moment. */
    public record Snap(double x, double y, double z, float yaw, float pitch, float head, String item) {}

    public int n;
    private int[] t = new int[512];
    private float[] px = new float[512], py = new float[512], pz = new float[512];
    private float[] ox = new float[512], oy = new float[512], oz = new float[512];
    private short[] pyaw = new short[512], oyaw = new short[512];
    private float[] ppitch = new float[512], opitch = new float[512], phead = new float[512], ohead = new float[512];
    private byte[] fl = new byte[512], pi = new byte[512], oi = new byte[512];
    /** Health of each fighter per sample, in half-hearts (1.3.4-beta.8 on); -1 when unknown. */
    private float[] ph = new float[512], oh = new float[512];
    private final List<String> items = new ArrayList<>();
    /** Your HUD (hotbar, hunger, XP, armour) each time it changed: the sample and the line (see ReplayHud). */
    private final List<Integer> hudAt = new ArrayList<>();
    private final List<String> hud = new ArrayList<>();
    public static final int MAX_EXTRAS = 8;
    private final List<FightRecord.Extra> extras = new ArrayList<>();

    public int ne;
    private int[] et = new int[32];
    private byte[] ek = new byte[32];
    private byte[] eq = new byte[32];
    private float[] er = new float[32];
    private byte[] eg = new byte[32];
    /** The saved fight this recording went into, so late hit registration results still reach it. */
    private FightRecord exported;

    private static float r2(double v) { return Math.round(v * 100.0) / 100f; }
    private static float r1(double v) { return Math.round(v * 10.0) / 10f; }

    private byte item(String id) {
        if (id == null || id.isEmpty()) return -1;
        int i = items.indexOf(id);
        if (i < 0) {
            if (items.size() >= 120) return -1;
            items.add(id);
            i = items.size() - 1;
        }
        return (byte) i;
    }

    public void sample(int tMs, Snap you, Snap opp, int flags) {
        if (n >= MAX_SAMPLES) return;
        if (n == t.length) grow(n * 2);
        t[n] = tMs;
        px[n] = r2(you.x()); py[n] = r2(you.y()); pz[n] = r2(you.z());
        ox[n] = r2(opp.x()); oy[n] = r2(opp.y()); oz[n] = r2(opp.z());
        pyaw[n] = (short) Math.round(you.yaw());
        oyaw[n] = (short) Math.round(opp.yaw());
        ppitch[n] = r1(you.pitch()); opitch[n] = r1(opp.pitch());
        phead[n] = r1(you.head()); ohead[n] = r1(opp.head());
        fl[n] = (byte) flags;
        pi[n] = item(you.item());
        oi[n] = item(opp.item());
        ph[n] = -1;
        oh[n] = -1;
        n++;
    }

    /** Both fighters' health for the sample just taken (-1 when unknown). */
    public void health(float you, float opp) {
        if (n == 0) return;
        ph[n - 1] = you < 0 ? -1 : r1(you);
        oh[n - 1] = opp < 0 ? -1 : r1(opp);
    }

    /** Your HUD for the sample just taken; kept only when it changed. */
    public void hud(String line) {
        if (n == 0 || line == null) return;
        if (!hud.isEmpty() && hud.get(hud.size() - 1).equals(line)) return;
        hudAt.add(n - 1);
        hud.add(line);
    }

    /** A new nearby player; returns its slot, or -1 when the limit is reached. */
    public int addExtra(String name, String uuid, String[] gear) {
        if (extras.size() >= MAX_EXTRAS) return -1;
        FightRecord.Extra e = new FightRecord.Extra();
        e.name = name;
        e.uuid = uuid;
        e.gear = gear;
        int cap = t.length;
        e.x = new float[cap]; e.y = new float[cap]; e.z = new float[cap];
        e.pitch = new float[cap]; e.head = new float[cap];
        e.yaw = new short[cap];
        e.fl = new byte[cap]; e.item = new byte[cap];
        extras.add(e);
        return extras.size() - 1;
    }

    /** Fills a nearby player's entry for the sample just taken. */
    public void extra(int slot, Snap s, int flags) {
        if (slot < 0 || slot >= extras.size() || n == 0) return;
        int i = n - 1;
        FightRecord.Extra e = extras.get(slot);
        e.x[i] = r2(s.x()); e.y[i] = r2(s.y()); e.z[i] = r2(s.z());
        e.yaw[i] = (short) Math.round(s.yaw());
        e.pitch[i] = r1(s.pitch());
        e.head[i] = r1(s.head());
        e.fl[i] = (byte) (flags | FightRecord.Extra.X_PRESENT);
        e.item[i] = item(s.item());
    }

    private void grow(int cap) {
        for (FightRecord.Extra e : extras) {
            e.x = Arrays.copyOf(e.x, cap); e.y = Arrays.copyOf(e.y, cap); e.z = Arrays.copyOf(e.z, cap);
            e.pitch = Arrays.copyOf(e.pitch, cap); e.head = Arrays.copyOf(e.head, cap);
            e.yaw = Arrays.copyOf(e.yaw, cap); e.fl = Arrays.copyOf(e.fl, cap); e.item = Arrays.copyOf(e.item, cap);
        }
        t = Arrays.copyOf(t, cap);
        px = Arrays.copyOf(px, cap); py = Arrays.copyOf(py, cap); pz = Arrays.copyOf(pz, cap);
        ox = Arrays.copyOf(ox, cap); oy = Arrays.copyOf(oy, cap); oz = Arrays.copyOf(oz, cap);
        pyaw = Arrays.copyOf(pyaw, cap); oyaw = Arrays.copyOf(oyaw, cap);
        ppitch = Arrays.copyOf(ppitch, cap); opitch = Arrays.copyOf(opitch, cap);
        phead = Arrays.copyOf(phead, cap); ohead = Arrays.copyOf(ohead, cap);
        fl = Arrays.copyOf(fl, cap); pi = Arrays.copyOf(pi, cap); oi = Arrays.copyOf(oi, cap);
        ph = Arrays.copyOf(ph, cap); oh = Arrays.copyOf(oh, cap);
    }

    /**
     * Bits in the tier slot of a "you took damage" event (kind 1), filled in once the opponent's reach is
     * known (a few ticks after the hit). Fights from before 1.3 have 0 there: not measured.
     */
    public static final int T_MEASURED = 1, T_LONG = 2, T_CRIT = 4, T_SPRINT = 8;

    /**
     * kind 0 = you hit them (with tier and reach), 1 = you took damage (T_* bits and their reach),
     * 2 = you missed, 3/4 = jump reset ok/failed. Returns the event's index, or -1.
     */
    public int event(int tMs, int kind, int tier, double reach) {
        if (ne == et.length) {
            int cap = ne * 2;
            et = Arrays.copyOf(et, cap); ek = Arrays.copyOf(ek, cap);
            eq = Arrays.copyOf(eq, cap); er = Arrays.copyOf(er, cap);
            eg = Arrays.copyOf(eg, cap);
        }
        et[ne] = tMs;
        ek[ne] = (byte) kind;
        eq[ne] = (byte) tier;
        er[ne] = (float) (Math.round(reach * 100.0) / 100.0);
        return ne++;
    }

    /** Whether the server registered one of your hits (HitReg.REG_*), which arrives a moment after the hit. */
    public void setReg(int i, int result) {
        if (i < 0 || i >= ne) return;
        eg[i] = (byte) result;
        FightRecord r = exported;
        if (r != null && r.eg != null && i < r.eg.length) {
            r.eg[i] = (byte) result;
            vantage.data.Store.touch();
        }
    }

    /** The tier slot of an event (0 when out of range). */
    public int tier(int i) { return i < 0 || i >= ne ? 0 : eq[i]; }

    /** Fills in an event recorded earlier (the opponent's reach on a hit, once it has been measured). */
    public void update(int i, int tier, double reach) {
        if (i < 0 || i >= ne) return;
        eq[i] = (byte) tier;
        er[i] = (float) (Math.round(reach * 100.0) / 100.0);
    }

    public void exportTo(FightRecord r, int maxT) {
        int m = 0;
        while (m < n && t[m] <= maxT) m++;
        if (m < 2) return;
        int e = 0;
        while (e < ne && et[e] <= maxT) e++;
        r.t = Arrays.copyOf(t, m);
        r.px = Arrays.copyOf(px, m); r.py = Arrays.copyOf(py, m); r.pz = Arrays.copyOf(pz, m);
        r.ox = Arrays.copyOf(ox, m); r.oy = Arrays.copyOf(oy, m); r.oz = Arrays.copyOf(oz, m);
        r.pyaw = Arrays.copyOf(pyaw, m); r.oyaw = Arrays.copyOf(oyaw, m);
        r.ppitch = Arrays.copyOf(ppitch, m); r.opitch = Arrays.copyOf(opitch, m);
        r.phead = Arrays.copyOf(phead, m); r.ohead = Arrays.copyOf(ohead, m);
        r.fl = Arrays.copyOf(fl, m); r.pi = Arrays.copyOf(pi, m); r.oi = Arrays.copyOf(oi, m);
        r.ph = Arrays.copyOf(ph, m); r.oh = Arrays.copyOf(oh, m);
        r.items = items.toArray(new String[0]);
        int h = 0;
        while (h < hudAt.size() && hudAt.get(h) < m) h++;
        if (h > 0) {
            r.hudAt = new int[h];
            r.hud = new String[h];
            for (int k = 0; k < h; k++) { r.hudAt[k] = hudAt.get(k); r.hud[k] = hud.get(k); }
        }
        if (!extras.isEmpty()) {
            r.extras = new FightRecord.Extra[extras.size()];
            for (int k = 0; k < extras.size(); k++) {
                FightRecord.Extra s = extras.get(k), d = new FightRecord.Extra();
                d.name = s.name; d.uuid = s.uuid; d.gear = s.gear;
                d.x = Arrays.copyOf(s.x, m); d.y = Arrays.copyOf(s.y, m); d.z = Arrays.copyOf(s.z, m);
                d.pitch = Arrays.copyOf(s.pitch, m); d.head = Arrays.copyOf(s.head, m);
                d.yaw = Arrays.copyOf(s.yaw, m); d.fl = Arrays.copyOf(s.fl, m); d.item = Arrays.copyOf(s.item, m);
                r.extras[k] = d;
            }
        }
        r.et = Arrays.copyOf(et, e); r.ek = Arrays.copyOf(ek, e);
        r.eq = Arrays.copyOf(eq, e); r.er = Arrays.copyOf(er, e);
        r.eg = Arrays.copyOf(eg, e);
        exported = r;
    }
}

package vantage.replay;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Records the blocks of a fight while it happens.
 *
 * - From the first hit, every 16x16x16 section within the capture distance of each fighter (up to 8
 *   chunks out, from a little below them to a little above) is copied, nearest first, so the arena is
 *   saved as it was during the fight and never after a teleport or a map change.
 * - Sections are re-read in rotation (the ones the fighters stand in every tick); anything placed or
 *   broken is logged with its time, so the replay builds and breaks blocks in step with the fight.
 *
 * All of this runs under a small time budget per tick (about 1.5 ms in all), so a big capture never
 * causes a lag spike. Sections are read straight from the chunk (no per-block world lookups) and block
 * ids come from an int table (no boxing), which keeps the garbage collector quiet during a fight.
 */
public final class WorldTape {
    private static final int MAX_SECTIONS = 1600;
    // 1.3.9-beta.1: halved (was 0.8 and 1.5 ms), so a fight's first seconds don't take frames from the game
    private static final long CAPTURE_BUDGET_NS = 400_000;    // new sections, per tick
    private static final long TOTAL_BUDGET_NS = 750_000;      // everything, per tick (hot sections always run)
    private static final int NEAR_DIFF_PER_TICK = 3, FAR_DIFF_PER_TICK = 1;
    private static final int MAX_CHANGES = 80_000;

    private static final class Sec {
        final int x, y, z;                    // world block coords of the section's corner
        final short[] cur = new short[4096];  // latest read
        Sec(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
    }

    private final ClientLevel level;
    private final int ox, oy, oz;             // block the fight started on
    private final int radius, below, above;   // chunks, sections, sections
    private final List<String> palette = new ArrayList<>();
    private final Map<BlockState, Integer> ids = new HashMap<>();
    private final Map<Long, Sec> secs = new HashMap<>();
    private final List<Sec> order = new ArrayList<>();
    private final ArrayDeque<Long> want = new ArrayDeque<>();
    private final Set<Long> wanted = new HashSet<>();
    /** Game-wide block state id -> palette id + 1 (0 = not seen yet). */
    private int[] fast = new int[4096];
    private final long[] lastCentre = {Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE};
    private final List<Sec> hot = new ArrayList<>();
    private final List<Sec> near = new ArrayList<>();
    private int farCursor, nearCursor;

    // changes
    private int nc;
    private int[] ct = new int[256], cx = new int[256], cy = new int[256], cz = new int[256];
    private short[] cv = new short[256];
    private final Map<Long, Short> startValues = new HashMap<>();

    /** Column offsets within the radius, nearest first. */
    private final int[][] columns;

    public WorldTape(ClientLevel level, int ox, int oy, int oz, int radiusChunks, int belowBlocks, int aboveBlocks) {
        this.level = level;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.radius = Math.max(1, Math.min(8, radiusChunks));
        this.below = Math.max(1, (belowBlocks + 15) / 16);
        this.above = Math.max(1, (aboveBlocks + 15) / 16);
        List<int[]> cols = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) cols.add(new int[]{dx, dz});
        cols.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        columns = cols.toArray(new int[0][]);
    }

    private static long key(int sx, int sy, int sz) {
        return ((long) (sx & 0x3FFFFF) << 42) | ((long) (sz & 0x3FFFFF) << 20) | (sy & 0xFFFFF);
    }

    private int id(BlockState s) {
        int g = Block.BLOCK_STATE_REGISTRY.getId(s);
        if (g >= 0 && g < fast.length && fast[g] != 0) return fast[g] - 1;
        Integer i = ids.get(s);
        if (i == null) {
            if (palette.size() >= 30_000) return 0;
            i = palette.size();
            palette.add(Arena.encode(s));
            ids.put(s, i);
        }
        if (g >= 0 && g < 1 << 20) {
            if (g >= fast.length) fast = Arrays.copyOf(fast, Math.max(g + 1, fast.length * 2));
            fast[g] = i + 1;
        }
        return i;
    }

    public boolean sameLevel(ClientLevel l) { return l == level; }

    /** Whether a point is plausibly part of this fight (not a lobby or respawn point far away). */
    public boolean near(double x, double z) {
        int r = radius * 16 + 32;
        return Math.abs(x - ox) <= r && Math.abs(z - oz) <= r;
    }

    public int sections() { return secs.size(); }

    /**
     * Records around a fighter (slot 0 = you, 1 = opponent, 2+ = others). Asks for every section in
     * range the first time the fighter enters a new section; marks the sections they stand in as hot.
     */
    public void around(int slot, double x, double y, double z) {
        int sx = (int) Math.floor(x) >> 4, sy = (int) Math.floor(y) >> 4, sz = (int) Math.floor(z) >> 4;
        Sec here = secs.get(key(sx, sy, sz)), under = secs.get(key(sx, sy - 1, sz));
        if (here != null && !hot.contains(here)) hot.add(here);
        if (under != null && !hot.contains(under)) hot.add(under);
        // the sections right around the fighter are re-read more often than far ones
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                for (int dy = -1; dy <= 1; dy++) {
                    Sec s = secs.get(key(sx + dx, sy + dy, sz + dz));
                    if (s != null && !near.contains(s)) near.add(s);
                }

        long centre = key(sx, sy, sz);
        if (slot < lastCentre.length) {
            if (lastCentre[slot] == centre) return;
            lastCentre[slot] = centre;
        }
        // nearest columns first; within a column, the fighter's level first, then down, then up
        for (int[] c : columns) {
            request(sx + c[0], sy, sz + c[1]);
            for (int d = 1; d <= Math.max(below, above); d++) {
                if (d <= below) request(sx + c[0], sy - d, sz + c[1]);
                if (d <= above) request(sx + c[0], sy + d, sz + c[1]);
            }
        }
    }

    private void request(int sx, int sy, int sz) {
        long k = key(sx, sy, sz);
        if (secs.containsKey(k) || wanted.contains(k) || secs.size() + want.size() >= MAX_SECTIONS) return;
        want.add(k);
        wanted.add(k);
    }

    public void tick(int tMs) {
        long startNs = System.nanoTime();
        // the sections the fighters stand in: every tick, so blocks placed under them are timed right
        for (Sec s : hot) read(s, tMs);
        hot.clear();
        // copy newly wanted sections, within the time budget (at least one per tick)
        long capStart = System.nanoTime();
        int done = 0;
        while (!want.isEmpty() && (done < 1 || System.nanoTime() - capStart < CAPTURE_BUDGET_NS)) {
            long k = want.poll();
            wanted.remove(k);
            int sx = (int) (k >> 42), sz = (int) (k << 22 >> 42), sy = (int) (k << 44 >> 44);
            if (!level.getChunkSource().hasChunk(sx, sz)) continue; // not loaded: asked again when the fighter moves
            Sec s = new Sec(sx << 4, sy << 4, sz << 4);
            read(s, -1);
            secs.put(k, s);
            order.add(s);
            done++;
        }
        // look for placed and broken blocks further out, while there is time left this tick
        int n = 0;
        for (; n < NEAR_DIFF_PER_TICK && n < near.size() && System.nanoTime() - startNs < TOTAL_BUDGET_NS; n++) {
            read(near.get((nearCursor + n) % near.size()), tMs);
        }
        nearCursor += n;
        near.clear();
        for (n = 0; n < FAR_DIFF_PER_TICK && !order.isEmpty() && System.nanoTime() - startNs < TOTAL_BUDGET_NS; n++) {
            farCursor = (farCursor + 1) % order.size();
            read(order.get(farCursor), tMs);
        }
    }

    /** Reads a section. tMs < 0: first copy. Otherwise logs differences from the last read. */
    private void read(Sec s, int tMs) {
        boolean first = tMs < 0;
        if (!first && !level.getChunkSource().hasChunk(s.x >> 4, s.z >> 4)) return; // unloaded is not a change
        short[] cur = s.cur;
        LevelChunkSection sec = section(s);
        // outside the world's height reads as void air, like Level.getBlockState; an empty section as air
        short empty = sec == null ? (short) id(Blocks.VOID_AIR.defaultBlockState())
                : sec.hasOnlyAir() ? (short) id(Blocks.AIR.defaultBlockState()) : -1;
        if (first && empty >= 0) {
            Arrays.fill(cur, empty);
            return;
        }
        int i = 0;
        // most blocks in a row are the same state (air, stone...): its id is looked up again only when it changes
        BlockState lastState = null;
        short lastId = 0;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++, i++) {
                    short v;
                    if (empty >= 0) v = empty;
                    else {
                        BlockState st = sec.getBlockState(x, y, z);
                        if (st != lastState) { lastState = st; lastId = (short) id(st); }
                        v = lastId;
                    }
                    if (first) {
                        cur[i] = v;
                    } else if (cur[i] != v) {
                        int rx = s.x + x - ox, ry = s.y + y - oy, rz = s.z + z - oz;
                        startValues.putIfAbsent(Arena.pack(rx, ry, rz), cur[i]); // value before its first change
                        cur[i] = v;
                        log(tMs, rx, ry, rz, v);
                    }
                }
            }
        }
    }

    /** The chunk section behind a Sec, or null when it lies outside the world's height. */
    private LevelChunkSection section(Sec s) {
        LevelChunk c = level.getChunk(s.x >> 4, s.z >> 4);
        int idx = c.getSectionIndexFromSectionY(s.y >> 4);
        if (idx < 0 || idx >= c.getSections().length) return null;
        return c.getSection(idx);
    }

    private void log(int t, int x, int y, int z, short v) {
        if (nc >= MAX_CHANGES) return;
        if (nc == ct.length) {
            int cap = nc * 2;
            ct = Arrays.copyOf(ct, cap); cx = Arrays.copyOf(cx, cap); cy = Arrays.copyOf(cy, cap);
            cz = Arrays.copyOf(cz, cap); cv = Arrays.copyOf(cv, cap);
        }
        ct[nc] = t; cx[nc] = x; cy[nc] = y; cz[nc] = z; cv[nc] = v;
        nc++;
    }

    /**
     * The arena: each section as it was at the start of the fight, plus the changes. Built from the
     * latest copy with every changed position set back to the value it had before its first change.
     */
    public Arena finish() {
        if (secs.isEmpty()) return null;
        Arena a = new Arena();
        a.palette.addAll(palette);
        Map<Long, Arena.Region> byCorner = new HashMap<>();
        for (Sec s : order) {
            Arena.Region r = new Arena.Region(s.x - ox, s.y - oy, s.z - oz, 16, 16, 16, s.cur.clone());
            a.regions.add(r);
            byCorner.put(Arena.pack(r.x(), r.y(), r.z()), r);
        }
        for (Map.Entry<Long, Short> e : startValues.entrySet()) {
            long k = e.getKey();
            int x = (int) (k >> 38), z = (int) (k << 26 >> 38), y = (int) (k << 52 >> 52);
            int cx0 = Math.floorDiv(x + ox, 16) * 16 - ox, cy0 = Math.floorDiv(y + oy, 16) * 16 - oy, cz0 = Math.floorDiv(z + oz, 16) * 16 - oz;
            Arena.Region r = byCorner.get(Arena.pack(cx0, cy0, cz0));
            if (r == null) continue;
            r.data()[((y - cy0) * 16 + (z - cz0)) * 16 + (x - cx0)] = e.getValue();
        }
        a.nc = nc;
        a.ct = Arrays.copyOf(ct, nc); a.cx = Arrays.copyOf(cx, nc); a.cy = Arrays.copyOf(cy, nc);
        a.cz = Arrays.copyOf(cz, nc); a.cv = Arrays.copyOf(cv, nc);
        return a;
    }
}

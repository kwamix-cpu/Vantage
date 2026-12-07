package vantage.replay;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import vantage.compat.Mc;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The blocks of a fight: the area around both fighters as it was when they got there, plus every block
 * placed or broken during the fight, with the time it happened. Recorded by {@link WorldTape}.
 *
 * On playback, {@link Stage} places them as client-only blocks (only your game sees them; the server
 * never hears about it), plays the block changes in time with the fight, and puts every block back
 * exactly as it was when the replay closes.
 */
public final class Arena {
    private static final int MAGIC_V1 = 0x56415231; // 1.7.0: one box captured at the end of the fight
    private static final int MAGIC_V2 = 0x56415232; // 1.8.0: sections captured during the fight + changes
    private static final long PLACE_BUDGET_NS = 25_000_000; // per tick while building
    /**
     * Redraw only. UPDATE_KNOWN_SHAPE matters: without it every placed or removed block re-shapes its
     * neighbours (fences, panes, walls, stairs, snowy grass...), so they no longer match what we placed
     * and were skipped when putting things back, leaving ghost blocks in the sky after a replay.
     */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** A box of blocks; x fastest, then z, then y. Position relative to the block the fight started on. */
    public record Region(int x, int y, int z, int sx, int sy, int sz, short[] data) {
        int size() { return sx * sy * sz; }
    }

    /** Block states as "minecraft:oak_stairs[facing=north,half=bottom]". */
    public final List<String> palette = new ArrayList<>();
    public final List<Region> regions = new ArrayList<>();
    /** Block changes during the fight, in time order: time (ms), relative position, new palette index. */
    public int nc;
    public int[] ct = new int[0], cx = new int[0], cy = new int[0], cz = new int[0];
    public short[] cv = new short[0];

    public int blockCount() {
        int n = 0;
        for (Region r : regions) n += r.size();
        return n;
    }

    // ------------------------------------------------------------------ files

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("vantage").resolve("arenas");
    }

    /** Writes to a temporary file first, so a replay opened mid-write never reads half a file. */
    public void save(String name) throws Exception {
        Files.createDirectories(dir());
        Path tmp = dir().resolve(name + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(
                new GZIPOutputStream(Files.newOutputStream(tmp)), 1 << 16))) {
            out.writeInt(MAGIC_V2);
            out.writeInt(palette.size());
            for (String p : palette) out.writeUTF(p);
            out.writeInt(regions.size());
            for (Region r : regions) {
                out.writeInt(r.x()); out.writeInt(r.y()); out.writeInt(r.z());
                out.writeInt(r.sx()); out.writeInt(r.sy()); out.writeInt(r.sz());
                writeRle(out, r.data());
            }
            out.writeInt(nc);
            for (int i = 0; i < nc; i++) {
                out.writeInt(ct[i]);
                out.writeInt(cx[i]); out.writeInt(cy[i]); out.writeInt(cz[i]);
                out.writeShort(cv[i]);
            }
        }
        Files.move(tmp, dir().resolve(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static void writeRle(DataOutputStream out, short[] d) throws Exception {
        int i = 0;
        while (i < d.length) {
            short v = d[i];
            int n = 1;
            while (i + n < d.length && d[i + n] == v && n < 65535) n++;
            out.writeShort(v);
            out.writeShort(n);
            i += n;
        }
    }

    private static short[] readRle(DataInputStream in, int size) throws Exception {
        short[] d = new short[size];
        int i = 0;
        while (i < size) {
            short v = in.readShort();
            int n = in.readUnsignedShort();
            for (int k = 0; k < n && i < size; k++) d[i++] = v;
        }
        return d;
    }

    public static Arena load(String name) {
        if (name == null) return null;
        Path f = dir().resolve(name);
        if (!Files.exists(f)) return null;
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(f)))) {
            int magic = in.readInt();
            Arena a = new Arena();
            if (magic == MAGIC_V2) {
                int np = in.readInt();
                for (int k = 0; k < np; k++) a.palette.add(in.readUTF());
                int nr = in.readInt();
                for (int k = 0; k < nr; k++) {
                    int x = in.readInt(), y = in.readInt(), z = in.readInt();
                    int sx = in.readInt(), sy = in.readInt(), sz = in.readInt();
                    a.regions.add(new Region(x, y, z, sx, sy, sz, readRle(in, sx * sy * sz)));
                }
                a.nc = in.readInt();
                a.ct = new int[a.nc]; a.cx = new int[a.nc]; a.cy = new int[a.nc]; a.cz = new int[a.nc];
                a.cv = new short[a.nc];
                for (int i = 0; i < a.nc; i++) {
                    a.ct[i] = in.readInt();
                    a.cx[i] = in.readInt(); a.cy[i] = in.readInt(); a.cz[i] = in.readInt();
                    a.cv[i] = in.readShort();
                }
                return a;
            }
            if (magic == MAGIC_V1) {
                int sx = in.readInt(), sy = in.readInt(), sz = in.readInt();
                int mx = in.readInt(), my = in.readInt(), mz = in.readInt();
                int np = in.readInt();
                for (int k = 0; k < np; k++) a.palette.add(in.readUTF());
                a.regions.add(new Region(mx, my, mz, sx, sy, sz, readRle(in, sx * sy * sz)));
                return a;
            }
            return null;
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Could not read arena {}", name, e);
            return null;
        }
    }

    /** Deletes on the IO thread, after any save of the same file that is still queued. */
    public static void delete(String name) {
        if (name == null) return;
        vantage.data.Io.run(() -> {
            try {
                Files.deleteIfExists(dir().resolve(name));
            } catch (Exception ignored) {
            }
        });
    }

    // ------------------------------------------------------------------ block states <-> text

    public static String encode(BlockState s) {
        String key = BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
        String text = s.toString(); // "Block{minecraft:stone}[a=b,c=d]"
        int open = text.lastIndexOf('[');
        return open >= 0 && text.endsWith("]") ? key + text.substring(open) : key;
    }

    private static Method blockLookup;
    private static boolean lookupSearched;

    private static Block block(String key) {
        try {
            if (!lookupSearched) {
                lookupSearched = true;
                for (String name : new String[]{"getValue", "get"}) {
                    for (Method m : BuiltInRegistries.BLOCK.getClass().getMethods()) {
                        if (blockLookup == null && m.getName().equals(name) && m.getParameterCount() == 1
                                && m.getParameterTypes()[0].isAssignableFrom(Mc.ID_CLASS)) blockLookup = m;
                    }
                }
                if (blockLookup == null) vantage.Vantage.LOG.warn("Arena: no block lookup method found on the block registry");
            }
            if (blockLookup == null) return null;
            Object o = blockLookup.invoke(BuiltInRegistries.BLOCK, Mc.parseId(key));
            if (o instanceof Optional<?> opt) o = opt.orElse(null);
            if (o != null && !(o instanceof Block)) o = o.getClass().getMethod("value").invoke(o);
            return o instanceof Block b ? b : null;
        } catch (Throwable t) {
            vantage.Vantage.LOG.debug("Arena: block lookup failed for {}", key, t);
            return null;
        }
    }

    public static BlockState decode(String text) {
        int open = text.indexOf('[');
        String key = open < 0 ? text : text.substring(0, open);
        Block b = block(key);
        if (b == null) return null;
        BlockState s = b.defaultBlockState();
        if (open >= 0 && text.endsWith("]")) {
            for (String kv : text.substring(open + 1, text.length() - 1).split(",")) {
                int eq = kv.indexOf('=');
                if (eq <= 0) continue;
                Property<?> p = b.getStateDefinition().getProperty(kv.substring(0, eq));
                if (p != null) s = with(s, p, kv.substring(eq + 1));
            }
        }
        return s;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String value) {
        Optional<T> v = p.getValue(value);
        return v.isPresent() ? s.setValue(p, v.get()) : s;
    }

    /** Decodes the whole palette once. Entries that cannot be decoded are null (left as they are). */
    public BlockState[] decodePalette() {
        BlockState[] pal = new BlockState[palette.size()];
        int bad = 0;
        for (int i = 0; i < pal.length; i++) {
            pal[i] = decode(palette.get(i));
            if (pal[i] == null) bad++;
        }
        if (bad > 0) vantage.Vantage.LOG.warn("Arena: {} of {} block types could not be read back", bad, pal.length);
        return pal;
    }

    // ------------------------------------------------------------------ where to play

    /**
     * Whether the world around (bx, by, bz) is the same place this fight happened: the blocks it ended
     * with (non-air ones, sampled) must mostly match what is there now. A dimension or coordinates
     * match is not enough; servers reuse both for different maps.
     */
    public boolean matchesWorld(ClientLevel level, int bx, int by, int bz, BlockState[] pal) {
        Map<Long, Short> end = finalChanges();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // sample among solid blocks only, so a sparse map (a void bridge arena) still gets enough samples
        boolean[] solidId = new boolean[pal.length];
        for (int i = 0; i < pal.length; i++) solidId[i] = pal[i] != null && !pal[i].isAir();
        int solid = 0;
        for (Region r : regions)
            for (short v : r.data()) if (v >= 0 && v < solidId.length && solidId[v]) solid++;
        int step = Math.max(1, solid / 6000);
        int checked = 0, same = 0, k = 0;
        for (Region r : regions) {
            for (int i = 0; i < r.size(); i++) {
                short v = r.data()[i];
                if (v < 0 || v >= solidId.length || !solidId[v] || k++ % step != 0) continue;
                int want = endIndex(r, i, end);
                if (want < 0 || want >= pal.length || pal[want] == null || pal[want].isAir()) continue;
                int x = r.x() + i % r.sx(), z = r.z() + (i / r.sx()) % r.sz(), y = r.y() + i / (r.sx() * r.sz());
                if (!level.getChunkSource().hasChunk((bx + x) >> 4, (bz + z) >> 4)) return false;
                p.set(bx + x, by + y, bz + z);
                checked++;
                if (level.getBlockState(p) == pal[want]) same++;
            }
        }
        return checked >= 30 && same >= checked * 0.85;
    }

    private static int endIndex(Region r, int i, Map<Long, Short> end) {
        if (end.isEmpty()) return r.data()[i];
        int x = r.x() + i % r.sx(), z = r.z() + (i / r.sx()) % r.sz(), y = r.y() + i / (r.sx() * r.sz());
        Short ch = end.get(pack(x, y, z));
        return ch != null ? ch : r.data()[i];
    }

    /** The last state each changed position ended with. */
    private Map<Long, Short> finalChanges() {
        Map<Long, Short> m = new HashMap<>();
        for (int i = 0; i < nc; i++) m.put(pack(cx[i], cy[i], cz[i]), cv[i]);
        return m;
    }

    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ} over all regions, relative. */
    public int[] bounds() {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Region r : regions) {
            b[0] = Math.min(b[0], r.x()); b[1] = Math.min(b[1], r.y()); b[2] = Math.min(b[2], r.z());
            b[3] = Math.max(b[3], r.x() + r.sx() - 1); b[4] = Math.max(b[4], r.y() + r.sy() - 1); b[5] = Math.max(b[5], r.z() + r.sz() - 1);
        }
        return b;
    }

    // ------------------------------------------------------------------ staging in the world

    /** Places the arena as client-only blocks, replays the block changes, and puts everything back after. */
    public static final class Stage {
        private final ClientLevel level;
        private final Arena a;
        private final int baseX, baseY, baseZ;
        private final BlockState[] pal;
        private final BlockState[][] before;
        /** True when the arena was rebuilt in the sky: nothing real lives there, so put it all back. */
        private final boolean inSky;
        /** What was in the world at positions a change touched that the starting blocks did not cover. */
        private final Map<Long, BlockState> untracked = new HashMap<>();
        private int region, placedInRegion, placedTotal;
        private final int total;
        private boolean restored;

        // block changes: positions they touch, what was there at the start, and how far we've played
        private final Map<Long, Short> baseAt = new HashMap<>();
        private int applied;          // changes applied so far
        private int appliedUpTo = -1; // time they were applied up to

        Stage(ClientLevel level, Arena a, int baseX, int baseY, int baseZ, BlockState[] pal, boolean inSky) {
            this.level = level;
            this.inSky = inSky;
            this.a = a;
            this.baseX = baseX;
            this.baseY = baseY;
            this.baseZ = baseZ;
            this.pal = pal;
            before = new BlockState[a.regions.size()][];
            for (int i = 0; i < before.length; i++) before[i] = new BlockState[a.regions.get(i).size()];
            total = a.blockCount();
            for (int i = 0; i < a.nc; i++) {
                long key = pack(a.cx[i], a.cy[i], a.cz[i]);
                if (!baseAt.containsKey(key)) baseAt.put(key, startValue(a.cx[i], a.cy[i], a.cz[i]));
            }
        }

        private short startValue(int x, int y, int z) {
            for (Region r : a.regions) {
                int lx = x - r.x(), ly = y - r.y(), lz = z - r.z();
                if (lx >= 0 && ly >= 0 && lz >= 0 && lx < r.sx() && ly < r.sy() && lz < r.sz()) {
                    return r.data()[(ly * r.sz() + lz) * r.sx() + lx];
                }
            }
            return -1;
        }

        boolean done() { return region >= a.regions.size(); }

        float progress() { return total == 0 ? 1 : placedTotal / (float) total; }

        int changes() { return a.nc; }

        /** Places the next batch of the starting blocks. */
        void step() {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            long startNs = System.nanoTime();
            while (region < a.regions.size() && System.nanoTime() - startNs < PLACE_BUDGET_NS) {
                Region r = a.regions.get(region);
                BlockState[] bf = before[region];
                int end = Math.min(r.size(), placedInRegion + 4096);
                for (int i = placedInRegion; i < end; i++) {
                    int idx = r.data()[i];
                    BlockState s = idx >= 0 && idx < pal.length ? pal[idx] : null;
                    if (s == null) continue;
                    p.set(baseX + r.x() + i % r.sx(), baseY + r.y() + i / (r.sx() * r.sz()), baseZ + r.z() + (i / r.sx()) % r.sz());
                    BlockState now = level.getBlockState(p);
                    bf[i] = now;
                    if (now != s) level.setBlock(p, s, FLAGS);
                }
                placedTotal += end - placedInRegion;
                placedInRegion = end;
                if (placedInRegion >= r.size()) {
                    region++;
                    placedInRegion = 0;
                }
            }
        }

        private BlockState state(int idx) { return idx >= 0 && idx < pal.length ? pal[idx] : null; }

        private void set(int x, int y, int z, int idx) {
            BlockState s = state(idx);
            if (s == null) return;
            BlockPos p = new BlockPos(baseX + x, baseY + y, baseZ + z);
            BlockState now = level.getBlockState(p);
            if (now == s) return;
            long key = pack(x, y, z);
            Short start = baseAt.get(key);
            // a position we did not place at the start: remember what the world had there
            if ((start == null || state(start) == null) && !untracked.containsKey(key)) untracked.put(key, now);
            level.setBlock(p, s, FLAGS);
        }

        private void putBackUntracked(long key) {
            BlockState orig = untracked.get(key);
            if (orig == null) return;
            int x = (int) (key >> 38), z = (int) (key << 26 >> 38), y = (int) (key << 52 >> 52);
            BlockPos p = new BlockPos(baseX + x, baseY + y, baseZ + z);
            if (level.getBlockState(p) != orig) level.setBlock(p, orig, FLAGS);
        }

        /** Brings the blocks to how they were at time t (ms into the fight). */
        void playTo(double t) {
            if (!done() || a.nc == 0) return;
            if (t < appliedUpTo) {
                // going back: undo every change, then replay up to t
                for (Map.Entry<Long, Short> e : baseAt.entrySet()) {
                    long k = e.getKey();
                    int x = (int) (k >> 38), z = (int) (k << 26 >> 38), y = (int) (k << 52 >> 52);
                    if (state(e.getValue()) == null) putBackUntracked(k);
                    else set(x, y, z, e.getValue());
                }
                applied = 0;
            }
            while (applied < a.nc && a.ct[applied] <= t) {
                set(a.cx[applied], a.cy[applied], a.cz[applied], a.cv[applied]);
                applied++;
            }
            appliedUpTo = (int) t;
        }

        /** Puts every block back as it was. */
        void restore() {
            if (restored) return;
            restored = true;
            // undo the fight's changes first, so every position holds what we placed
            appliedUpTo = Integer.MAX_VALUE;
            playTo(-1);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int ri = 0; ri < a.regions.size(); ri++) {
                Region r = a.regions.get(ri);
                BlockState[] bf = before[ri];
                for (int i = 0; i < r.size(); i++) {
                    if (bf[i] == null) continue;
                    int idx = r.data()[i];
                    BlockState placed = idx >= 0 && idx < pal.length ? pal[idx] : null;
                    p.set(baseX + r.x() + i % r.sx(), baseY + r.y() + i / (r.sx() * r.sz()), baseZ + r.z() + (i / r.sx()) % r.sz());
                    if (placed == null || placed == bf[i]) continue;
                    BlockState now = level.getBlockState(p);
                    if (now == bf[i]) continue;
                    // On the real spot, only put back blocks still as we left them (the server may have
                    // updated some since). In the sky nothing real is there, so always clear it.
                    if (inSky || now == placed) level.setBlock(p, bf[i], FLAGS);
                }
            }
            for (Long k : untracked.keySet()) putBackUntracked(k);
            untracked.clear();
        }
    }
}

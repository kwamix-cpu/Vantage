package vantage.replay;

import vantage.data.FightRecord;
import vantage.data.Store;
import vantage.ui.Theme;
import vantage.config.Prefs;
import vantage.combat.HitQuality;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import vantage.compat.Mc;

/**
 * Records the 3D replay to an MP4 with ffmpeg. Every frame the world has finished drawing (before
 * any menus or controls are drawn on top), the picture is copied off the graphics card and piped into
 * ffmpeg as raw video. Frames are placed by their real time, so the video plays at the right speed even
 * if the game's frame rate wobbles; dropped frames are filled by repeating the previous one.
 */
public final class ReplayRecorder {
    public static final int[] FPS = {30, 60};
    public static final String[] QUALITY = {"Small", "Normal", "High"};
    private static final int[] CRF = {26, 20, 16};
    private static final int POOL = 6;
    /** Buffer usage: map for reading + copy destination (the same flags Minecraft's screenshots use). */
    private static final int USAGE_READBACK = com.mojang.blaze3d.buffers.GpuBuffer.USAGE_MAP_READ | com.mojang.blaze3d.buffers.GpuBuffer.USAGE_COPY_DST;

    public static ReplayRecorder active;

    private record Frame(byte[] data, int repeat) {}

    private final int width, height, fps, frameBytes;
    private final Path file;
    private final Process process;
    private final OutputStream out;
    private final BlockingQueue<Frame> queue = new ArrayBlockingQueue<>(POOL);
    private final BlockingQueue<byte[]> free = new ArrayBlockingQueue<>(POOL);
    private final Thread writer;
    private final long startNanos = System.nanoTime();
    private long framesWritten;
    private volatile boolean stopping;
    private final java.util.concurrent.atomic.AtomicBoolean finishing = new java.util.concurrent.atomic.AtomicBoolean();
    private volatile String error;
    public int dropped;

    private ReplayRecorder(int width, int height, int fps, Path file, Process process) {
        this.width = width;
        this.height = height;
        this.fps = fps;
        this.frameBytes = width * height * 4;
        this.file = file;
        this.process = process;
        this.out = process.getOutputStream();
        for (int i = 0; i < POOL; i++) free.add(new byte[frameBytes]);
        writer = new Thread(this::writeLoop, "Vantage video writer");
        writer.setDaemon(true);
        writer.start();
    }

    public static Path videosDir() {
        return FabricLoader.getInstance().getGameDir().resolve("vantage-videos");
    }

    // ------------------------------------------------------------------ finding ffmpeg

    /** The ffmpeg to use, or null if none can be found. */
    public static String findFfmpeg() {
        List<String> tries = new ArrayList<>();
        String set = Prefs.Replay.FFMPEG.get();
        if (set != null && !set.isBlank()) tries.add(set.trim());
        Path cfg = FabricLoader.getInstance().getConfigDir().resolve("vantage");
        tries.add(cfg.resolve("ffmpeg.exe").toString());
        tries.add(cfg.resolve("ffmpeg").toString());
        tries.add("ffmpeg");
        String local = System.getenv("LOCALAPPDATA");
        if (local != null) tries.add(local + "\\Microsoft\\WinGet\\Links\\ffmpeg.exe");
        tries.add("C:\\ffmpeg\\bin\\ffmpeg.exe");
        tries.add("C:\\Program Files\\ffmpeg\\bin\\ffmpeg.exe");
        tries.add("C:\\ProgramData\\chocolatey\\bin\\ffmpeg.exe");
        String home = System.getProperty("user.home");
        if (home != null) tries.add(home + "\\scoop\\shims\\ffmpeg.exe");
        tries.add("/opt/homebrew/bin/ffmpeg");
        tries.add("/usr/local/bin/ffmpeg");
        tries.add("/usr/bin/ffmpeg");
        for (String t : tries) {
            if (!t.equals("ffmpeg") && !new File(t).isFile()) continue;
            try {
                Process p = new ProcessBuilder(t, "-hide_banner", "-version").redirectErrorStream(true).start();
                p.getInputStream().readAllBytes();
                if (p.waitFor(5, TimeUnit.SECONDS) && p.exitValue() == 0) return t;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static volatile String cachedFfmpeg;
    private static volatile boolean searched, searching;

    /** For the menu: looks for ffmpeg in the background so the menu never freezes. */
    public static String ffmpegStatus() {
        if (!searched && !searching) {
            searching = true;
            Thread t = new Thread(() -> {
                cachedFfmpeg = findFfmpeg();
                searched = true;
                searching = false;
            }, "Vantage ffmpeg search");
            t.setDaemon(true);
            t.start();
        }
        if (!searched) return "Checking...";
        return cachedFfmpeg != null ? "Found" : "Not found (see /vantage ffmpeg)";
    }

    public static void forgetSearch() { searched = false; }

    /** From the last background search; never starts a process (safe to call every frame). */
    public static boolean ffmpegFound() { return searched && cachedFfmpeg != null; }

    /** Searches on a background thread and hands the result (path or null) back on the game thread. */
    public static void findFfmpegAsync(java.util.function.Consumer<String> then) {
        Thread t = new Thread(() -> {
            String f = findFfmpeg();
            cachedFfmpeg = f;
            searched = true;
            Minecraft.getInstance().execute(() -> then.accept(f));
        }, "Vantage ffmpeg search");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ start and stop

    /** Starts recording. Returns why it could not start, or null. */
    public static String start(String fightName) {
        if (active != null) return "Already recording.";
        String ffmpeg = searched && cachedFfmpeg != null ? cachedFfmpeg : findFfmpeg();
        cachedFfmpeg = ffmpeg;
        searched = true;
        if (ffmpeg == null) {
            return "ffmpeg not found. Install it (winget install ffmpeg), put ffmpeg.exe in config/vantage, or run /vantage ffmpeg <path>.";
        }
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
        if (w < 16 || h < 16) return "The game window is too small to record.";
        int fps = FPS[Prefs.Replay.VIDEO_FPS.i()];
        int crf = CRF[Prefs.Replay.VIDEO_QUALITY.i()];
        try {
            Files.createDirectories(videosDir());
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            String safe = fightName.replaceAll("[^A-Za-z0-9_-]", "_");
            Path file = videosDir().resolve("vantage-" + safe + "-" + stamp + ".mp4");
            Path log = videosDir().resolve("ffmpeg-last.log");
            List<String> cmd = List.of(ffmpeg, "-y", "-hide_banner",
                    "-f", "rawvideo", "-pix_fmt", "rgba", "-s", w + "x" + h, "-r", String.valueOf(fps), "-i", "-",
                    // the picture comes off the graphics card upside down; H.264 needs even sizes
                    "-vf", "vflip,scale=trunc(iw/2)*2:trunc(ih/2)*2",
                    "-c:v", "libx264", "-preset", "veryfast", "-crf", String.valueOf(crf),
                    "-pix_fmt", "yuv420p", "-movflags", "+faststart", file.toString());
            Process p = new ProcessBuilder(cmd)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(log.toFile())
                    .start();
            active = new ReplayRecorder(w, h, fps, file, p);
            return null;
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Could not start ffmpeg", e);
            return "Could not start ffmpeg: " + e.getMessage();
        }
    }

    public long elapsedMs() { return (System.nanoTime() - startNanos) / 1_000_000; }

    /** Stops recording; ffmpeg finishes the file in the background and Vantage says when it's saved. */
    public void stop() {
        stopping = true;
        if (active == this) active = null;
        if (!finishing.compareAndSet(false, true)) return;
        Thread t = new Thread(this::finish, "Vantage video finish");
        t.setDaemon(true);
        t.start();
    }

    private void finish() {
        Minecraft mc = Minecraft.getInstance();
        try {
            writer.join(15000);
            try {
                out.close();
            } catch (Exception ignored) {
            }
            boolean done = process.waitFor(10, TimeUnit.MINUTES);
            boolean ok = done && process.exitValue() == 0 && error == null && Files.size(file) > 0;
            mc.execute(() -> {
                if (mc.player == null) return;
                if (ok) {
                    Mc.chat(Component.literal("\u00a75[Vantage] \u00a7fSaved video \u00a7a" + file.getFileName()
                            + (dropped > 0 ? " \u00a77(" + dropped + " frames repeated)" : "")));
                    FightExport.open(file.getParent());
                } else {
                    Mc.chat(Component.literal("\u00a7c[Vantage] The video could not be saved"
                            + (error != null ? ": " + error : "") + ". See vantage-videos/ffmpeg-last.log."));
                }
            });
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Video finish failed", e);
            process.destroy();
        }
    }

    // ------------------------------------------------------------------ frames

    /** Called once per rendered frame, after the world and before any menus. */
    public static void onWorldRendered() {
        ReplayRecorder r = active;
        if (r == null || r.stopping) return;
        try {
            r.capture();
        } catch (Throwable t) {
            vantage.Vantage.LOG.warn("Frame capture failed, stopping the recording", t);
            r.error = "frame capture failed (" + t.getClass().getSimpleName() + ")";
            r.stop();
        }
    }

    private void capture() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow().getWidth() != width || mc.getWindow().getHeight() != height) {
            error = "the window was resized";
            stop();
            return;
        }
        long at = System.nanoTime();
        com.mojang.blaze3d.systems.GpuDevice device = com.mojang.blaze3d.systems.RenderSystem.getDevice();
        com.mojang.blaze3d.systems.CommandEncoder encoder = device.createCommandEncoder();
        com.mojang.blaze3d.buffers.GpuBuffer buffer = device.createBuffer(() -> "Vantage video frame", USAGE_READBACK, (long) frameBytes);
        encoder.copyTextureToBuffer(mc.getMainRenderTarget().getColorTexture(), buffer, 0L, () -> {
            com.mojang.blaze3d.buffers.GpuBuffer.MappedView view = null;
            try {
                view = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, true, false);
                deliver(view.data(), at);
            } catch (Throwable t) {
                vantage.Vantage.LOG.debug("frame readback failed", t);
            } finally {
                if (view != null) view.close();
                buffer.close();
            }
        }, 0);
    }

    /** Hands a finished frame to the writer, repeated as often as needed to keep real time. */
    private void deliver(ByteBuffer data, long atNanos) {
        if (stopping || data.remaining() < frameBytes) return;
        long due = (atNanos - startNanos) * fps / 1_000_000_000L + 1; // frames that should exist by now
        long repeat = due - framesWritten;
        if (repeat <= 0) return;                                      // ahead of time: skip this one
        repeat = Math.min(repeat, fps * 2L);                          // never pad more than 2 s after a stall
        byte[] buf = free.poll();
        if (buf == null) { dropped += (int) repeat; framesWritten += repeat; return; } // writer is behind
        data.get(buf, 0, frameBytes);
        if (repeat > 1) dropped += (int) (repeat - 1);
        framesWritten += repeat;
        if (!queue.offer(new Frame(buf, (int) repeat))) free.offer(buf);
    }

    private void writeLoop() {
        try {
            while (!stopping || !queue.isEmpty()) {
                Frame f = queue.poll(100, TimeUnit.MILLISECONDS);
                if (f == null) continue;
                for (int i = 0; i < f.repeat(); i++) out.write(f.data(), 0, frameBytes);
                free.offer(f.data());
            }
            out.flush();
        } catch (Exception e) {
            if (error == null) error = "ffmpeg stopped taking frames";
            Minecraft.getInstance().execute(this::stop);
        }
    }
}

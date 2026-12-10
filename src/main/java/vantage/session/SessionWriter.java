package vantage.session;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/**
 * Streams a session to disk on its own thread, so hours of play never sit in memory. Records go into
 * gzip parts of a few minutes each (a crash loses at most the part being written, and the rest stays
 * readable); meta.json is rewritten at every part so the session list always shows the current length.
 *
 * Record: int time (ms since the start), byte type, int length, then the packet's bytes.
 */
public final class SessionWriter {
    /** Most bytes waiting for the disk before new records are dropped (the game never waits for the disk). */
    private static final long MAX_PENDING = 256L * 1024 * 1024;
    private static final long PART_MS = 5 * 60_000L;

    private record Rec(int t, byte type, byte[] data) {}

    private static final Rec END = new Rec(0, (byte) 0, new byte[0]);

    public final SessionInfo info;
    private final LinkedBlockingQueue<Rec> queue = new LinkedBlockingQueue<>();
    private final AtomicLong pending = new AtomicLong();
    private final Thread thread;
    private volatile boolean closed;
    private DataOutputStream out;
    private long partStartT = -1;
    private long written;

    public SessionWriter(SessionInfo info) throws IOException {
        this.info = info;
        Files.createDirectories(info.dir);
        SessionFiles.writeInfo(info);
        thread = new Thread(this::run, "Vantage session writer");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        thread.start();
    }

    /** Queues a record (any thread). */
    public void add(int t, int type, byte[] data) {
        if (closed) return;
        if (pending.get() > MAX_PENDING) {
            info.dropped++;
            return;
        }
        pending.addAndGet(data.length + 9);
        queue.add(new Rec(t, (byte) type, data));
    }

    public void close() {
        if (closed) return;
        closed = true;
        queue.add(END);
    }

    /** Waits for everything to be written (shutdown). */
    public void join(long ms) {
        try {
            thread.join(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private static final class FastGzip extends GZIPOutputStream {
        FastGzip(OutputStream o) throws IOException {
            super(o, 1 << 16);
            def.setLevel(Deflater.BEST_SPEED + 2);
        }
    }

    private void openPart() throws IOException {
        if (out != null) out.close();
        out = new DataOutputStream(new FastGzip(Files.newOutputStream(SessionFiles.part(info.dir, info.parts))));
        info.parts++;
        info.bytes = written;
        SessionFiles.writeInfo(info);
    }

    private void run() {
        try {
            while (true) {
                Rec r = queue.poll(500, TimeUnit.MILLISECONDS);
                if (r == null) continue;
                if (r == END) break;
                pending.addAndGet(-(r.data.length + 9));
                if (out == null || r.t - partStartT >= PART_MS) {
                    closePartSize();
                    openPart();
                    partStartT = r.t;
                }
                out.writeInt(r.t);
                out.writeByte(r.type);
                out.writeInt(r.data.length);
                out.write(r.data);
                info.durationMs = Math.max(info.durationMs, r.t);
            }
        } catch (Exception e) {
            vantage.Vantage.LOG.warn("Session recording stopped writing", e);
        } finally {
            try {
                if (out != null) out.close();
            } catch (IOException ignored) {
            }
            closePartSize();
            info.complete = true;
            SessionFiles.writeInfo(info);
            try {
                SessionFiles.trim(info.dir);
            } catch (Throwable t) {
                vantage.Vantage.LOG.warn("Could not trim old sessions", t);
            }
        }
    }

    /** Adds up the finished parts' sizes on disk. */
    private void closePartSize() {
        long sum = 0;
        for (int i = 0; i < info.parts; i++) {
            try {
                sum += Files.size(SessionFiles.part(info.dir, i));
            } catch (IOException ignored) {
            }
        }
        written = sum;
        info.bytes = sum;
    }
}

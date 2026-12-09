package vantage.session;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;

/** Reads a session's records back in order, part after part, a record at a time. */
public final class SessionReader implements AutoCloseable {
    public record Rec(int t, int type, byte[] data) {}

    private final SessionInfo info;
    private int part;
    private DataInputStream in;
    private Rec peeked;
    private boolean done;

    public SessionReader(SessionInfo info) {
        this.info = info;
    }

    /** The next record without taking it, or null at the end. */
    public Rec peek() {
        if (peeked == null && !done) peeked = read();
        return peeked;
    }

    public Rec next() {
        Rec r = peek();
        peeked = null;
        return r;
    }

    private Rec read() {
        while (true) {
            try {
                if (in == null) {
                    if (part >= Math.max(info.parts, 1) && !Files.exists(SessionFiles.part(info.dir, part))) {
                        done = true;
                        return null;
                    }
                    Path p = SessionFiles.part(info.dir, part++);
                    if (!Files.exists(p)) continue;
                    in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(p), 1 << 16), 1 << 16));
                }
                int t = in.readInt();
                int type = in.readByte();
                int len = in.readInt();
                if (len < 0 || len > 64 * 1024 * 1024) throw new IOException("bad record length " + len);
                byte[] data = new byte[len];
                in.readFully(data);
                return new Rec(t, type, data);
            } catch (EOFException e) {
                closePart();       // end of this part (or a part cut short by a crash): go on to the next
            } catch (IOException e) {
                vantage.Vantage.LOG.warn("Session part {} could not be read further", part - 1, e);
                closePart();
            }
        }
    }

    private void closePart() {
        try {
            if (in != null) in.close();
        } catch (IOException ignored) {
        }
        in = null;
    }

    @Override
    public void close() {
        closePart();
        done = true;
    }
}

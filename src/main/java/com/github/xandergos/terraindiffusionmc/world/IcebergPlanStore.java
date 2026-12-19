package com.github.xandergos.terraindiffusionmc.world;

import com.github.xandergos.terraindiffusionmc.pipeline.IcebergPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The iceberg plan of every region a world has used, saved in the world folder ({@code orogeny/iceberg_plans.bin}) so a
 * region's plan never changes once a chunk has been built from it (Dec 18: Calvin's ice island cut in half along a
 * straight line, where chunks made from two different builds of the same region's plan met; see
 * {@link IcebergPlan#write}).
 *
 * <p>An append-only file: a header (magic, version, world seed, world scale), then one record per region (region
 * coordinates, then the plan as {@link IcebergPlan#write} writes it), each appended and flushed as soon as the plan is
 * built. Empty plans are saved too, since "no bergs here" is as much a decision as a field. On opening, every record is
 * read into memory (an empty region costs one map entry; tens of thousands are a few MB at most). A record cut short by
 * a crash is dropped and the file truncated back to the last whole record.
 *
 * <p>Used only for the world's own seed and scale: if the explorer switches the seed, plans for the other seed are not
 * saved.
 */
public final class IcebergPlanStore {
    private static final Logger LOG = LoggerFactory.getLogger(IcebergPlanStore.class);

    private static final int MAGIC = 0x4F474942;   // "OGIB"
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 4 + 4 + 8 + 4;

    private static final Object LOCK = new Object();
    private static volatile Store current;

    private IcebergPlanStore() {
    }

    private record Store(Path file, long seed, int scale, Map<Long, IcebergPlan> plans, FileChannel channel) {}

    /** Opens (or creates) the store of the world in {@code worldRoot}. Closes any store open before. */
    public static void open(Path worldRoot, long seed, int scale) {
        synchronized (LOCK) {
            close();
            Path file = worldRoot.resolve("orogeny").resolve("iceberg_plans.bin");
            try {
                Files.createDirectories(file.getParent());
                Map<Long, IcebergPlan> plans = new ConcurrentHashMap<>();
                long good = load(file, seed, scale, plans);
                FileChannel ch = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                        StandardOpenOption.READ);
                if (good < 0) {
                    // New file, or one for another seed or scale (the world was replaced under the same name): start over.
                    ch.truncate(0);
                    ByteBuffer h = ByteBuffer.allocate(HEADER_BYTES);
                    h.putInt(MAGIC).putInt(VERSION).putLong(seed).putInt(scale).flip();
                    ch.position(0);
                    while (h.hasRemaining()) ch.write(h);
                    plans.clear();
                } else {
                    if (ch.size() > good) {
                        LOG.warn("Orogeny: iceberg plans file ended in a partial record (crash?); dropped {} bytes",
                                ch.size() - good);
                        ch.truncate(good);
                    }
                    ch.position(good);
                }
                ch.force(false);
                current = new Store(file, seed, scale, plans, ch);
                LOG.info("Orogeny: iceberg plans for {} regions loaded from {}", plans.size(), file);
            } catch (IOException e) {
                LOG.error("Orogeny: can't open the iceberg plans file {}; plans won't be saved this session", file, e);
                current = null;
            }
        }
    }

    /** Reads every whole record into {@code plans}; returns the offset after the last one, or −1 to start a new file. */
    private static long load(Path file, long seed, int scale, Map<Long, IcebergPlan> plans) throws IOException {
        if (!Files.exists(file) || Files.size(file) < HEADER_BYTES) return -1;
        try (InputStream raw = Files.newInputStream(file);
             CountingInput counted = new CountingInput(new BufferedInputStream(raw));
             DataInputStream in = new DataInputStream(counted)) {
            if (in.readInt() != MAGIC || in.readInt() != VERSION) {
                LOG.warn("Orogeny: {} isn't an iceberg plans file of this version; starting a new one", file);
                return -1;
            }
            long s = in.readLong();
            int sc = in.readInt();
            if (s != seed || sc != scale) {
                LOG.warn("Orogeny: {} belongs to seed {} scale {}, this world is seed {} scale {}; starting a new one",
                        file, s, sc, seed, scale);
                return -1;
            }
            long good = counted.count;
            while (true) {
                try {
                    int ri = in.readInt(), rj = in.readInt();
                    IcebergPlan p = IcebergPlan.read(in);
                    plans.put(key(ri, rj), p);
                    good = counted.count;
                } catch (EOFException e) {
                    return good;
                } catch (IOException e) {
                    LOG.warn("Orogeny: bad record in {} after byte {}: {}; keeping the plans before it", file, good, e.toString());
                    return good;
                }
            }
        }
    }

    /** Closes the open store, if any (server stopping). Everything is already on disk. */
    public static void close() {
        synchronized (LOCK) {
            Store s = current;
            current = null;
            if (s == null) return;
            try {
                s.channel().force(true);
                s.channel().close();
            } catch (IOException e) {
                LOG.warn("Orogeny: closing the iceberg plans file: {}", e.toString());
            }
        }
    }

    /** Whether plans for this seed and scale are being saved. */
    public static boolean active(long seed, int scale) {
        Store s = current;
        return s != null && s.seed() == seed && s.scale() == scale;
    }

    /** The saved plan of region (ri, rj) for this seed and scale, or null if there is none (or no store for them). */
    public static IcebergPlan get(long seed, int scale, int ri, int rj) {
        Store s = current;
        if (s == null || s.seed() != seed || s.scale() != scale) return null;
        return s.plans().get(key(ri, rj));
    }

    /**
     * Saves region (ri, rj)'s plan unless one is already saved, and returns the plan to use: the one already saved if
     * there was one (so every caller agrees on the first), otherwise {@code plan}. Without a store for this seed and
     * scale, returns {@code plan} unchanged.
     */
    public static IcebergPlan putIfAbsent(long seed, int scale, int ri, int rj, IcebergPlan plan) {
        synchronized (LOCK) {
            Store s = current;
            if (s == null || s.seed() != seed || s.scale() != scale) return plan;
            long key = key(ri, rj);
            IcebergPlan old = s.plans().get(key);
            if (old != null) return old;
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeInt(ri);
                out.writeInt(rj);
                plan.write(out);
                out.flush();
                ByteBuffer buf = ByteBuffer.wrap(bytes.toByteArray());
                FileChannel ch = s.channel();
                while (buf.hasRemaining()) ch.write(buf);
            } catch (IOException e) {
                // Still use it for the rest of this session; it just won't survive a restart.
                LOG.warn("Orogeny: couldn't save the iceberg plan of region ({}, {}): {}", ri, rj, e.toString());
            }
            s.plans().put(key, plan);
            return plan;
        }
    }

    private static long key(int ri, int rj) {
        return ((long) ri << 32) ^ (rj & 0xffffffffL);
    }

    /** Counts the bytes read through it, so the loader knows where the last whole record ends. */
    private static final class CountingInput extends java.io.FilterInputStream {
        long count;

        CountingInput(InputStream in) {
            super(in);
        }

        @Override public int read() throws IOException {
            int b = super.read();
            if (b >= 0) count++;
            return b;
        }

        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) count += n;
            return n;
        }

        @Override public long skip(long n) throws IOException {
            long k = super.skip(n);
            count += k;
            return k;
        }
    }
}

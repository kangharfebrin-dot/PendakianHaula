// Optional local check for Haula releases. Both archives stay in RAM.
// Measure the actual Kotlin reader before Android optimization. No file I/O in the timed loops.
import id.haula.trail.MapPages;
import kotlin.Unit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class BenchMap {
    private static final int SIZE = 93_786_558;
    private static final String SHA = "6cd421d5fb6632b5ab67a3e244d128de8f07709ce7ed1dd02d150e8508935e80";
    private static final int ROUNDS = 8;

    private record Archive(byte[] bytes, int page) {
        static Archive load(String path, int expected) throws IOException {
            try (ZipFile apk = new ZipFile(path)) {
                ZipEntry asset = Objects.requireNonNull(apk.getEntry("assets/indonesia.map"));
                check(asset.getMethod() == ZipEntry.STORED && asset.getSize() <= SIZE);
                byte[] packed = apk.getInputStream(asset).readAllBytes();
                ByteBuffer header = ByteBuffer.wrap(packed);
                int page = header.getInt(4);
                check((page == 65536 || page == 131072) && header.getInt(8) == SIZE);
                check(expected == 0 || page == expected);
                return new Archive(packed, page);
            }
        }

        MapPages open(int[] reads) {
            MapPages reader = MapPages.Companion.open(bytes.length, (at, dest) -> {
                reads[0]++;
                dest.put(bytes, Math.toIntExact(at), dest.remaining());
                return Unit.INSTANCE;
            });
            check(reader != null && reader.getLogicalSize() == SIZE);
            reads[0] = 0;
            return reader;
        }

        byte[] decode() throws Exception {
            MapPages reader = open(new int[1]);
            try {
                ByteBuffer out = ByteBuffer.allocate(SIZE);
                // Non-aligned requests also exercise reads across page boundaries.
                while (out.hasRemaining()) reader.read(out, out.position(), Math.min(13_007, out.remaining()));
                check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(out.array())).equals(SHA));
                return out.array();
            } finally {
                reader.close();
            }
        }
    }

    private static void check(boolean valid) {
        if (!valid) throw new IllegalStateException("Unexpected map or inconsistent read");
    }

    private static int pointer(ByteBuffer raw, int at) {
        // Logical size is below 2^32. Discard the water flag on each five-byte entry.
        check((raw.get(at) & 127) == 0);
        return raw.getInt(at + 1);
    }

    private record Query(int index, int data, int size) {}

    private static Query[][] samples(byte[] source) {
        ByteBuffer raw = ByteBuffer.wrap(source);
        int end = 24 + raw.getInt(20);
        int base = Math.toIntExact(raw.getLong(end - 16));
        check(raw.getLong(end - 8) + base == SIZE && raw.get(end - 19) == 14);
        int count = pointer(raw, base) / 5;
        int[] occupied = new int[count];
        int n = 0;
        for (int i = 0; i < count - 1; i++) {
            int position = base + 5 * i;
            if (pointer(raw, position) < pointer(raw, position + 5)) occupied[n++] = position;
        }
        Query[][] groups = {new Query[3000], new Query[300]};
        for (Query[] group : groups) {
            for (int i = 0; i < group.length; i++) {
                int sample = group.length == 300 ? i * n / 300 : (i / 150) * n / 20 + i % 150;
                int at = occupied[sample];
                int from = base + pointer(raw, at);
                int to = base + pointer(raw, at + 5);
                check(from < to && to <= SIZE);
                group[i] = new Query(at, from, to - from);
            }
        }
        return groups;
    }

    private static void verify(MapPages reader, byte[] raw, ByteBuffer out, int at, int count) {
        out.clear();
        reader.read(out, at, count);
        check(out.position() == count && Arrays.equals(raw, at, at + count, out.array(), 0, count));
    }

    private static double measure(Archive archive, byte[] raw, Query[] queries, int[] reads) {
        int max = Arrays.stream(queries).mapToInt(Query::size).max().orElseThrow();
        ByteBuffer temp = ByteBuffer.allocate(Math.max(10, max));
        MapPages reader = archive.open(reads);
        try {
            long started = System.nanoTime();
            for (Query q : queries) {
                verify(reader, raw, temp, q.index(), 10);
                verify(reader, raw, temp, q.data(), q.size());
            }
            return (System.nanoTime() - started) / 1_000_000.0;
        } finally {
            reader.close();
        }
    }

    public static void main(String[] args) throws Exception {
        check(args.length == 2);
        Archive[] archives = {Archive.load(args[0], 0), Archive.load(args[1], 131072)};
        byte[] raw = archives[0].decode();
        check(Arrays.equals(raw, archives[1].decode()));
        System.out.println("Kotlin MapPages: all " + SIZE + " bytes match, SHA-256 " + SHA);
        for (Query[] group : samples(raw)) {
            double[][] times = new double[2][ROUNDS];
            int[][] reads = new int[2][1];
            for (int r = -2; r < ROUNDS; r++) {
                for (int k = 0; k < 2; k++) {
                    int which = (r + k) & 1;
                    double ms = measure(archives[which], raw, group, reads[which]);
                    if (r >= 0) times[which][r] = ms;
                }
            }
            for (int i = 0; i < 2; i++) {
                Arrays.sort(times[i]);
                double median = (times[i][ROUNDS/2-1] + times[i][ROUNDS/2]) / 2;
                System.out.printf(Locale.ROOT, "%d KiB / %d blocks / %d page reads / median %.2f ms%n",
                        archives[i].page() / 1024, group.length, reads[i][0], median);
            }
        }
    }
}

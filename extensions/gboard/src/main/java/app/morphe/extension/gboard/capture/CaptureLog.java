package app.morphe.extension.gboard.capture;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Local JSON-lines log, one file per day, in the app's private directory. Old files are deleted on
 * open ({@code retentionDays}), and {@link #wipe()} deletes everything. Nothing here touches the
 * network. Callers pass only already-masked fields.
 */
public final class CaptureLog implements WordTracker.Sink {
    private final File dir;
    private final int retentionDays;
    private final String prefix;
    private BufferedWriter out;
    /** Lines successfully written since this object was created (diagnostics). */
    public volatile long linesWritten;
    /** Last write failure, or null (diagnostics). */
    public volatile String lastError;
    private String openDay;
    /** Line number within the open day file, so events keep their order when several share a second. */
    private long seq;

    public CaptureLog(File dir, int retentionDays) {
        this(dir, retentionDays, "cap-");
    }

    /** {@code prefix} is "cap-" for the main log and "words-" for the opt-in word samples. */
    public CaptureLog(File dir, int retentionDays, String prefix) {
        this.prefix = prefix;
        this.dir = dir;
        this.retentionDays = retentionDays;
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        purgeOld(System.currentTimeMillis());
    }

    /** Append one event. {@code kv} is alternating key, value pairs; values are Number or String. */
    public synchronized void event(long nowMs, String type, Object... kv) {
        try {
            String day = day(nowMs);
            if (!day.equals(openDay)) {
                close();
                File f = new File(dir, prefix + day + ".jsonl");
                seq = countLines(f);
                out = new BufferedWriter(new OutputStreamWriter(
                        new FileOutputStream(f, true), StandardCharsets.UTF_8));
                openDay = day;
            }
            // Timestamps are rounded down to the second; gaps are measured in memory, not from these.
            // "t" is Unix time in ms (UTC, rounded down to the second). "i" counts lines in the
            // day file from 0 and gives the true order when events share a second.
            StringBuilder sb = new StringBuilder("{\"t\":").append(nowMs / 1000 * 1000)
                    .append(",\"i\":").append(seq)
                    .append(",\"e\":").append(quote(type));
            for (int i = 0; i + 1 < kv.length; i += 2) {
                sb.append(',').append(quote(String.valueOf(kv[i]))).append(':');
                Object v = kv[i + 1];
                if (v instanceof Number || v instanceof Boolean) sb.append(v);
                else sb.append(quote(String.valueOf(v)));
            }
            out.write(sb.append("}\n").toString());
            out.flush();
            seq++;
            linesWritten++;
        } catch (IOException e) {
            // Logging must never break typing; keep the reason for the diagnostics panel.
            lastError = "log write: " + e;
        }
    }

    public synchronized void close() {
        try { if (out != null) out.close(); } catch (IOException ignored) { }
        out = null;
        openDay = null;
    }

    /** Delete every file of this log (only files with this log's prefix). */
    public synchronized void wipe() {
        close();
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) if (f.getName().startsWith(prefix)) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** Delete files whose day is older than the retention window. Returns how many were removed. */
    public synchronized int purgeOld(long nowMs) {
        long cutoff = nowMs - retentionDays * 86_400_000L;
        String cutoffDay = day(cutoff);
        int removed = 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        for (File f : files) {
            String n = f.getName();
            if (n.startsWith(prefix) && n.endsWith(".jsonl")) {
                String d = n.substring(prefix.length(), n.length() - 6);
                if (d.compareTo(cutoffDay) < 0 && f.delete()) removed++;
            }
        }
        return removed;
    }

    /**
     * "cap-20261208.jsonl" -> "gboard-capture-20261208.txt" and "words-20261208.jsonl" ->
     * "gboard-words-20261208.txt" (a .txt so file apps open it); null if not a log file.
     */
    public static String exportName(String logFileName) {
        if (logFileName == null || !logFileName.endsWith(".jsonl")) return null;
        if (logFileName.startsWith("cap-"))
            return "gboard-capture-" + logFileName.substring(4, logFileName.length() - 6) + ".txt";
        if (logFileName.startsWith("words-"))
            return "gboard-words-" + logFileName.substring(6, logFileName.length() - 6) + ".txt";
        return null;
    }

    private static long countLines(File f) {
        if (!f.exists()) return 0;
        long n = 0;
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) for (int k = 0; k < r; k++) if (buf[k] == '\n') n++;
        } catch (IOException e) {
            return 0;
        }
        return n;
    }

    private static String day(long ms) {
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.US);
        f.setTimeZone(TimeZone.getDefault());
        return f.format(new Date(ms));
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }
}

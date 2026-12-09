package app.morphe.extension.gboard.capture;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

/** Plain-text summary of the logs for the settings screen. Pure Java so it can be unit tested. */
public final class CaptureStats {
    private CaptureStats() {}

    public static String summarize(File dir) {
        int files = 0, tests = 0, commits = 0, changed = 0, kept = 0, abandoned = 0, deletes = 0, keys = 0, touches = 0, skipped = 0, undos = 0, samples = 0;
        long bytes = 0;
        File[] list = dir == null ? null : dir.listFiles();
        if (list != null) {
            for (File f : list) {
                if (CaptureLog.exportName(f.getName()) == null) continue;
                if (f.getName().startsWith("words-")) {
                    samples += countLines(f);
                    continue;
                }
                files++;
                bytes += f.length();
                try (BufferedReader r = new BufferedReader(new FileReader(f))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.contains("\"e\":\"commit\"")) {
                            commits++;
                            if (line.contains("\"outcome\":\"changed\"")) changed++;
                            else if (line.contains("\"outcome\":\"kept\"")) kept++;
                            else if (line.contains("\"outcome\":\"abandoned\"")) abandoned++;
                        } else if (line.contains("\"e\":\"delete\"")) deletes++;
                        else if (line.contains("\"e\":\"key\"")) keys++;
                        else if (line.contains("\"e\":\"autocorrect_undo\"")) undos++;
                        else if (line.contains("\"e\":\"touch\"")) touches++;
                        else if (line.contains("\"e\":\"skipped_field\"")) skipped++;
                        else if (line.contains("\"e\":\"test\"")) tests++;
                    }
                } catch (Exception ignored) {
                    // an unreadable file is just left out of the counts
                }
            }
        }
        if (files == 0) return "No data captured yet.";
        return files + " day file(s), " + (bytes / 1024) + " KB\n"
                + "Words finished: " + commits + " (kept " + kept + ", changed by autocorrect " + changed
                + ", abandoned " + abandoned + ")\n"
                + "Autocorrect undone: " + undos + "\n"
                + "Keys typed: " + keys + "\n"
                + "Single deletes: " + deletes + "\n"
                + "Touches: " + touches + "\n"
                + "Sensitive fields skipped: " + skipped
                + (samples > 0 ? "\nWord samples: " + samples : "")
                + (tests > 0 ? "\nTest lines: " + tests : "");
    }

    private static int countLines(File f) {
        int n = 0;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            while (r.readLine() != null) n++;
        } catch (Exception ignored) {
            // left out of the count
        }
        return n;
    }
}

package app.morphe.extension.gboard.capture;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Counters that show whether the hooks fire and the log is written, readable on the settings
 * screen without adb. Holds no typed content. Written to a small file (not SharedPreferences) so
 * the screen sees fresh values even if it runs in another process than the keyboard.
 * Pure Java so it can be unit tested.
 */
public final class CaptureDiag {
    static volatile int starts, finishes, selections, selectionsCaptured, touches, fieldsAllowed, fieldsSkipped;
    static volatile String hookClass = "(none yet)";
    static volatile boolean hookIsIme;
    static volatile String lastError = "none";
    static volatile String lastField = "(none yet)";
    static volatile long lastHookMs;

    private CaptureDiag() {}

    static void error(String where, Throwable t) {
        lastError = where + ": " + t.getClass().getSimpleName()
                + (t.getMessage() == null ? "" : " (" + t.getMessage() + ")");
    }

    public static String render(long linesWritten, String logError) {
        String when = lastHookMs == 0 ? "never"
                : new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(lastHookMs));
        return "Keyboard hooks since the keyboard last started:\n"
                + "  start " + starts + ", finish " + finishes + ", selection " + selections
                + " (captured " + selectionsCaptured + "), touch " + touches + "\n"
                + "  fields captured " + fieldsAllowed + ", skipped " + fieldsSkipped + "\n"
                + "  hooked class " + hookClass + (hookIsIme ? " (keyboard service)" : " (NOT the keyboard service)") + "\n"
                + "  last field: " + lastField + "\n"
                + "  last hook at " + when + "\n"
                + "Log lines written: " + linesWritten + "\n"
                + "Last error: " + (logError != null ? logError : lastError);
    }

    /** Save the current counters; never throws. */
    public static void flush(File file, long linesWritten, String logError) {
        if (file == null) return;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file, false), StandardCharsets.UTF_8)) {
            w.write(render(linesWritten, logError));
        } catch (Exception ignored) {
        }
    }

    /** What the keyboard last saved, or a hint if it never ran. */
    public static String read(File file) {
        try {
            if (file != null && file.exists()) {
                return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            return "Could not read diagnostics: " + e;
        }
        return "No keyboard activity recorded yet. Switch to the patched keyboard and type in any text field, then come back.";
    }
}

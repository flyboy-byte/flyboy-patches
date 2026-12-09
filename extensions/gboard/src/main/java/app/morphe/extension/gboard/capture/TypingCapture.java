package app.morphe.extension.gboard.capture;

import android.inputmethodservice.InputMethodService;
import android.util.Log;
import android.view.MotionEvent;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

import android.content.Context;

import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Entry points called from patched bytecode. Every entry point swallows all errors: a capture bug
 * must never crash or slow the keyboard.
 *
 * What is recorded (derived values only; see {@link WordTracker}): per key and delete, a gap
 * bucket; per word, its length, whether Gboard kept or changed it and the edit distance; per
 * field, the app package and category and typed/deleted counts; cursor jumps; and, only with "Record taps"
 * on, which half of the keyboard each touch landed on. No characters, key identities or exact
 * timings are written. Real words go only to the opt-in word samples.
 */
public final class TypingCapture {
    static final int RETENTION_DAYS = 14;
    static final int WORD_RETENTION_DAYS = 7;

    private static volatile CaptureLog log;
    private static volatile CaptureLog wordsLog;
    private static volatile long lastTouchMs = -1;
    private static volatile int keyboardWidth;
    private static volatile File logDir;
    private static volatile File diagFile;
    private static final String TAG = "TypingCapture";
    private static volatile boolean active;
    /** Whether the current field has been checked; cleared when the field finishes. */
    private static volatile boolean evaluated;
    private static volatile Window hookedWindow;
    private static volatile Window.Callback originalCallback;
    private static String composed = "";

    private static volatile WordTracker tracker;

    private TypingCapture() {}

    private static WordTracker tracker() {
        WordTracker w = tracker;
        if (w == null) {
            w = new WordTracker(log);
            tracker = w;
        }
        return w;
    }

    /** From onStartInputView(EditorInfo, boolean): decide whether this field may be captured. */
    public static void onStartInputView(Object self, EditorInfo info, boolean restarting) {
        try {
            CaptureDiag.starts++;
            CaptureDiag.lastHookMs = now();
            noteHookClass(self);
            if (!(self instanceof InputMethodService)) {
                flushDiag();
                return;
            }
            evaluateField((InputMethodService) self, info, "start");
        } catch (Throwable t) {
            active = false;
            CaptureDiag.error("start", t);
            Log.w(TAG, "start failed", t);
        }
        flushDiag();
    }

    /**
     * Decides whether the current field may be captured. Normally runs from onStartInputView,
     * but Gboard does not always route field starts through that method, so the first
     * selection update of a field also runs it when no start was seen.
     */
    private static void evaluateField(InputMethodService ime, EditorInfo info, String via) {
        evaluated = true;
        if (log == null) mainLog(logDir(ime));
        tracker().fieldStarted(now());
        tracker().setWordSink(CapturePrefs.wordSamples(ime) ? wordsLog() : null);
        if (info == null) {
            active = false;
            CaptureDiag.lastField = "skipped: no field info (" + via + ")";
            return;
        }
        boolean paused = CapturePrefs.paused(ime);
        String reason = paused ? "skipped: capture paused" : CaptureGuard.reason(info.inputType, info.imeOptions);
        CaptureDiag.lastField = reason + " (" + via + ")";
        active = "captured".equals(reason);
        composed = "";
        if (active) {
            CaptureDiag.fieldsAllowed++;
            log.event(now(), "field", "app", CaptureGuard.appCategory(info.packageName),
                    "pkg", info.packageName == null ? "" : info.packageName);
        } else {
            CaptureDiag.fieldsSkipped++;
            log.event(now(), "skipped_field"); // no package, no type: nothing about the field
        }
        if (active && CapturePrefs.recordTaps(ime)) {
            installTouchTap(ime);
        } else {
            removeTouchTap();
        }
        Log.i(TAG, via + ": captured=" + active + " lines=" + log.linesWritten);
    }

    /**
     * Logs live in the no-backup folder so Android backups never copy them. Files from older
     * builds in the regular files folder are moved over once.
     */
    static File logDir(Context ctx) {
        File dir = new File(ctx.getNoBackupFilesDir(), "capture");
        File old = new File(ctx.getFilesDir(), "capture");
        File[] files = old.listFiles();
        if (files != null && files.length > 0) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            for (File f : files) {
                //noinspection ResultOfMethodCallIgnored
                if (!f.renameTo(new File(dir, f.getName()))) f.delete();
            }
            //noinspection ResultOfMethodCallIgnored
            old.delete();
        }
        return dir;
    }

    /** The main log, shared with the settings screen so line numbers stay in order. */
    static synchronized CaptureLog mainLog(File dir) {
        CaptureLog l = log;
        if (l == null) {
            logDir = dir;
            l = new CaptureLog(dir, RETENTION_DAYS);
            log = l;
        }
        return l;
    }

    private static CaptureLog wordsLog() {
        CaptureLog w = wordsLog;
        if (w == null && logDir != null) {
            w = new CaptureLog(logDir, WORD_RETENTION_DAYS, "words-");
            wordsLog = w;
        }
        return w;
    }

    private static void noteHookClass(Object self) {
        if (self == null) return;
        CaptureDiag.hookClass = self.getClass().getName();
        CaptureDiag.hookIsIme = self instanceof InputMethodService;
        if (diagFile == null && self instanceof Context) {
            File dir = ((Context) self).getFilesDir();
            if (dir != null) diagFile = new File(dir, "capture-diag.txt");
        }
    }

    private static void flushDiag() {
        CaptureLog l = log;
        CaptureDiag.flush(diagFile, l == null ? 0 : l.linesWritten, l == null ? null : l.lastError);
    }

    /** From onFinishInput(). */
    public static void onFinishInput(Object self) {
        try {
            if (log != null) tracker().fieldEnded(now());
        } catch (Throwable ignored) {
        }
        active = false;
        evaluated = false;
        composed = "";
        CaptureDiag.finishes++;
        CaptureDiag.lastHookMs = now();
        noteHookClass(self);
        flushDiag();
        try {
            // Hourly mirror of the logs into Downloads/gboard-capture/ (see CaptureExport).
            if (self instanceof Context && logDir != null && CapturePrefs.autoExport((Context) self)) {
                CaptureExport.maybeExport((Context) self, logDir, now());
            }
        } catch (Throwable ignored) {
        }
    }

    /** From onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candStart, candEnd). */
    public static void onUpdateSelection(Object self, int oldSS, int oldSE,
                                         int newSS, int newSE, int candS, int candE) {
        try {
            CaptureDiag.selections++;
            CaptureDiag.lastHookMs = now();
            if (!(self instanceof InputMethodService)) return;
            InputMethodService ime = (InputMethodService) self;
            if (!evaluated) {
                noteHookClass(self);
                evaluateField(ime, ime.getCurrentInputEditorInfo(), "selection");
                flushDiag();
            }
            if (!active || log == null) return;
            CaptureDiag.selectionsCaptured++;
            long t = now();
            if (candS >= 0 && candE > candS) {
                String text = read(ime, newSE - candS, candE - newSE);
                String word = text == null ? "" : text;
                log.event(t, "compose", "len", candE - candS);
                composed = word;
            } else if (!composed.isEmpty()) {
                String tail = read(ime, composed.length() + 4, 0);
                String committed = tail == null ? "" : CaptureGuard.trailingWord(tail);
                log.event(t, "commit", "outcome",
                        CaptureGuard.endKind(oldSS, newSS, composed, committed), "via", "compose",
                        "typedLen", composed.length(), "len", committed.length(),
                        "ed", committed.isEmpty() ? 0 : CaptureGuard.editDistance(composed, committed));
                composed = "";
            } else if (oldSS == oldSE && newSS == newSE && newSS != oldSS) {
                // No composing region: Gboard commits text directly in these fields, so rebuild
                // words from the cursor moves and the text before the cursor.
                int d = newSS - oldSS;
                CharSequence before = d >= -WordTracker.MAX_WORD_INSERT
                        && ime.getCurrentInputConnection() != null
                        ? ime.getCurrentInputConnection().getTextBeforeCursor(WordTracker.READ_WINDOW, 0) : null;
                tracker().onCursorMove(t, d, before);
            }
        } catch (Throwable e) {
            // never break typing
            CaptureDiag.error("selection", e);
        }
    }

    /** Called with every touch that reaches the keyboard window. Never consumes it. */
    static void onTouch(MotionEvent ev) {
        try {
            CaptureDiag.touches++;
            if (!active || log == null) return;
            int a = ev.getActionMasked();
            // Only presses, and only which half of the keyboard: x/y would identify the key.
            // POINTER_DOWN is a second thumb landing while the first is still down.
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
                long t = now();
                int i = ev.getActionIndex();
                int w = keyboardWidth;
                String half = w <= 0 ? "?" : ev.getX(i) < w / 2f ? "L" : "R";
                log.event(t, "touch", "half", half, "overlap", a == MotionEvent.ACTION_POINTER_DOWN,
                        "gap", CaptureGuard.gapBucket(lastTouchMs < 0 ? -1 : t - lastTouchMs));
                lastTouchMs = t;
            }
        } catch (Throwable e) {
            CaptureDiag.error("touch", e);
        }
    }

    /** Wipe all captured data: the private logs and the exported copies. Used by the settings screen. */
    static void wipeWords(File dir) {
        CaptureLog w = wordsLog;
        if (w != null) w.wipe();
        else new CaptureLog(dir, WORD_RETENTION_DAYS, "words-").wipe();
    }

    static void wipe(Context ctx, File dir) {
        CaptureLog l = log;
        if (l != null) l.wipe();
        else new CaptureLog(dir, RETENTION_DAYS).wipe();
        CaptureLog w = wordsLog;
        if (w != null) w.wipe();
        else new CaptureLog(dir, WORD_RETENTION_DAYS, "words-").wipe();
        CaptureExport.deleteAll(ctx);
    }

    private static String read(InputMethodService ime, int before, int after) {
        InputConnection ic = ime.getCurrentInputConnection();
        if (ic == null || before < 0) return null;
        CharSequence b = ic.getTextBeforeCursor(before, 0);
        CharSequence a = after > 0 ? ic.getTextAfterCursor(after, 0) : "";
        return (b == null ? "" : b.toString()) + (a == null ? "" : a.toString());
    }

    /**
     * Sees touches by wrapping the keyboard window's callback, so no Gboard key class is needed.
     * Wraps once per window and passes everything through unchanged.
     */
    private static void installTouchTap(InputMethodService ime) {
        Window w = ime.getWindow() == null ? null : ime.getWindow().getWindow();
        if (w == null || w == hookedWindow) return;
        final Window.Callback original = w.getCallback();
        if (original == null) return;
        w.setCallback((Window.Callback) Proxy.newProxyInstance(
                Window.Callback.class.getClassLoader(), new Class<?>[]{Window.Callback.class},
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method m, Object[] args) throws Throwable {
                        if (m.getName().equals("dispatchTouchEvent") && args != null
                                && args.length == 1 && args[0] instanceof MotionEvent) {
                            onTouch((MotionEvent) args[0]);
                        }
                        try {
                            return m.invoke(original, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }
                }));
        hookedWindow = w;
        originalCallback = original;
        keyboardWidth = ime.getResources().getDisplayMetrics().widthPixels;
    }

    /** Puts the keyboard window's own event handler back, if taps were being recorded. */
    private static void removeTouchTap() {
        Window w = hookedWindow;
        Window.Callback original = originalCallback;
        if (w == null || original == null) return;
        Window.Callback current = w.getCallback();
        if (current != null && Proxy.isProxyClass(current.getClass())) {
            w.setCallback(original);
        }
        hookedWindow = null;
        originalCallback = null;
    }

    private static long now() {
        return System.currentTimeMillis();
    }
}

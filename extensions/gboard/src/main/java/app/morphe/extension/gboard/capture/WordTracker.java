package app.morphe.extension.gboard.capture;

import java.util.Locale;

/**
 * Rebuilds words from cursor moves and the text before the cursor, for fields where Gboard
 * reports no composing region (seen on device: every selection update had candidatesStart -1,
 * so the composing path never ran). Uses no Android classes so it can be unit tested.
 *
 * The main log gets derived values only: gap buckets, word lengths, kept/changed and edit
 * distance. No key identity, no characters, no case shape. Tokens containing digits are not
 * logged as words at all. Real words go only to the opt-in word-sample log, and only for
 * autocorrect fixes and undos where the result is a common dictionary word.
 */
final class WordTracker {
    interface Sink {
        void event(long nowMs, String type, Object... kv);
    }

    /** Cursor moves this soon after a field starts are the app placing the cursor, not the user. */
    static final long FIELD_SETTLE_MS = 1500;
    /** A backspace this soon after a changed word that brings back the typed word is an undo. */
    static final long UNDO_WINDOW_MS = 5000;
    /** Longest word the word samples will store. */
    static final int MAX_SAMPLE_LEN = 20;
    /** Most edits between typed and result for a word sample: more looks like a different word. */
    static final int MAX_SAMPLE_EDITS = 3;
    /** Inserting more than this many characters at once is treated as a paste. */
    static final int MAX_WORD_INSERT = 25;
    /** How many characters before the cursor the caller reads. */
    static final int READ_WINDOW = 48;

    private final Sink sink;
    private Sink words;

    private String typed = "";
    private boolean numeric;
    private long lastKeyMs = -1;
    private long fieldStartMs = -1;
    private boolean fieldOpen;
    private int fieldTyped;
    private int fieldDeleted;
    private int fieldWords;
    // Per-field summary, written on field_end so the log answers its own questions.
    private int fieldKept, fieldCase, fieldCompletion, fieldSplit, fieldFix, fieldOdd;
    private int fieldUndos, fieldSwipe, fieldTimedKeys;
    private long fieldActiveMs;
    /** Gaps longer than this are pauses, not typing, and are left out of the typing speed. */
    static final long PAUSE_MS = 2000;

    private String changedTyped;
    private String changedFinal;
    private long changedMs = -1;
    /**
     * A changed commit is held until the next cursor move, so it can be written with
     * "undone": true when that move is a backspace that brings the typed word back.
     */
    private long pendingMs = -1;
    private Object[] pendingKv;

    WordTracker(Sink sink) {
        this.sink = sink;
    }

    /** Where word samples go, or null when the opt-in is off. */
    void setWordSink(Sink words) {
        this.words = words;
    }

    void fieldStarted(long nowMs) {
        fieldEnded(nowMs);
        typed = "";
        numeric = false;
        lastKeyMs = -1;
        fieldStartMs = nowMs;
        fieldOpen = true;
        changedMs = -1;
    }

    /** Per-field counts, so a correction rate (deleted per 100 typed) can be computed. */
    void fieldEnded(long nowMs) {
        flushPending(false);
        if (!fieldOpen) return;
        fieldOpen = false;
        if (fieldTyped > 0 || fieldDeleted > 0) {
            // "unfinished": the field closed with a word still being typed (e.g. a search box).
            // corrPer100: deletes per 100 characters typed. cpm: characters per minute while
            // actively typing (pauses over 2 s left out); -1 when too few keys to tell.
            int corr = fieldTyped == 0 ? 0 : Math.round(fieldDeleted * 100f / fieldTyped);
            int cpm = fieldTimedKeys < 5 || fieldActiveMs <= 0 ? -1
                    : Math.round(fieldTimedKeys * 60000f / fieldActiveMs);
            sink.event(nowMs, "field_end", "typed", fieldTyped, "deleted", fieldDeleted, "words", fieldWords,
                    "unfinished", !typed.isEmpty() && !numeric ? 1 : 0,
                    "corrPer100", corr, "cpm", cpm,
                    "kept", fieldKept, "fix", fieldFix, "completion", fieldCompletion, "split", fieldSplit,
                    "case", fieldCase, "odd", fieldOdd, "undo", fieldUndos, "swipeOrVoice", fieldSwipe);
        }
        fieldTyped = fieldDeleted = fieldWords = 0;
        fieldKept = fieldCase = fieldCompletion = fieldSplit = fieldFix = fieldOdd = 0;
        fieldUndos = fieldSwipe = fieldTimedKeys = 0;
        fieldActiveMs = 0;
    }

    /** Current partial word, for tests. */
    String typed() {
        return typed;
    }

    /**
     * One collapsed-cursor move. {@code before} is the text before the new cursor position
     * (a short window is enough), or null when it could not be read.
     */
    void onCursorMove(long t, int delta, CharSequence before) {
        if (delta == 0) return;
        if (pendingKv != null && !wouldUndo(t, delta, before)) flushPending(false);
        boolean settling = fieldStartMs >= 0 && t - fieldStartMs < FIELD_SETTLE_MS && typed.isEmpty()
                && lastKeyMs < 0;
        if (settling && (delta > 1 || delta < -1)) {
            // The app placing the cursor, usually at the end of existing text. The distance is
            // the length of that text, so it is not stored.
            sink.event(t, "cursor_init");
            return;
        }
        if (before == null) {
            if (delta < -1 || delta > 1) jump(t, delta);
            return;
        }
        int n = before.length();
        char last = n == 0 ? 0 : before.charAt(n - 1);
        boolean endsInWord = n > 0 && CaptureGuard.isWordChar(last);
        long gapMs = lastKeyMs < 0 ? -1 : t - lastKeyMs;
        String gap = CaptureGuard.gapBucket(gapMs);
        if ((delta == 1 || delta == -1) && gapMs >= 0 && gapMs <= PAUSE_MS) {
            fieldActiveMs += gapMs;
            fieldTimedKeys++;
        }

        if (delta < 0) {
            if (undo(t, before, endsInWord)) return;
            if (delta < -1) {
                jump(t, delta);
                return;
            }
            sink.event(t, "delete", "n", 1, "gap", gap);
            lastKeyMs = t;
            fieldDeleted++;
            typed = endsInWord ? CaptureGuard.trailingWord(before) : "";
            if (!endsInWord && !Character.isDigit(last)) numeric = false;
            return;
        }

        if (delta == 1) {
            sink.event(t, "key", "gap", gap);
            lastKeyMs = t;
            fieldTyped++;
            if (Character.isDigit(last)) {
                numeric = true;
                typed = "";
            } else if (endsInWord) {
                typed = CaptureGuard.trailingWord(before);
            } else {
                if (!typed.isEmpty() && !numeric) commit(t, before, "sep", gap);
                typed = "";
                if (Character.isWhitespace(last)) numeric = false;
            }
            return;
        }

        // delta > 1: Gboard inserted several characters at once (suggestion pick, autocorrect
        // that lengthened the word, swipe or voice word, or a paste).
        lastKeyMs = t;
        if (delta > MAX_WORD_INSERT) {
            sink.event(t, "paste");
            typed = "";
            return;
        }
        fieldTyped += delta;
        if (!typed.isEmpty() && !numeric) {
            commit(t, before, endsInWord ? "pick" : "pick_sep", gap);
        } else if (!numeric && !containsDigit(before, delta)) {
            String w = CaptureGuard.trailingWord(before);
            if (!w.isEmpty()) {
                fieldWords++;
                fieldSwipe++;
                // Several characters with no keys typed: a swiped or dictated word.
                sink.event(t, "commit", "outcome", "none", "via", "swipe_or_voice", "len", w.length(),
                        "gap", gap);
                keptSample(t, w);
            }
        }
        typed = "";
        if (!endsInWord && n > 0 && Character.isWhitespace(last)) numeric = false;
    }

    private void jump(long t, int delta) {
        sink.event(t, "cursor_jump", "dir", delta < 0 ? "left" : "right", "size", jumpSize(Math.abs(delta)));
        typed = "";
        numeric = false;
    }

    private void commit(long t, CharSequence before, String via, String gap) {
        String fin = CaptureGuard.trailingWord(before);
        String outcome = CaptureGuard.outcome(typed, fin);
        int ed = fin.isEmpty() ? 0 : CaptureGuard.editDistance(typed, fin);
        fieldWords++;
        if ("changed".equals(outcome)) {
            String kind = changeKind(typed, fin, before);
            switch (kind) {
                case "case": fieldCase++; break;
                case "completion": fieldCompletion++; break;
                case "split": fieldSplit++; break;
                case "fix": fieldFix++; break;
                default: fieldOdd++; break;
            }
            flushPending(false);
            pendingMs = t;
            pendingKv = new Object[]{"outcome", outcome, "kind", kind, "source", source(via), "via", via,
                    "typedLen", typed.length(), "len", fin.length(), "ed", ed, "gap", gap,
                    "dict", inDict(fin), "typedDict", inDict(typed)};
        } else {
            if ("kept".equals(outcome)) fieldKept++;
            sink.event(t, "commit", "outcome", outcome, "via", via,
                    "typedLen", typed.length(), "len", fin.length(), "ed", ed, "gap", gap,
                    "dict", inDict(fin));
        }
        if ("changed".equals(outcome)) {
            changedTyped = typed;
            changedFinal = fin;
            changedMs = t;
            fixSample(t, "fix", typed, fin, before);
        } else if ("kept".equals(outcome)) {
            changedMs = -1;
            keptSample(t, fin);
        }
        typed = "";
    }

    /**
     * What kind of change Gboard made, so spelling fixes can be told apart from other changes:
     * "case" (only capitals differ), "completion" (the typed letters were the start of the
     * result), "split" (a missed space: the typed run became several words), "fix" (a small
     * edit), or "odd" (none of these; likely not autocorrect).
     */
    static String changeKind(String typedWord, String fin, CharSequence before) {
        if (typedWord.equalsIgnoreCase(fin)) return "case";
        String t = typedWord.toLowerCase(Locale.ROOT);
        String f = fin.toLowerCase(Locale.ROOT);
        if (f.length() > t.length() && f.startsWith(t)) return "completion";
        if (before != null && isSplit(t, before)) return "split";
        int ed = CaptureGuard.editDistance(t, f);
        if (ed <= Math.max(2, (t.length() + 2) / 3)) return "fix";
        return "odd";
    }

    /** The letters just before the cursor, read across single spaces, match the typed run. */
    private static boolean isSplit(String typedLower, CharSequence before) {
        int i = before.length();
        while (i > 0 && !CaptureGuard.isWordChar(before.charAt(i - 1))) i--;
        StringBuilder letters = new StringBuilder();
        boolean sawSpace = false;
        while (i > 0 && letters.length() < typedLower.length() + 2) {
            char c = before.charAt(i - 1);
            if (CaptureGuard.isWordChar(c)) {
                letters.append(Character.toLowerCase(c));
            } else if (c == ' ' && i > 1 && CaptureGuard.isWordChar(before.charAt(i - 2))) {
                sawSpace = true;
            } else {
                break;
            }
            i--;
        }
        if (!sawSpace) return false;
        String joined = letters.reverse().toString();
        // Compare with the end of the joined run, as long as the typed run.
        String tail = joined.length() > typedLower.length()
                ? joined.substring(joined.length() - typedLower.length()) : joined;
        return CaptureGuard.editDistance(tail, typedLower) <= Math.max(1, typedLower.length() / 4);
    }

    /**
     * Who made the change: "autocorrect" when Gboard replaced the word as a separator was typed,
     * "suggestion" when several characters arrived at once (a tapped suggestion).
     */
    static String source(String via) {
        return "sep".equals(via) ? "autocorrect" : via.startsWith("pick") ? "suggestion" : via;
    }

    /** Whether a word is one of the ~5,100 common words; the word itself is not logged. */
    static boolean inDict(String word) {
        return !word.isEmpty() && CommonWords.contains(word.toLowerCase(Locale.ROOT));
    }

    static String jumpSize(int n) {
        if (n <= 5) return "2-5";
        if (n <= 20) return "6-20";
        if (n <= 100) return "21-100";
        return ">100";
    }

    private void flushPending(boolean undone) {
        Object[] kv = pendingKv;
        if (kv == null) return;
        pendingKv = null;
        Object[] out = java.util.Arrays.copyOf(kv, kv.length + 2);
        out[kv.length] = "undone";
        out[kv.length + 1] = undone;
        sink.event(pendingMs, "commit", out);
    }

    private boolean wouldUndo(long t, int delta, CharSequence before) {
        if (delta >= 0 || before == null || changedMs < 0 || t - changedMs > UNDO_WINDOW_MS) return false;
        int n = before.length();
        return n > 0 && CaptureGuard.isWordChar(before.charAt(n - 1))
                && CaptureGuard.trailingWord(before).equals(changedTyped);
    }

    /**
     * A backspace, as the very next action after a changed word, that restores what was typed:
     * Gboard's undo. The held commit is written with "undone": true, then this event.
     */
    private boolean undo(long t, CharSequence before, boolean endsInWord) {
        if (pendingKv == null || !wouldUndo(t, -1, before)) return false;
        String w = CaptureGuard.trailingWord(before);
        flushPending(true);
        sink.event(t, "autocorrect_undo", "len", w.length(),
                "ed", CaptureGuard.editDistance(changedTyped, changedFinal));
        fixSample(t, "undo", changedTyped, changedFinal, null);
        changedMs = -1;
        lastKeyMs = t;
        fieldDeleted++;
        fieldUndos++;
        typed = w;
        return true;
    }

    private void keptSample(long t, String word) {
        Sink w = words;
        if (w == null) return;
        w.event(t, "kept", "len", word.length(), "dict", CommonWords.contains(word.toLowerCase(Locale.ROOT)));
    }

    /**
     * Stores the typed and result words, lowercased, only when the result is a common dictionary
     * word written in lowercase or with just a leading capital (so not a name or an acronym), the
     * typed word is letters only, and the two are close. The previous word is added only when it
     * and the result are both common words in the same sentence.
     */
    private void fixSample(long t, String kind, String typedWord, String resultWord, CharSequence before) {
        Sink w = words;
        if (w == null || !sampleable(typedWord, resultWord)) return;
        String result = resultWord.toLowerCase(Locale.ROOT);
        String prev = before == null ? "" : previousWord(before);
        if (!prev.isEmpty() && CommonWords.contains(prev.toLowerCase(Locale.ROOT))) {
            w.event(t, kind, "typed", typedWord.toLowerCase(Locale.ROOT), "result", result,
                    "prev", prev.toLowerCase(Locale.ROOT));
        } else {
            w.event(t, kind, "typed", typedWord.toLowerCase(Locale.ROOT), "result", result);
        }
    }

    static boolean sampleable(String typedWord, String resultWord) {
        if (typedWord.isEmpty() || resultWord.isEmpty()) return false;
        if (typedWord.length() > MAX_SAMPLE_LEN || resultWord.length() > MAX_SAMPLE_LEN) return false;
        if (!plainCase(resultWord) || !plainCase(typedWord)) return false;
        for (int i = 0; i < typedWord.length(); i++) if (!Character.isLetter(typedWord.charAt(i))) return false;
        if (!CommonWords.contains(resultWord.toLowerCase(Locale.ROOT))) return false;
        return CaptureGuard.editDistance(typedWord, resultWord) <= MAX_SAMPLE_EDITS;
    }

    /** All lowercase, or a capital first letter followed by lowercase. */
    private static boolean plainCase(String w) {
        for (int i = 1; i < w.length(); i++) if (Character.isUpperCase(w.charAt(i))) return false;
        return true;
    }

    /** The word before the last word, if only spaces separate them (same sentence). */
    static String previousWord(CharSequence before) {
        int end = before.length();
        while (end > 0 && !CaptureGuard.isWordChar(before.charAt(end - 1))) end--;
        while (end > 0 && CaptureGuard.isWordChar(before.charAt(end - 1))) end--;
        int gapEnd = end;
        while (end > 0 && before.charAt(end - 1) == ' ') end--;
        if (end == gapEnd || end == 0 || !CaptureGuard.isWordChar(before.charAt(end - 1))) return "";
        // A partial word cut off by the read window is not a word.
        int start = end;
        while (start > 0 && CaptureGuard.isWordChar(before.charAt(start - 1))) start--;
        if (start == 0 && before.length() >= READ_WINDOW) return "";
        return before.subSequence(start, end).toString();
    }

    private static boolean containsDigit(CharSequence s, int lastN) {
        for (int i = Math.max(0, s.length() - lastN - 1); i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) return true;
        }
        return false;
    }
}

package app.morphe.extension.gboard.capture;

/**
 * Rebuilds words from cursor moves and the text before the cursor, for fields where Gboard
 * reports no composing region (seen on device: every selection update had candidatesStart -1,
 * so the composing path never ran). Uses no Android classes so it can be unit tested.
 *
 * Only the masked shape and lengths of words are logged, never the words themselves.
 */
final class WordTracker {
    interface Sink {
        void event(long nowMs, String type, Object... kv);
    }

    /** Cursor moves this soon after a field starts are the app placing the cursor, not the user. */
    static final long FIELD_SETTLE_MS = 1500;

    private final Sink sink;
    private String typed = "";
    private long lastKeyMs = -1;
    private long fieldStartMs = -1;

    WordTracker(Sink sink) {
        this.sink = sink;
    }

    void fieldStarted(long nowMs) {
        typed = "";
        lastKeyMs = -1;
        fieldStartMs = nowMs;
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
        boolean settling = fieldStartMs >= 0 && t - fieldStartMs < FIELD_SETTLE_MS && typed.isEmpty()
                && lastKeyMs < 0;
        if (delta < -1 || (delta > 1 && before == null)) {
            sink.event(t, settling ? "cursor_init" : "cursor_jump", "delta", delta);
            typed = "";
            return;
        }
        if (before == null) return;
        int n = before.length();
        char last = n == 0 ? 0 : before.charAt(n - 1);
        boolean endsInWord = n > 0 && CaptureGuard.isWordChar(last);
        long dt = lastKeyMs < 0 ? -1 : t - lastKeyMs;

        if (delta == -1) {
            sink.event(t, "delete", "n", 1, "dt", dt);
            lastKeyMs = t;
            typed = endsInWord ? CaptureGuard.trailingWord(before) : "";
            return;
        }

        if (delta == 1) {
            sink.event(t, "key", "cls", charClass(last), "dt", dt);
            lastKeyMs = t;
            if (endsInWord) {
                typed = CaptureGuard.trailingWord(before);
            } else if (!typed.isEmpty()) {
                commit(t, CaptureGuard.trailingWord(before), "sep");
            }
            return;
        }

        // delta > 1: Gboard inserted several characters at once (suggestion pick, autocorrect
        // that lengthened the word, or a paste). Settling moves right after a field opens are
        // the app placing the cursor at the end of existing text.
        if (settling) {
            sink.event(t, "cursor_init", "delta", delta);
            return;
        }
        lastKeyMs = t;
        if (!typed.isEmpty()) {
            commit(t, CaptureGuard.trailingWord(before), endsInWord ? "pick" : "pick_sep");
            if (endsInWord) typed = "";
        } else {
            sink.event(t, "insert", "n", delta);
        }
    }

    private void commit(long t, String fin, String via) {
        sink.event(t, "commit", "outcome", CaptureGuard.outcome(typed, fin), "via", via,
                "typedLen", typed.length(), "finalLen", fin.length(),
                "typedShape", CaptureGuard.shape(typed), "finalShape", CaptureGuard.shape(fin));
        typed = "";
    }

    static String charClass(char c) {
        if (c == ' ') return "space";
        if (c == '\n') return "enter";
        if (Character.isUpperCase(c)) return "upper";
        if (Character.isLetter(c)) return "letter";
        if (Character.isDigit(c)) return "digit";
        if (c == '\'' || c == '’') return "apos";
        return "punct";
    }
}

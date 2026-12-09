package app.morphe.extension.gboard.capture;

/**
 * The privacy rules, as pure functions with no Android dependency so they can be unit tested on a
 * plain JVM. Everything the capture does is gated by {@link #allowField} and shaped by
 * {@link #shape}.
 */
public final class CaptureGuard {
    private CaptureGuard() {}

    // android.text.InputType constants, inlined so this class runs off-device.
    private static final int CLASS_MASK = 0x0000000f;
    private static final int CLASS_TEXT = 0x1;
    private static final int VARIATION_MASK = 0x00000ff0;
    private static final int VAR_URI = 0x10;
    private static final int VAR_EMAIL_ADDRESS = 0x20;
    private static final int VAR_EMAIL_SUBJECT = 0x30;
    private static final int VAR_PERSON_NAME = 0x60;
    private static final int VAR_POSTAL_ADDRESS = 0x70;
    private static final int VAR_PASSWORD = 0x80;
    private static final int VAR_VISIBLE_PASSWORD = 0x90;
    private static final int VAR_WEB_EMAIL_ADDRESS = 0xd0;
    private static final int VAR_WEB_PASSWORD = 0xe0;
    /** EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING: the app asked keyboards not to learn. */
    private static final int IME_FLAG_NO_PERSONALIZED_LEARNING = 0x1000000;

    /**
     * True only for ordinary free-text fields. Everything else is skipped, not just masked:
     * numbers, phone, date/time (any non-text class), passwords, emails, URLs, names, addresses,
     * and fields whose app asked for incognito (the no-personalized-learning flag).
     */
    public static boolean allowField(int inputType, int imeOptions) {
        return "captured".equals(reason(inputType, imeOptions));
    }

    /** Why a field is captured or skipped, for the diagnostics panel. Never includes field content. */
    public static String reason(int inputType, int imeOptions) {
        if ((imeOptions & IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) return "skipped: app asked for incognito";
        int cls = inputType & CLASS_MASK;
        if (cls != CLASS_TEXT) {
            switch (cls) {
                case 0: return "skipped: no input type (raw editor)";
                case 2: return "skipped: number field";
                case 3: return "skipped: phone field";
                case 4: return "skipped: date/time field";
                default: return "skipped: not a text field (class " + cls + ")";
            }
        }
        switch (inputType & VARIATION_MASK) {
            case VAR_URI: return "skipped: URL field";
            case VAR_EMAIL_ADDRESS:
            case VAR_WEB_EMAIL_ADDRESS: return "skipped: email field";
            case VAR_EMAIL_SUBJECT: return "skipped: email subject";
            case VAR_PERSON_NAME: return "skipped: name field";
            case VAR_POSTAL_ADDRESS: return "skipped: address field";
            case VAR_PASSWORD:
            case VAR_VISIBLE_PASSWORD:
            case VAR_WEB_PASSWORD: return "skipped: password field";
            default: return "captured";
        }
    }

    /** "Hello" -> "Aaaaa". Letters keep only their case, digits become 'n', the rest '_'. */
    public static String shape(CharSequence word) {
        StringBuilder sb = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isUpperCase(c)) sb.append('A');
            else if (Character.isLetter(c)) sb.append('a');
            else if (Character.isDigit(c)) sb.append('n');
            else sb.append('_');
        }
        return sb.toString();
    }

    /** Last run of letters/apostrophes in {@code tail}, ignoring trailing spaces and punctuation. */
    public static String trailingWord(CharSequence tail) {
        int end = tail.length();
        while (end > 0 && !isWordChar(tail.charAt(end - 1))) end--;
        int start = end;
        while (start > 0 && isWordChar(tail.charAt(start - 1))) start--;
        return tail.subSequence(start, end).toString();
    }

    /** What Gboard did with a word: left as typed, or replaced (autocorrect/suggestion pick). */
    public static String outcome(String composed, String committed) {
        if (committed.isEmpty()) return "none";
        return composed.equals(committed) ? "kept" : "changed";
    }

    /**
     * What ended a composing word. A cursor that moved LEFT means the word was deleted or the
     * user tapped elsewhere, not committed; reading the text before the cursor then would grab
     * the previous word and mislabel it.
     */
    public static String endKind(int oldSelStart, int newSelStart, String composed, String committed) {
        if (newSelStart < oldSelStart) return "abandoned";
        return outcome(composed, committed);
    }

    private static boolean isWordChar(char c) {
        return Character.isLetter(c) || c == '\'' || c == '’';
    }
}

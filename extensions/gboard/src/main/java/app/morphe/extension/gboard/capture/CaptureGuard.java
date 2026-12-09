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

    /** Inter-key gap in coarse buckets, so exact timing (a typing fingerprint) is not stored. */
    public static String gapBucket(long ms) {
        if (ms < 0) return "first";
        if (ms < 100) return "<100";
        if (ms < 200) return "100-199";
        if (ms < 350) return "200-349";
        if (ms < 600) return "350-599";
        if (ms < 1000) return "600-999";
        if (ms < 2000) return "1-2s";
        return ">2s";
    }

    /** Levenshtein distance, case-insensitive. Words are short, so the plain table is fine. */
    public static int editDistance(String a, String b) {
        a = a.toLowerCase(java.util.Locale.ROOT);
        b = b.toLowerCase(java.util.Locale.ROOT);
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int sub = prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                cur[j] = Math.min(sub, Math.min(prev[j] + 1, cur[j - 1] + 1));
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    /** The app's package mapped to a broad category, logged next to the package name for easy grouping. */
    public static String appCategory(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "unknown";
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        if (has(p, "anthropic", "openai", "chatgpt", "gemini", "bard", "perplexity", "copilot", "deepseek", "mistral", "poe"))
            return "ai_chat";
        if (has(p, "whatsapp", "messaging", "mms", "signal", "telegram", "thoughtcrime", "discord", "snapchat",
                "messenger", "orca", "slack", "teams", "beeper", "element", "viber", "wechat", "line.android"))
            return "messaging";
        if (p.equals("com.google.android.gm") || has(p, "email", "mail", "outlook"))
            return "email";
        if (has(p, "chrome", "brave", "firefox", "mozilla", "browser", "vanadium", "duckduckgo", "opera", "edge", "kiwi", "bromite", "cromite"))
            return "browser";
        if (has(p, "docs", "keep", "notes", "notion", "obsidian", "evernote", "onenote", "office", "word", "editor", "markor", "joplin"))
            return "notes_docs";
        if (has(p, "twitter", "instagram", "facebook", "reddit", "tiktok", "mastodon", "threads", "bluesky", "youtube"))
            return "social";
        if (has(p, "launcher", "quicksearchbox", "googlequicksearch", "search"))
            return "launcher_search";
        if (has(p, "settings", "documentsui", "android.systemui", "permissioncontroller", "packageinstaller"))
            return "system";
        if (has(p, "maps", "uber", "lyft"))
            return "maps";
        return "other";
    }

    private static boolean has(String p, String... parts) {
        for (String part : parts) if (p.contains(part)) return true;
        return false;
    }

    static boolean isWordChar(char c) {
        return Character.isLetter(c) || c == '\'' || c == '’';
    }
}

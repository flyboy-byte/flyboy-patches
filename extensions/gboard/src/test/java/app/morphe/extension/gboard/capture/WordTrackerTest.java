package app.morphe.extension.gboard.capture;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class WordTrackerTest {
    private final List<String> events = new ArrayList<>();
    private final List<String> samples = new ArrayList<>();
    private final WordTracker w = new WordTracker(new WordTracker.Sink() {
        @Override
        public void event(long nowMs, String type, Object... kv) {
            events.add(type + Arrays.toString(kv));
        }
    });
    private final WordTracker.Sink sampleSink = new WordTracker.Sink() {
        @Override
        public void event(long nowMs, String type, Object... kv) {
            samples.add(type + Arrays.toString(kv));
        }
    };

    /** Types {@code text} one character at a time after {@code prefix}, 150 ms apart. */
    private long type(long t, String prefix, String text) {
        for (int i = 1; i <= text.length(); i++) {
            t += 150;
            w.onCursorMove(t, 1, prefix + text.substring(0, i));
        }
        return t;
    }

    private String last(String type) {
        for (int i = events.size() - 1; i >= 0; i--) if (events.get(i).startsWith(type + "[")) return events.get(i);
        return null;
    }

    private long count(String type) {
        return events.stream().filter(e -> e.startsWith(type + "[")).count();
    }

    private String all() {
        return String.join("\n", events) + "\n" + String.join("\n", samples);
    }

    @Test
    public void keptWordCommitsOnSpace() {
        w.fieldStarted(0);
        type(5000, "", "Hello ");
        assertEquals("commit[outcome, kept, via, sep, typedLen, 5, len, 5, ed, 0, gap, 100-199, dict, true]", last("commit"));
        assertEquals(6, count("key"));
        assertEquals("key[gap, first]", events.get(0));
        assertEquals("key[gap, 100-199]", events.get(1));
    }

    @Test
    public void autocorrectOnSpaceIsChangedWithEditDistance() {
        w.fieldStarted(0);
        long t = type(5000, "", "teh");
        w.onCursorMove(t + 150, 1, "the ");
        assertNull("held until the next move", last("commit"));
        w.onCursorMove(t + 300, 1, "the a");
        assertEquals("commit[outcome, changed, kind, fix, source, autocorrect, via, sep, typedLen, 3, len, 3, ed, 2, gap, 100-199, dict, true, typedDict, false, undone, false]", last("commit"));
    }

    @Test
    public void suggestionPickIsChanged() {
        w.fieldStarted(0);
        long t = type(5000, "", "hel");
        w.onCursorMove(t + 150, 3, "hello ");
        w.fieldEnded(t + 1000);
        assertEquals("commit[outcome, changed, kind, completion, source, suggestion, via, pick_sep, typedLen, 3, len, 5, ed, 2, gap, 100-199, dict, true, typedDict, false, undone, false]", last("commit"));
        assertEquals("", w.typed());
    }

    @Test
    public void swipedWordIsInsertWithLengthOnly() {
        w.fieldStarted(0);
        w.onCursorMove(5000, 5, "hello");
        assertEquals("commit[outcome, none, via, swipe_or_voice, len, 5, gap, first]", last("commit"));
    }

    @Test
    public void longInsertIsPasteWithoutLength() {
        w.fieldStarted(0);
        w.onCursorMove(5000, 80, "x");
        assertEquals("paste[]", last("paste"));
    }

    @Test
    public void deleteTracksPartialWordAndBucketsGap() {
        w.fieldStarted(0);
        long t = type(5000, "", "cat");
        w.onCursorMove(t + 40, -1, "ca");
        assertEquals("ca", w.typed());
        assertEquals("delete[n, 1, gap, <100]", last("delete"));
    }

    @Test
    public void cursorPlacementAfterFieldStartHasNoLength() {
        w.fieldStarted(1000);
        w.onCursorMove(1001, 6858, "long existing text");
        w.onCursorMove(1900, -6858, null);
        assertEquals("cursor_init[]", events.get(0));
        assertEquals("cursor_init[]", events.get(1));
        w.onCursorMove(9000, -20, null);
        assertEquals("cursor_jump[dir, left, size, 6-20]", last("cursor_jump"));
    }

    @Test
    public void numbersAreNeverWords() {
        w.fieldStarted(0);
        long t = type(5000, "", "code 4821 ");
        t = type(t, "code 4821 ", "3rd ");
        // "code" is a word; the digits and "3rd" are not.
        assertEquals(1, count("commit"));
        assertEquals("commit[outcome, kept, via, sep, typedLen, 4, len, 4, ed, 0, gap, 100-199, dict, true]", last("commit"));
        assertFalse(all(), all().contains("rd"));
    }

    @Test
    public void fieldEndCountsTypedDeletedAndWords() {
        w.fieldStarted(0);
        long t = type(5000, "", "hi ");
        w.onCursorMove(t + 150, -1, "hi");
        w.fieldEnded(t + 500);
        assertEquals("field_end[typed, 3, deleted, 1, words, 1, unfinished, 1, corrPer100, 33, cpm, -1, kept, 1, fix, 0, completion, 0, split, 0, case, 0, odd, 0, undo, 0, swipeOrVoice, 0]", last("field_end"));
        w.fieldEnded(t + 600);
        assertEquals(1, count("field_end"));
    }

    @Test
    public void noWordsWithoutOptIn() {
        w.fieldStarted(0);
        long t = type(5000, "I ", "teh");
        w.onCursorMove(t + 150, 1, "I the ");
        assertTrue(samples.isEmpty());
        for (String e : events) assertFalse(e, e.contains("teh") || e.contains("the,"));
    }

    @Test
    public void wordSamplesForFixesWithCommonPreviousWord() {
        w.setWordSink(sampleSink);
        w.fieldStarted(0);
        long t = type(5000, "about ", "teh");
        w.onCursorMove(t + 150, 1, "about the ");
        assertEquals("fix[typed, teh, result, the, prev, about]", samples.get(samples.size() - 1));
    }

    @Test
    public void undoIsDetectedAndSampled() {
        w.setWordSink(sampleSink);
        w.fieldStarted(0);
        long t = type(5000, "", "teh");
        w.onCursorMove(t + 150, 1, "the ");
        w.onCursorMove(t + 600, -1, "teh");
        assertEquals("autocorrect_undo[len, 3, ed, 2]", last("autocorrect_undo"));
        assertTrue(last("commit"), last("commit").endsWith("undone, true]"));
        // The commit is written before the undo event.
        assertTrue(events.indexOf(last("commit")) < events.indexOf(last("autocorrect_undo")));
        assertEquals("undo[typed, teh, result, the]", samples.get(samples.size() - 1));
        assertEquals("teh", w.typed());
    }

    @Test
    public void keptWordsGetOnlyDictionaryFlagAndLength() {
        w.setWordSink(sampleSink);
        w.fieldStarted(0);
        type(5000, "", "hello ");
        assertEquals("kept[len, 5, dict, true]", samples.get(samples.size() - 1));
    }

    @Test
    public void sampleRulesKeepNamesAndOddWordsOut() {
        assertTrue(WordTracker.sampleable("teh", "the"));
        assertTrue(WordTracker.sampleable("Teh", "The"));
        assertFalse(WordTracker.sampleable("jhon", "john"));     // name: not in the common list
        assertFalse(WordTracker.sampleable("gogle", "google"));  // brand
        assertFalse(WordTracker.sampleable("NASA", "NASA"));     // acronym
        assertFalse(WordTracker.sampleable("t3h", "the"));       // digit in typed word
        assertFalse(WordTracker.sampleable("xqzvw", "the"));     // too far apart
    }

    @Test
    public void previousWordStopsAtSentenceBoundary() {
        assertEquals("about", WordTracker.previousWord("we talked about the "));
        assertEquals("", WordTracker.previousWord("done. The "));
        assertEquals("", WordTracker.previousWord("the "));
    }

    @Test
    public void helpers() {
        assertEquals(2, CaptureGuard.editDistance("teh", "the"));
        assertEquals(0, CaptureGuard.editDistance("The", "the"));
        assertEquals(">2s", CaptureGuard.gapBucket(5000));
        assertEquals("ai_chat", CaptureGuard.appCategory("com.anthropic.claude"));
        assertEquals("ai_chat", CaptureGuard.appCategory("com.openai.chatgpt"));
        assertEquals("messaging", CaptureGuard.appCategory("com.whatsapp"));
        assertEquals("browser", CaptureGuard.appCategory("com.brave.browser"));
        assertEquals("notes_docs", CaptureGuard.appCategory("com.google.android.apps.docs"));
        assertEquals("launcher_search", CaptureGuard.appCategory("bitpit.launcher"));
        assertEquals("email", CaptureGuard.appCategory("com.google.android.gm"));
        assertEquals("system", CaptureGuard.appCategory("com.android.documentsui"));
        assertEquals("other", CaptureGuard.appCategory("com.flyboybyte.focusfence"));
        assertNull(CaptureLog.exportName("words-x.txt"));
        assertEquals("gboard-words-20261209.txt", CaptureLog.exportName("words-20261209.jsonl"));
    }

    @Test
    public void changeKinds() {
        assertEquals("case", WordTracker.changeKind("i", "I", "I "));
        assertEquals("completion", WordTracker.changeKind("hel", "hello", "hello "));
        assertEquals("split", WordTracker.changeKind("ofthe", "the", "one of the "));
        assertEquals("split", WordTracker.changeKind("itwasthe", "the", "so it was the "));
        assertEquals("fix", WordTracker.changeKind("recieve", "receive", "receive "));
        assertEquals("odd", WordTracker.changeKind("something", "ok", "ok "));
    }

    @Test
    public void unfinishedWordAtFieldEnd() {
        w.fieldStarted(0);
        type(5000, "", "you");
        w.fieldEnded(6000);
        assertEquals("field_end[typed, 3, deleted, 0, words, 0, unfinished, 1, corrPer100, 0, cpm, -1, kept, 0, fix, 0, completion, 0, split, 0, case, 0, odd, 0, undo, 0, swipeOrVoice, 0]", last("field_end"));
    }

    @Test
    public void fieldSummaryAnswersTheQuestions() {
        w.fieldStarted(0);
        long t = type(5000, "", "hello ");          // kept, 6 keys 150 ms apart
        t = type(t, "hello ", "teh");
        w.onCursorMove(t + 150, 1, "hello the ");     // fix
        w.onCursorMove(t + 400, -1, "hello teh");     // undo
        w.fieldEnded(t + 1000);
        String e = last("field_end");
        assertTrue(e, e.contains("kept, 1, fix, 1,") && e.contains("undo, 1,"));
        // 9 timed keys over 1,450 ms of active typing.
        assertTrue(e, e.contains("cpm, 372,") || e.contains("cpm, 375,"));
    }
}

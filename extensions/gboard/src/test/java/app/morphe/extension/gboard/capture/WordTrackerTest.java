package app.morphe.extension.gboard.capture;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class WordTrackerTest {
    private final List<String> events = new ArrayList<>();
    private final WordTracker w = new WordTracker(new WordTracker.Sink() {
        @Override
        public void event(long nowMs, String type, Object... kv) {
            events.add(type + Arrays.toString(kv));
        }
    });

    /** Types {@code text} one character at a time after {@code prefix}, 100 ms apart. */
    private long type(long t, String prefix, String text) {
        for (int i = 1; i <= text.length(); i++) {
            t += 100;
            w.onCursorMove(t, 1, prefix + text.substring(0, i));
        }
        return t;
    }

    private String last(String type) {
        for (int i = events.size() - 1; i >= 0; i--) if (events.get(i).startsWith(type + "[")) return events.get(i);
        return null;
    }

    @Test
    public void keptWordCommitsOnSpace() {
        w.fieldStarted(0);
        type(5000, "", "Hello ");
        String c = last("commit");
        assertTrue(c, c.contains("outcome, kept") && c.contains("typedShape, Aaaaa") && c.contains("via, sep"));
        assertEquals(6, events.stream().filter(e -> e.startsWith("key[")).count());
        assertTrue(events.get(1).contains("dt, 100"));
    }

    @Test
    public void autocorrectOnSpaceIsChanged() {
        w.fieldStarted(0);
        long t = type(5000, "", "teh");
        w.onCursorMove(t + 100, 1, "the ");
        String c = last("commit");
        assertTrue(c, c.contains("outcome, changed") && c.contains("typedLen, 3") && c.contains("finalLen, 3"));
    }

    @Test
    public void suggestionPickIsChanged() {
        w.fieldStarted(0);
        long t = type(5000, "", "hel");
        w.onCursorMove(t + 100, 3, "hello ");
        String c = last("commit");
        assertTrue(c, c.contains("outcome, changed") && c.contains("via, pick_sep") && c.contains("finalLen, 5"));
        assertEquals("", w.typed());
    }

    @Test
    public void deleteTracksPartialWord() {
        w.fieldStarted(0);
        long t = type(5000, "", "cat");
        w.onCursorMove(t + 100, -1, "ca");
        assertEquals("ca", w.typed());
        assertTrue(last("delete").contains("dt, 100"));
    }

    @Test
    public void cursorPlacementAfterFieldStartIsInit() {
        w.fieldStarted(1000);
        w.onCursorMove(1001, 6858, "long existing text");
        w.onCursorMove(1900, -6858, null);
        assertEquals("cursor_init[delta, 6858]", events.get(0));
        assertEquals("cursor_init[delta, -6858]", events.get(1));
        w.onCursorMove(9000, -20, null);
        assertEquals("cursor_jump[delta, -20]", last("cursor_jump"));
    }

    @Test
    public void classifiesCharacters() {
        assertEquals("space", WordTracker.charClass(' '));
        assertEquals("upper", WordTracker.charClass('H'));
        assertEquals("digit", WordTracker.charClass('7'));
        assertEquals("punct", WordTracker.charClass('.'));
    }
}

package app.morphe.extension.gboard.capture;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import org.junit.Test;

public class CaptureGuardTest {
    private static final int TEXT = 1;

    @Test
    public void allowsOrdinaryTextFields() {
        assertTrue(CaptureGuard.allowField(TEXT, 0));
        assertTrue(CaptureGuard.allowField(TEXT | 0x4000 | 0x8000, 0));
        assertTrue(CaptureGuard.allowField(TEXT | 0x40, 0)); // short message
    }

    @Test
    public void skipsSensitiveFields() {
        int[] variations = {0x80, 0x90, 0xe0, 0x20, 0xd0, 0x30, 0x10, 0x60, 0x70};
        for (int v : variations) assertFalse("variation " + v, CaptureGuard.allowField(TEXT | v, 0));
        assertFalse(CaptureGuard.allowField(2, 0));         // number
        assertFalse(CaptureGuard.allowField(2 | 0x10, 0));  // number password
        assertFalse(CaptureGuard.allowField(3, 0));         // phone
        assertFalse(CaptureGuard.allowField(4, 0));         // date/time
    }

    @Test
    public void skipsIncognitoFields() {
        assertFalse(CaptureGuard.allowField(TEXT, 0x1000000));
    }

    @Test
    public void masksWords() {
        assertEquals("Aaaaa", CaptureGuard.shape("Hello"));
        assertEquals("aa_a", CaptureGuard.shape("it's"));
        assertEquals("nnn", CaptureGuard.shape("123"));
    }

    @Test
    public void findsTrailingWordAndOutcome() {
        assertEquals("hello", CaptureGuard.trailingWord("say hello "));
        assertEquals("don't", CaptureGuard.trailingWord("I don't,"));
        assertEquals("", CaptureGuard.trailingWord("  "));
        assertEquals("kept", CaptureGuard.outcome("teh", "teh"));
        assertEquals("changed", CaptureGuard.outcome("teh", "the"));
        assertEquals("none", CaptureGuard.outcome("teh", ""));
        assertEquals("abandoned", CaptureGuard.endKind(1, 0, "a", "prev"));
        assertEquals("kept", CaptureGuard.endKind(3, 4, "teh", "teh"));
        assertEquals("changed", CaptureGuard.endKind(3, 4, "teh", "the"));
    }

    @Test
    public void logPurgesOldFilesAndWipes() throws Exception {
        File dir = new File(Files.createTempDirectory("capcheck").toFile(), "capture");
        CaptureLog log = new CaptureLog(dir, 7);
        long now = System.currentTimeMillis();
        log.event(now, "commit", "outcome", "kept", "typedLen", 5);
        log.event(now - 10L * 86_400_000L, "commit", "outcome", "old");
        assertEquals(2, dir.listFiles().length);
        assertEquals(1, log.purgeOld(now));
        assertEquals(1, dir.listFiles().length);
        String line = Files.readAllLines(dir.listFiles()[0].toPath()).get(0);
        assertEquals("{\"t\":" + (now / 1000 * 1000) + ",\"i\":0,\"e\":\"commit\",\"outcome\":\"kept\",\"typedLen\":5}", line);
        log.close();
        // Reopening the same day continues the line count.
        CaptureLog again = new CaptureLog(dir, 7);
        again.event(now, "delete");
        String second = Files.readAllLines(dir.listFiles()[0].toPath()).get(1);
        assertTrue(second, second.contains("\"i\":1,"));
        log.wipe();
        assertEquals(0, dir.listFiles().length);
    }

    @Test
    public void mapsLogNamesToExportNames() {
        assertEquals("gboard-capture-20261208.txt", CaptureLog.exportName("cap-20261208.jsonl"));
        assertTrue(CaptureLog.exportName("notes.txt") == null);
        assertTrue(CaptureLog.exportName(null) == null);
    }

    @Test
    public void summarizesLogs() throws Exception {
        File dir = new File(Files.createTempDirectory("capstats").toFile(), "capture");
        assertEquals("No data captured yet.", CaptureStats.summarize(dir));
        CaptureLog log = new CaptureLog(dir, 7);
        long now = System.currentTimeMillis();
        log.event(now, "commit", "outcome", "kept");
        log.event(now, "commit", "outcome", "changed");
        log.event(now, "commit", "outcome", "abandoned");
        log.event(now, "delete", "n", 1);
        log.event(now, "touch", "a", 0);
        log.event(now, "skipped_field");
        String s = CaptureStats.summarize(dir);
        assertTrue(s, s.contains("Words finished: 3 (kept 1, changed by autocorrect 1, abandoned 1)"));
        assertTrue(s, s.contains("Single deletes: 1"));
        assertTrue(s, s.contains("Touches: 1"));
        assertTrue(s, s.contains("Sensitive fields skipped: 1"));
    }

    @Test
    public void diagnosticsRoundTrip() throws Exception {
        File f = new File(Files.createTempDirectory("capdiag").toFile(), "capture-diag.txt");
        assertTrue(CaptureDiag.read(f).startsWith("No keyboard activity recorded yet."));
        CaptureDiag.starts = 2;
        CaptureDiag.hookClass = "Lphr";
        CaptureDiag.hookIsIme = true;
        CaptureDiag.flush(f, 42, null);
        String s = CaptureDiag.read(f);
        assertTrue(s, s.contains("start 2,"));
        assertTrue(s, s.contains("hooked class Lphr (keyboard service)"));
        assertTrue(s, s.contains("Log lines written: 42"));
        assertTrue(s, s.contains("Last error: none"));
    }

    @Test
    public void logCountsLinesWritten() throws Exception {
        File dir = new File(Files.createTempDirectory("capcount").toFile(), "capture");
        CaptureLog log = new CaptureLog(dir, 7);
        log.event(System.currentTimeMillis(), "test");
        log.event(System.currentTimeMillis(), "test");
        assertEquals(2L, log.linesWritten);
        assertTrue(CaptureStats.summarize(dir), CaptureStats.summarize(dir).contains("Test lines: 2"));
    }

    @Test
    public void explainsFieldDecisions() {
        assertEquals("captured", CaptureGuard.reason(TEXT, 0));
        assertEquals("skipped: password field", CaptureGuard.reason(TEXT | 0x80, 0));
        assertEquals("skipped: app asked for incognito", CaptureGuard.reason(TEXT, 0x1000000));
        assertEquals("skipped: no input type (raw editor)", CaptureGuard.reason(0, 0));
        assertEquals("skipped: number field", CaptureGuard.reason(2, 0));
    }
}

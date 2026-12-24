package app.morphe.extension.instagram;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ProductivityFilterTest {
    private enum FakeTab { FEED, SEARCH, CLIPS, PROFILE }

    @Test
    public void tabsRemovesClipsAndKeepsOthers() {
        List<FakeTab> input = Arrays.asList(FakeTab.FEED, FakeTab.SEARCH, FakeTab.CLIPS, FakeTab.PROFILE);
        List<?> result = ProductivityFilter.tabs(input);
        assertEquals(Arrays.asList(FakeTab.FEED, FakeTab.SEARCH, FakeTab.PROFILE), result);
    }

    @Test
    public void tabsNeverEmptiesList() {
        List<FakeTab> onlyClips = Arrays.asList(FakeTab.CLIPS);
        assertEquals(onlyClips, ProductivityFilter.tabs(onlyClips));
    }

    @Test
    public void tabRedirectsClipsToFeed() {
        assertEquals(FakeTab.FEED, ProductivityFilter.tab(FakeTab.CLIPS));
        assertEquals(FakeTab.SEARCH, ProductivityFilter.tab(FakeTab.SEARCH));
    }

    @Test
    public void defaultFollowingFeedHandlesUnsetAndForYou() {
        assertEquals("FOLLOWING", ProductivityFilter.defaultFollowingFeed(null));
        assertEquals("FOLLOWING", ProductivityFilter.defaultFollowingFeed(""));
        assertEquals("FOLLOWING", ProductivityFilter.defaultFollowingFeed("BLENDED_FOR_YOU"));
        assertEquals("FOLLOWING", ProductivityFilter.defaultFollowingFeed("FOR_YOU"));
        assertEquals("FAVORITES", ProductivityFilter.defaultFollowingFeed("FAVORITES"));
        assertEquals("FOLLOWING", ProductivityFilter.defaultFollowingFeed("FOLLOWING"));
    }

    @Test
    public void limitFeedPickerDropsForYouOnly() {
        List<String> picker = new ArrayList<>(Arrays.asList("BLENDED_FOR_YOU", "FOLLOWING", "FAVORITES"));
        ProductivityFilter.limitFeedPicker(picker);
        assertEquals(Arrays.asList("FOLLOWING", "FAVORITES"), picker);

        List<String> single = new ArrayList<>(Arrays.asList("BLENDED_FOR_YOU"));
        ProductivityFilter.limitFeedPicker(single);
        assertEquals(Arrays.asList("BLENDED_FOR_YOU"), single);
    }

    @Test
    public void isBlockedTextMatchesWholeWordsOnly() {
        assertTrue(ProductivityFilter.isBlockedText("Check my NSFW link"));
        assertTrue(ProductivityFilter.isBlockedText("free onlyfans inside"));
        assertTrue(ProductivityFilter.isBlockedText("best sex  toy deal"));
        assertFalse(ProductivityFilter.isBlockedText("A trip to Essex yesterday"));
        assertFalse(ProductivityFilter.isBlockedText("Stripping paint off wood"));
        assertFalse(ProductivityFilter.isBlockedText(""));
        assertFalse(ProductivityFilter.isBlockedText(null));
    }
}

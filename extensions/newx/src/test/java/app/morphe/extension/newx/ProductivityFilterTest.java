package app.morphe.extension.newx;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ProductivityFilterTest {
    private enum FakeTab { HOME, EXPLORE, GROK, SPACES, COMMUNITIES, NOTIFICATIONS, DM }

    @Test
    public void hideForYouTabDropsOnlyForYou() {
        Object[] input = new Object[]{"HomeTab(homeTabType=ForYou)", "HomeTab(homeTabType=Following)"};
        Object[] result = (Object[]) ProductivityFilter.hideForYouTab(input);
        assertArrayEquals(new Object[]{"HomeTab(homeTabType=Following)"}, result);
    }

    @Test
    public void stripTrackingParamsRemovesSAndAOnly() {
        assertEquals(
                "https://x.com/user/status/123?lang=en#top",
                ProductivityFilter.stripTrackingParams("https://x.com/user/status/123?s=20&lang=en&a=xyz#top")
        );
        assertEquals(
                "https://x.com/user/status/123",
                ProductivityFilter.stripTrackingParams("https://x.com/user/status/123?s=20")
        );
        assertEquals(
                "https://example.com/post?s=20&a=1",
                ProductivityFilter.stripTrackingParams("https://example.com/post?s=20&a=1")
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    public void filterTimelineItemsDropsAdsSlopAndAiDisclosed() {
        List<String> items = Arrays.asList(
                "UrtTimelinePost(id=1, promotedMetadata=null)",
                "UrtTimelinePost(id=2, promotedMetadata=Promo(id=99))",
                "UrtTimelineRtbImageAd(id=3)",
                "UrtTimelineModule(entryId=who-to-follow-1)",
                "UrtTimelineModule(entryId=tweetdetailrelatedtweets-1)",
                "UrtTimelineModule(entryId=video-carousel-1)",
                "UrtTimelinePost(id=4, contentDisclosure=ContentDisclosure(hasPaidPromotionDisclosure=false, hasAiGeneratedDisclosure=true))"
        );
        List<String> kept = (List<String>) ProductivityFilter.filterTimelineItems(items, true, false, null);
        assertEquals(Arrays.asList("UrtTimelinePost(id=1, promotedMetadata=null)"), kept);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void filterTimelineItemsRespectsDisabledFlag() {
        List<String> items = Arrays.asList("UrtTimelineRtbImageAd(id=1)");
        List<String> kept = (List<String>) ProductivityFilter.filterTimelineItems(items, false, false, null);
        assertEquals(items, kept);
    }

    @Test
    public void parseAndMatchBlockedKeywordsUsesWholeWordsAndPhrases() {
        String[] terms = ProductivityFilter.parseKeywords("AI, crypto\n  free money , #promo ");
        assertArrayEquals(new String[]{"ai", "crypto", "free money", "#promo"}, terms);

        assertTrue(ProductivityFilter.matchesBlockedKeyword("Check out this AI tool", terms));
        assertFalse(ProductivityFilter.matchesBlockedKeyword("Please wait for the train", terms));
        assertTrue(ProductivityFilter.matchesBlockedKeyword("Win free money today!", terms));
        assertTrue(ProductivityFilter.matchesBlockedKeyword("Big #PROMO drop", terms));
        assertFalse(ProductivityFilter.matchesBlockedKeyword("Ordinary post about coffee", terms));
    }

    @Test
    public void resolveCanonicalCardUrlFindsMatchingExpandedUrl() {
        String post = "ContextualPost(canonicalPost=CanonicalPost(id=1, entityList=PostEntityList(urls=[" +
                "UrlEntity(displayUrl=example.com/a, expandedUrl=https://example.com/article, url=https://t.co/abc)," +
                "UrlEntity(displayUrl=other.com, expandedUrl=null, url=https://t.co/def)])))";

        assertEquals(
                "https://example.com/article",
                ProductivityFilter.resolveCanonicalCardUrl(post, "https://t.co/abc")
        );
        assertEquals(
                "https://t.co/def",
                ProductivityFilter.resolveCanonicalCardUrl(post, "https://t.co/def")
        );
        assertEquals(
                "https://t.co/missing",
                ProductivityFilter.resolveCanonicalCardUrl(post, "https://t.co/missing")
        );
        assertEquals("https://t.co/abc", ProductivityFilter.resolveCanonicalCardUrl(null, "https://t.co/abc"));
    }

    @Test
    public void filterNavTabsRemovesDistractionTabsAndPreservesOrder() {
        Map<Object, Object> input = new LinkedHashMap<>();
        input.put(FakeTab.HOME, "home");
        input.put(FakeTab.EXPLORE, "explore");
        input.put(FakeTab.GROK, "grok");
        input.put(FakeTab.SPACES, "spaces");
        input.put(FakeTab.COMMUNITIES, "communities");
        input.put(FakeTab.NOTIFICATIONS, "notif");
        input.put(FakeTab.DM, "dm");

        // Default keeps Grok visible, hides Spaces and Communities.
        ProductivityFilter.setConfigSource(null, null);
        Map<Object, Object> defaultResult = ProductivityFilter.filterNavTabs(input);
        assertEquals(
                Arrays.asList(FakeTab.HOME, FakeTab.EXPLORE, FakeTab.GROK, FakeTab.NOTIFICATIONS, FakeTab.DM),
                Arrays.asList(defaultResult.keySet().toArray())
        );

        // With Grok toggle enabled, hides Grok too.
        Map<Object, Object> hideAll = ProductivityFilter.filterNavTabs(input, true, true, true);
        assertEquals(
                Arrays.asList(FakeTab.HOME, FakeTab.EXPLORE, FakeTab.NOTIFICATIONS, FakeTab.DM),
                Arrays.asList(hideAll.keySet().toArray())
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    public void filterTimelineItemsTogglesCategoriesIndependently() {
        List<String> items = Arrays.asList(
                "UrtTimelinePost(id=1, promotedMetadata=null)",
                "UrtTimelinePost(id=2, promotedMetadata=Promo(id=99))",
                "UrtTimelineModule(entryId=who-to-follow-1)",
                "UrtTimelinePost(id=3, contentDisclosure=ContentDisclosure(hasAiGeneratedDisclosure=true))"
        );
        List<String> onlyAds = (List<String>) ProductivityFilter.filterTimelineItems(
                items, true, false, false, false, false, false, null
        );
        assertEquals(
                Arrays.asList(
                        "UrtTimelinePost(id=1, promotedMetadata=null)",
                        "UrtTimelineModule(entryId=who-to-follow-1)",
                        "UrtTimelinePost(id=3, contentDisclosure=ContentDisclosure(hasAiGeneratedDisclosure=true))"
                ),
                onlyAds
        );
    }
}

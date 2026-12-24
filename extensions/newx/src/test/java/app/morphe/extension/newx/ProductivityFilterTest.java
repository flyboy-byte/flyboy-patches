package app.morphe.extension.newx;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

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
        List<String> kept = (List<String>) ProductivityFilter.filterTimelineItems(items);
        assertEquals(Arrays.asList("UrtTimelinePost(id=1, promotedMetadata=null)"), kept);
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

        Map<Object, Object> result = ProductivityFilter.filterNavTabs(input);
        assertEquals(
                Arrays.asList(FakeTab.HOME, FakeTab.EXPLORE, FakeTab.NOTIFICATIONS, FakeTab.DM),
                Arrays.asList(result.keySet().toArray())
        );
    }
}

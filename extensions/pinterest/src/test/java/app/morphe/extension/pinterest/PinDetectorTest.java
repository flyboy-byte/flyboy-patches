package app.morphe.extension.pinterest;

import org.junit.Test;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PinDetectorTest {
    @Retention(RetentionPolicy.RUNTIME)
    private @interface FakeSerialized {
        String value();
    }

    private enum MediaSource { PHOTO, TRAINED_ALGORITHMIC_MEDIA, SYNTHETIC_PERFORMER }

    private static final class FakePin {
        final String id;
        @FakeSerialized("is_promoted") final Boolean promoted;
        @FakeSerialized("is_owned_by_viewer") final Boolean owned;
        @FakeSerialized("digital_media_source_type") final MediaSource source;
        @FakeSerialized("digital_media_source_type_label") final String aiLabel;
        @FakeSerialized("ai_disclosures") final List<Integer> disclosures;

        FakePin(String id, Boolean promoted, Boolean owned, MediaSource source, String aiLabel, List<Integer> disclosures) {
            this.id = id;
            this.promoted = promoted;
            this.owned = owned;
            this.source = source;
            this.aiLabel = aiLabel;
            this.disclosures = disclosures;
        }
    }

    private static final class FakeFeed {
        final List<FakePin> items;
        FakeFeed(List<FakePin> items) { this.items = items; }
    }

    @Test
    public void dropsSponsoredAndAiLabeledPinsWhileKeepingOrganicAndOwned() {
        FakePin organic = new FakePin("ok", false, false, MediaSource.PHOTO, "", Collections.emptyList());
        FakePin ad = new FakePin("ad", true, false, MediaSource.PHOTO, null, null);
        FakePin aiEnum = new FakePin("ai1", false, false, MediaSource.TRAINED_ALGORITHMIC_MEDIA, null, null);
        FakePin aiLabel = new FakePin("ai2", false, false, MediaSource.PHOTO, "AI modified", null);
        FakePin aiCode = new FakePin("ai3", false, false, null, null, Collections.singletonList(1));
        FakePin ownedAd = new FakePin("mine", true, true, MediaSource.TRAINED_ALGORITHMIC_MEDIA, "AI", Collections.singletonList(1));

        assertFalse(PinDetector.shouldDrop(organic));
        assertTrue(PinDetector.shouldDrop(ad));
        assertTrue(PinDetector.shouldDrop(aiEnum));
        assertTrue(PinDetector.shouldDrop(aiLabel));
        assertTrue(PinDetector.shouldDrop(aiCode));
        assertFalse(PinDetector.shouldDrop(ownedAd));

        List<FakePin> list = new ArrayList<>(Arrays.asList(organic, ad, aiEnum, aiLabel, aiCode, ownedAd));
        PinDetector.filterFeed(new FakeFeed(list));
        assertEquals(Arrays.asList(organic, ownedAd), list);
    }

    @Test
    public void detectsSponsoredPinsInMaps() {
        Map<String, Object> adMap = new HashMap<>();
        adMap.put("pin_promotion_id", "12345");
        assertTrue(PinDetector.shouldDrop(adMap));

        Map<String, Object> cleanMap = new HashMap<>();
        cleanMap.put("is_promoted", false);
        assertFalse(PinDetector.shouldDrop(cleanMap));
    }

    @Test
    public void filterCopyLeavesOriginalListUntouched() {
        FakePin organic = new FakePin("ok", false, false, MediaSource.PHOTO, null, null);
        FakePin ad = new FakePin("ad", true, false, MediaSource.PHOTO, null, null);
        List<FakePin> original = Arrays.asList(organic, ad);
        List<?> filtered = PinDetector.filterCopy(original);
        assertEquals(Collections.singletonList(organic), filtered);
        assertEquals(2, original.size());
    }
}

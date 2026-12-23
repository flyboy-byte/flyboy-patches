package app.morphe.extension.whatsapp;

import android.net.Uri;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class SharePhotosTest {
    private final Object allowed = new Object();
    private final Object denied = new Object();
    private final SharePhotos.Bridge bridge = new SharePhotos.Bridge() {
        public boolean flyboyCanSharePhoto(Object message) { return message == allowed; }
        public Uri flyboyPhotoUri(Object message) { throw new AssertionError("Eligibility must not read files"); }
    };

    @Test public void everySelectedPhotoMustBeEligible() {
        assertTrue(SharePhotos.canShare(bridge, Arrays.asList(allowed, allowed)));
        assertFalse(SharePhotos.canShare(bridge, Arrays.asList(allowed, denied)));
        assertFalse(SharePhotos.canShare(bridge, Arrays.asList(denied, allowed)));
        assertFalse(SharePhotos.canShare(bridge, Arrays.asList(allowed, null)));
    }

    @Test public void singleAndEmptySelectionsBelongToTheStockHandler() {
        assertFalse(SharePhotos.canShare(bridge, Collections.emptyList()));
        assertFalse(SharePhotos.canShare(bridge, Collections.singletonList(allowed)));
        assertFalse(SharePhotos.canShare(bridge, null));
        assertFalse(SharePhotos.canShare(null, Arrays.asList(allowed, allowed)));
    }

    @Test public void predicateFailuresDenySharing() {
        SharePhotos.Bridge broken = new SharePhotos.Bridge() {
            public boolean flyboyCanSharePhoto(Object message) { throw new IllegalStateException(); }
            public Uri flyboyPhotoUri(Object message) { throw new AssertionError(); }
        };
        assertFalse(SharePhotos.canShare(broken, Arrays.asList(allowed, allowed)));
    }

    @Test public void missingPhotoAbortsTheWholeShare() {
        SharePhotos.Bridge missing = new SharePhotos.Bridge() {
            public boolean flyboyCanSharePhoto(Object message) { return true; }
            public Uri flyboyPhotoUri(Object message) { return null; }
        };
        assertThrows(IllegalStateException.class,
                () -> SharePhotos.prepare(missing, Arrays.asList(allowed, allowed)));
    }

    @Test public void prepareRejectsIneligibleSelection() {
        assertThrows(IllegalArgumentException.class,
                () -> SharePhotos.prepare(bridge, Arrays.asList(allowed, denied)));
    }
}

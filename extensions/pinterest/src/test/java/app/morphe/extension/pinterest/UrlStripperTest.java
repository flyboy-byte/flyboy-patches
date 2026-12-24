package app.morphe.extension.pinterest;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class UrlStripperTest {
    @Test
    public void stripsPinterestTrackingParamsAndKeepsCleanOnes() {
        assertEquals(
                "https://www.pinterest.com/pin/123456/?invite=keep#section",
                UrlStripper.cleanUrl("https://www.pinterest.com/pin/123456/?utm_source=share&sender=999&sfo=1&invite=keep#section")
        );
    }

    @Test
    public void dropsEntireQueryWhenAllParamsAreTracking() {
        assertEquals(
                "https://www.pinterest.com/pin/123456/",
                UrlStripper.cleanUrl("https://www.pinterest.com/pin/123456/?utm_campaign=x&fbclid=y&gclid=z")
        );
    }

    @Test
    public void leavesNonPinterestHostsUntouched() {
        String other = "https://example.com/page?utm_source=foo&sender=bar";
        assertEquals(other, UrlStripper.cleanUrl(other));
    }

    @Test
    public void cleansEmbeddedUrlInsideShareText() {
        assertEquals(
                "Check this out https://www.pinterest.com/pin/42/ cool!",
                UrlStripper.cleanText("Check this out https://www.pinterest.com/pin/42/?utm_medium=social&sfo=1 cool!")
        );
    }
}

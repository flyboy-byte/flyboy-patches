package app.morphe.extension.flyboy.youtube;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ShortsKillerTest {
    @Test
    public void detectsShortsBottomBarEnums() {
        assertTrue(ShortsRules.isShortsTabEnum("TAB_SHORTS"));
        assertTrue(ShortsRules.isShortsTabEnum("TAB_SHORTS_CAIRO"));
        assertTrue(ShortsRules.isShortsTabEnum("FEshorts"));
        assertFalse(ShortsRules.isShortsTabEnum("PIVOT_HOME"));
        assertFalse(ShortsRules.isShortsTabEnum("TAB_HOME_CAIRO"));
        assertFalse(ShortsRules.isShortsTabEnum("PIVOT_SUBSCRIPTIONS"));
        assertFalse(ShortsRules.isShortsTabEnum(null));
    }

    @Test
    public void detectsShortsLithoComponentsWithoutHittingRegularVideos() {
        assertTrue(ShortsRules.isShortsComponent("ConversionContext{identifierProperty=shorts_shelf.e}"));
        assertTrue(ShortsRules.isShortsComponent("path=home|shorts_grid.e|shorts_video_cell.e"));
        assertTrue(ShortsRules.isShortsComponent("identifierProperty=inline_shorts"));
        assertTrue(ShortsRules.isShortsComponent("identifierProperty=shorts_pivot_item"));
        assertTrue(ShortsRules.isShortsComponent("identifierProperty=reel_carousel.e"));
        assertTrue(ShortsRules.isShortsComponent("identifierProperty=shorts_lockup_v2"));
        assertFalse(ShortsRules.isShortsComponent("ConversionContext{identifierProperty=video_lockup_with_attachment.e}"));
        assertFalse(ShortsRules.isShortsComponent("ConversionContext{identifierProperty=compact_video.e}"));
        assertFalse(ShortsRules.isShortsComponent(""));
        assertFalse(ShortsRules.isShortsComponent(null));
    }
}

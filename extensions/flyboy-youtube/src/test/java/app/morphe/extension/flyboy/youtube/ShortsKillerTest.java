package app.morphe.extension.flyboy.youtube;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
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

    @Test
    public void selectsOnlyTopLevelGenericSearchAndShelfCandidatesForBufferChecks() {
        assertEquals(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                ShortsRules.candidateBufferKind("identifierProperty=video_lockup_with_attachment.e-1 video_lockup_with_attachment.e|")
        );
        assertEquals(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                ShortsRules.candidateBufferKind("ConversionContext{identifierProperty=x, pathBuilder=horizontal_shelf.e|video_card.e|, other=foo.e}")
        );
        assertEquals(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                ShortsRules.candidateBufferKind("identifierProperty=compact_video.e compact_video.e|")
        );
        assertEquals(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                ShortsRules.candidateBufferKind("identifierProperty=lockup.e lockup.e|")
        );
        assertEquals(
                ShortsRules.BUFFER_SHELF_HEADER,
                ShortsRules.candidateBufferKind("identifierProperty=shelf_header.e shelf_header.e|")
        );
        // Nested children must skip re-encoding.
        assertEquals(
                ShortsRules.BUFFER_NONE,
                ShortsRules.candidateBufferKind("identifierProperty=video_lockup_with_attachment.e video_lockup_with_attachment.e|text.e|")
        );
        assertEquals(
                ShortsRules.BUFFER_NONE,
                ShortsRules.candidateBufferKind("ConversionContext{identifierProperty=x, pathBuilder=compact_video.e|thumbnail.e|, other=y}")
        );
        assertEquals(
                ShortsRules.BUFFER_NONE,
                ShortsRules.candidateBufferKind("identifierProperty=button.e button.e|")
        );
    }

    @Test
    public void detectsShortsBuffersAndPreservesRegularVideosAndMixedShelves() {
        assertTrue(ShortsRules.isShortsBuffer(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                "https://i.ytimg.com/vi/abc123/oardefault.jpg".getBytes(StandardCharsets.US_ASCII)
        ));
        assertTrue(ShortsRules.isShortsBuffer(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                "https://i.ytimg.com/vi/abc123/oar2.jpg".getBytes(StandardCharsets.US_ASCII)
        ));
        assertTrue(ShortsRules.isShortsBuffer(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                "https://i.ytimg.com/vi/abc123/frame0.jpg".getBytes(StandardCharsets.US_ASCII)
        ));
        // Regular video thumbnail must never be dropped.
        assertFalse(ShortsRules.isShortsBuffer(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                "https://i.ytimg.com/vi/abc123/mqdefault.jpg".getBytes(StandardCharsets.US_ASCII)
        ));
        // Mixed shelf with both regular video and Short stays (individual Short cards are dropped).
        assertFalse(ShortsRules.isShortsBuffer(
                ShortsRules.BUFFER_VIDEO_OR_SHELF,
                "https://i.ytimg.com/vi/a/oar1.jpg https://i.ytimg.com/vi/b/mqdefault.jpg".getBytes(StandardCharsets.US_ASCII)
        ));
        // Exact length-prefixed proto "Shorts" header matches, but video titles do not.
        assertTrue(ShortsRules.isShortsBuffer(
                ShortsRules.BUFFER_SHELF_HEADER,
                new byte[]{0x0a, 0x06, 'S', 'h', 'o', 'r', 't', 's', 0x10, 0x01}
        ));
        assertFalse(ShortsRules.isShortsBuffer(
                ShortsRules.BUFFER_SHELF_HEADER,
                new byte[]{0x0a, 0x11, 'B', 'a', 's', 'k', 'e', 't', 'b', 'a', 'l', 'l', ' ', 'S', 'h', 'o', 'r', 't', 's'}
        ));
    }
}

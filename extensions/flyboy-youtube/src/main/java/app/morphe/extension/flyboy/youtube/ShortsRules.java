/*
 * Flyboy Patches - pure Java YouTube Shorts detection rules (zero android.* imports).
 */
package app.morphe.extension.flyboy.youtube;

import java.nio.charset.StandardCharsets;

public final class ShortsRules {
    /** Returned by {@link #candidateBufferKind(String)} when no element buffer check is needed. */
    public static final int BUFFER_NONE = 0;
    /** Candidate generic video/shelf element that may wrap a Short (check thumbnail URLs). */
    public static final int BUFFER_VIDEO_OR_SHELF = 1;
    /** Candidate shelf header element that may title a Shorts carousel. */
    public static final int BUFFER_SHELF_HEADER = 2;

    private static final String[] SHORTS_COMPONENT_TOKENS = {
            "shorts_shelf",
            "inline_shorts",
            "shorts_grid",
            "shorts_video_cell",
            "shorts_pivot_item",
            "shorts_lockup",
            "reel_carousel",
            "reel_watch_follow_up_survey",
            "reel_item_watch",
            "shorts_search_shelf",
    };

    // Generic feed/search elements YouTube uses to render Shorts without "shorts" in the path.
    private static final String[] CANDIDATE_VIDEO_PATHS = {
            "compact_video.e",
            "video_lockup_with_attachment.e",
            "video_card.e",
            "lockup.e",
            "horizontal_shelf.e",
    };

    private static final String SHELF_HEADER_PATH = "shelf_header.e";

    private static final byte[][] SHORTS_THUMBNAIL_BYTES = {
            ascii("/frame0.jpg"),
            ascii("/oardefault.jpg"),
            ascii("/oar1.jpg"),
            ascii("/oar2.jpg"),
            ascii("/oar3.jpg"),
    };

    // Regular videos carry /mqdefault.jpg; mixed shelves keep their regular videos visible.
    private static final byte[] REGULAR_VIDEO_THUMBNAIL_BYTES = ascii("/mqdefault.jpg");

    // Length-prefixed protobuf string "Shorts" (avoids matching titles like "Basketball Shorts").
    private static final byte[] SHORTS_HEADER_PROTO_BYTES = {
            0x06, 'S', 'h', 'o', 'r', 't', 's'
    };

    private ShortsRules() {}

    /** True if {@code enumName} identifies a YouTube Shorts bottom-bar tab. */
    public static boolean isShortsTabEnum(String enumName) {
        if (enumName == null) return false;
        return "TAB_SHORTS".equals(enumName)
                || "TAB_SHORTS_CAIRO".equals(enumName)
                || "FEshorts".equals(enumName);
    }

    /** True if a Litho ConversionContext string explicitly represents a Shorts component. */
    public static boolean isShortsComponent(String contextString) {
        if (contextString == null || contextString.isEmpty()) return false;
        for (String token : SHORTS_COMPONENT_TOKENS) {
            if (contextString.contains(token)) return true;
        }
        return false;
    }

    /**
     * Returns whether a generic Litho component needs an element protobuf buffer check to tell
     * whether it is a Short (used for Search and modern feed layouts). Only returns non-zero for
     * the leaf component itself, not nested child nodes like {@code |text.e} or {@code |image.e}.
     */
    public static int candidateBufferKind(String contextString) {
        if (contextString == null || contextString.isEmpty()) return BUFFER_NONE;
        int[] range = extractPathRange(contextString);
        int start = range[0];
        int end = range[1];

        for (String token : CANDIDATE_VIDEO_PATHS) {
            if (isCurrentElement(contextString, start, end, token)) {
                return BUFFER_VIDEO_OR_SHELF;
            }
        }
        if (isCurrentElement(contextString, start, end, SHELF_HEADER_PATH)) {
            return BUFFER_SHELF_HEADER;
        }
        return BUFFER_NONE;
    }

    /** Checks encoded Litho element protobuf bytes for Shorts thumbnails or a "Shorts" header. */
    public static boolean isShortsBuffer(int kind, byte[] buffer) {
        if (kind == BUFFER_NONE || buffer == null || buffer.length == 0) return false;
        if (containsBytes(buffer, REGULAR_VIDEO_THUMBNAIL_BYTES)) return false;

        if (kind == BUFFER_SHELF_HEADER) {
            return containsBytes(buffer, SHORTS_HEADER_PROTO_BYTES);
        }
        for (byte[] marker : SHORTS_THUMBNAIL_BYTES) {
            if (containsBytes(buffer, marker)) return true;
        }
        return false;
    }

    private static int[] extractPathRange(String s) {
        int pb = s.indexOf("pathBuilder=");
        if (pb >= 0) {
            int start = pb + "pathBuilder=".length();
            int end = findFieldEnd(s, start);
            return new int[]{start, end};
        }
        int idProp = s.indexOf("identifierProperty=");
        if (idProp >= 0) {
            int space = s.indexOf(' ', idProp);
            if (space >= 0 && space + 1 < s.length()) {
                int start = space + 1;
                int end = findFieldEnd(s, start);
                if (s.indexOf(".e", start) >= 0 && s.indexOf(".e", start) < end) {
                    return new int[]{start, end};
                }
            }
        }
        return new int[]{0, s.length()};
    }

    private static int findFieldEnd(String s, int from) {
        int len = s.length();
        for (int i = from; i < len; i++) {
            char c = s.charAt(i);
            if (c == ',' || c == '}' || c == '\n') return i;
        }
        return len;
    }

    private static boolean isCurrentElement(String s, int start, int end, String token) {
        int tokenLen = token.length();
        int searchFrom = start;
        while (searchFrom < end) {
            int pos = s.indexOf(token, searchFrom);
            if (pos < 0 || pos + tokenLen > end) return false;
            boolean leftBoundary = pos == start
                    || s.charAt(pos - 1) == '|'
                    || s.charAt(pos - 1) == '='
                    || s.charAt(pos - 1) == ' ';
            if (leftBoundary) {
                int nextElement = s.indexOf(".e", pos + tokenLen);
                if (nextElement < 0 || nextElement >= end) {
                    return true;
                }
            }
            searchFrom = pos + 1;
        }
        return false;
    }

    private static boolean containsBytes(byte[] haystack, byte[] needle) {
        int limit = haystack.length - needle.length;
        if (limit < 0) return false;
        byte first = needle[0];
        for (int i = 0; i <= limit; i++) {
            if (haystack[i] != first) continue;
            boolean matched = true;
            for (int j = 1; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    matched = false;
                    break;
                }
            }
            if (matched) return true;
        }
        return false;
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }
}

/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * The push kinds are the ones Hushfacebook's NotificationKinds names
 * (https://github.com/SysAdminDoC/Hushfacebook, GPL-3.0, Copyright 2026 Hushfacebook contributors).
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.extension.facebook.notifications;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import app.morphe.extension.facebook.settings.FlyboySettings;
import app.morphe.extension.facebook.shim.HookStatus;

/**
 * Answers, for each push Facebook is about to show in the system tray, whether to drop it. The
 * patch asks right where Facebook posts a push, with the push's type string.
 *
 * <p>This blocks a list of kinds known to be feed, group, event and suggestion pushes. Anything
 * not on the list posts as Facebook sent it, so Marketplace, chat, comments, friend requests and
 * login alerts always come through. A type this does not recognise is never blocked.
 *
 * <p>It only covers pushes, not the list on the Notifications tab inside the app.
 */
public final class NotificationFilter {
    /** Push kinds that are not about Marketplace, chats or your own account. */
    static final Set<String> QUIETED = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            // Trending and picked-for-you videos.
            "TOP_TRENDING_VIDEO", "PERSONALIZED_REELS",
            // "On this day" memories and birthdays.
            "ONTHISDAY", "BIRTHDAY_REMINDER",
            // Digests of groups, pages and creators.
            "GROUP_HIGHLIGHTS", "GROUP_NF_HIGHLIGHTS", "PAGE_HIGHLIGHTS", "CREATOR_HIGHLIGHTS",
            // Friend suggestions, not friend requests.
            "PYMK_EMAIL",
            // Places near you and the weather.
            "PLACE_FEED_NEARBY", "NEAR_SAVED_PLACE", "WEATHER_NOWCAST",
            // "Finish setting up your account".
            "FB_REGISTRATION_REMINDER",
            // Group activity, event invites and live videos.
            "GROUP_ACTIVITY", "EVENT_INVITE", "LIVE_VIDEO", "LIVE_VIDEO_EXPLICIT",
            // Likes and reactions.
            "LIKE", "FEEDBACK_REACTION_GENERIC")));

    private static final Pattern CONSTANT_NAME = Pattern.compile("[A-Za-z0-9_]{1,80}");
    private static final String FAMILY = "Notification filter";

    private NotificationFilter() {
    }

    /**
     * Injection point where Facebook posts a push. [type] is the push's type string, which may
     * carry a suffix after a colon. Answers true to drop the push. Never throws.
     */
    public static boolean block(@Nullable String type) {
        try {
            String kind = kindOf(type);
            if (kind == null || !QUIETED.contains(kind)) return false;
            return FlyboySettings.get(FlyboySettings.QUIET_NOTIFICATIONS, true);
        } catch (Throwable failure) {
            HookStatus.threw(FAMILY, "push", failure);
            return false;
        }
    }

    /** The type's name before any colon, in upper case, or null when it isn't a constant's name. */
    @Nullable
    static String kindOf(@Nullable String type) {
        if (type == null) return null;
        int colon = type.indexOf(':');
        String head = colon >= 0 ? type.substring(0, colon) : type;
        return CONSTANT_NAME.matcher(head).matches() ? head.toUpperCase(Locale.ROOT) : null;
    }
}

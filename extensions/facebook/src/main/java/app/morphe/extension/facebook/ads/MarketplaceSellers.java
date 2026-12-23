/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook (GPL-3.0).
 * Modified for Flyboy Patches: lightweight blocked-seller filter backed by FlyboySettings.
 */
package app.morphe.extension.facebook.ads;

import androidx.annotation.Nullable;

import app.morphe.extension.facebook.settings.FlyboySettings;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Matches Marketplace listing edges against a user-edited list of blocked seller IDs.
 * Reads {@code csr_signals.seller_id}, {@code marketplace_listing_seller.id}, and base64
 * {@code reportable_id} without needing extra UI or seller-history hooks.
 */
final class MarketplaceSellers {
    static final String SELLER = "marketplace_listing_seller";
    static final String SIGNALS = "csr_signals";
    static final String SELLER_ID = "seller_id";
    static final String ID = "id";
    static final String REPORTABLE_ID = "reportable_id";
    static final String BLOCKED_REASON = "blocked seller";
    static final String REMOVED_SELLERS = "sellers removed";

    private static final int MAX_DEPTH = 8;

    private MarketplaceSellers() {
    }

    static Set<String> blockedIds() {
        Set<String> ids = new HashSet<>();
        for (String entry : FlyboySettings.words(FlyboySettings.BLOCKED_SELLERS, "")) {
            String trimmed = entry.trim();
            if (isId(trimmed)) ids.add(trimmed);
        }
        return ids.isEmpty() ? Collections.emptySet() : ids;
    }

    private static boolean isId(@Nullable String id) {
        if (id == null || id.isEmpty() || id.length() > 24) return false;
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    static boolean by(Set<String> sellers, String s, MarketplaceSearchAds.Value result) {
        return !sellers.isEmpty() && by(sellers, s, result, 0);
    }

    private static boolean by(Set<String> sellers, String s, MarketplaceSearchAds.Value value, int depth) {
        if (value.kind != '{' || depth > MAX_DEPTH) return false;
        String signalled = string(s, value.member(s, SIGNALS), SELLER_ID);
        if (signalled != null && sellers.contains(signalled)) return true;
        String named = string(s, value.member(s, SELLER), ID);
        if (named != null && sellers.contains(named)) return true;
        if (reports(sellers, string(s, value, REPORTABLE_ID))) return true;
        for (MarketplaceSearchAds.Value child : value.items) {
            if (by(sellers, s, child, depth + 1)) return true;
        }
        return false;
    }

    private static boolean reports(Set<String> sellers, @Nullable String reportable) {
        if (reportable == null) return false;
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(
                    MarketplaceSearchSyntax.Json.unescape(reportable, 0, reportable.length())
                            .replace('-', '+').replace('_', '/'));
        } catch (IllegalArgumentException notBase64) {
            return false;
        }
        String decoded = new String(bytes, StandardCharsets.ISO_8859_1);
        for (int from = 0; from < decoded.length(); from++) {
            int to = from;
            while (to < decoded.length() && decoded.charAt(to) >= '0' && decoded.charAt(to) <= '9') to++;
            if (to > from && sellers.contains(decoded.substring(from, to))) return true;
            from = to;
        }
        return false;
    }

    @Nullable
    private static String string(String s, @Nullable MarketplaceSearchAds.Value object, String name) {
        if (object == null || object.kind != '{') return null;
        MarketplaceSearchAds.Value value = object.member(s, name);
        return value == null || value.kind != '"' ? null : s.substring(value.start + 1, value.end - 1);
    }
}

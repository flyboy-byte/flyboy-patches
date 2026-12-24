/*
 * Copyright 2026 browzomje
 * https://github.com/browzomje/browzomje-patches (GPL-3.0, commit 1f8e480).
 * Modified for Flyboy Patches: offline-only tracking parameter stripping (no network calls).
 */
package app.morphe.extension.pinterest;

import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure-Java offline URL tracking-parameter stripper for Pinterest links. */
public final class UrlStripper {
    private static final Set<String> TRACKING_PARAMS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "utm_source", "utm_medium", "utm_campaign", "utm_content", "utm_term",
            "utm_id", "utm_creative_format", "utm_marketing_tactic",
            "fbclid", "gclid", "gbraid", "wbraid", "yclid", "ttclid", "twclid",
            "li_fat_id", "mc_cid", "mc_eid", "igshid",
            "amp_client_id", "app_upsell_type", "invite_code", "sfo", "sender"
    )));

    private static final Pattern ANY_URL = Pattern.compile("https?://[^\\s]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern PINTEREST_HOST = Pattern.compile(
            "(?:[a-z0-9-]+\\.)*pinterest\\.(?:com|co\\.uk|com\\.au|ca|de|es|fr|it|jp)");

    private UrlStripper() {}

    /** Strips tracking query parameters from Pinterest URLs inside [text]. Fails open. */
    public static String cleanText(String text) {
        if (text == null || text.isEmpty() || !text.contains("http")) return text;
        try {
            Matcher m = ANY_URL.matcher(text);
            StringBuilder out = null;
            int last = 0;
            while (m.find()) {
                String raw = m.group();
                String cleaned = cleanUrl(raw);
                if (!cleaned.equals(raw)) {
                    if (out == null) out = new StringBuilder(text.length());
                    out.append(text, last, m.start()).append(cleaned);
                    last = m.end();
                }
            }
            if (out == null) return text;
            return out.append(text, last, text.length()).toString();
        } catch (Throwable ignored) {
            return text;
        }
    }

    /** Strips known tracking query params from a single Pinterest URL. */
    public static String cleanUrl(String urlString) {
        if (urlString == null) return null;
        try {
            URI uri = URI.create(urlString);
            String host = uri.getHost();
            if (host == null || !PINTEREST_HOST.matcher(host.toLowerCase(Locale.ROOT)).matches()) {
                return urlString;
            }
            String rawQuery = uri.getRawQuery();
            if (rawQuery == null || rawQuery.isEmpty()) return urlString;

            StringBuilder kept = new StringBuilder();
            boolean removed = false;
            boolean first = true;
            for (String param : rawQuery.split("&", -1)) {
                int eq = param.indexOf('=');
                String name = (eq < 0 ? param : param.substring(0, eq)).toLowerCase(Locale.ROOT);
                if (TRACKING_PARAMS.contains(name)) {
                    removed = true;
                    continue;
                }
                if (!first) kept.append('&');
                kept.append(param);
                first = false;
            }
            if (!removed) return urlString;

            StringBuilder rebuilt = new StringBuilder();
            rebuilt.append(uri.getScheme()).append("://").append(uri.getRawAuthority());
            if (uri.getRawPath() != null) rebuilt.append(uri.getRawPath());
            if (!first) rebuilt.append('?').append(kept);
            if (uri.getRawFragment() != null) rebuilt.append('#').append(uri.getRawFragment());
            return rebuilt.toString();
        } catch (Throwable ignored) {
            return urlString;
        }
    }
}

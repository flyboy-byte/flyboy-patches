/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook (GPL-3.0).
 * Modified for Flyboy Patches: standalone Marketplace fake/free price detection.
 */
package app.morphe.extension.facebook.ads;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Detects whether a Marketplace listing's price is free ($0) or a stand-in fake price
 * ($1, $123, $1,234, $1,111, $999,999, etc.).
 *
 * <p>Every tile carries {@code listing_price {amount_with_offset, currency}}, the amount in the
 * currency's smallest unit as a string of digits ("100" is $1). Missing or malformed prices are
 * left alone. Free listings stay in searches that explicitly ask for "free".
 */
final class MarketplacePrices {
    static final String LISTING_PRICE = "listing_price";
    static final String AMOUNT = "amount_with_offset";
    static final String CURRENCY = "currency";
    static final String FREE_REASON = "price free";
    static final String FAKE_REASON = "price stand-in";
    static final String REMOVED_PRICES = "prices removed";

    private static final Set<String> WHOLE = new HashSet<>(Arrays.asList(
            "CLP", "COP", "CRC", "HUF", "ISK", "IDR", "JPY", "KRW", "PYG", "TZS", "TWD", "VND", "IQD", "NTD"));
    private static final String THOUSANDTHS = "TND";
    private static final String IN_A_ROW = "123456789";
    private static final int FEWEST_DIGITS = 3;
    private static final int FEWEST_NINES = 6;
    private static final int FEWEST_NINES_WHOLE = 8;

    private static final Set<String> FREE_WORDS = new HashSet<>(Arrays.asList(
            "free", "gratis", "gratuit", "gratuite", "gratuits", "gratuites", "gratuito", "gratuita", "gratuitos",
            "gratuitas", "gratuiti", "grátis", "kostenlos", "umsonst", "verschenken", "ücretsiz", "bedava",
            "бесплатно", "даром", "безплатно", "безплатен", "безплатна", "مجانا", "مجاني", "مجانية"));
    private static final String[] FREE_ANYWHERE = {"무료", "ฟรี", "miễn phí", "免费", "免費"};

    enum Kind { REAL, FREE, STAND_IN }

    private static volatile boolean freeAsked;

    private MarketplacePrices() {
    }

    static Kind kind(String s, MarketplaceSearchAds.Value result) {
        MarketplaceSearchAds.Value price = price(s, result, 0);
        if (price == null) return Kind.REAL;
        String amount = string(s, price.member(s, AMOUNT));
        String currency = string(s, price.member(s, CURRENCY));
        return amount == null || currency == null ? Kind.REAL : kind(amount, currency);
    }

    static Kind kind(String amount, String currency) {
        if (amount.isEmpty() || amount.length() > 18) return Kind.REAL;
        for (int i = 0; i < amount.length(); i++) {
            if (amount.charAt(i) < '0' || amount.charAt(i) > '9') return Kind.REAL;
        }
        int first = 0;
        while (first < amount.length() && amount.charAt(first) == '0') first++;
        String number = amount.substring(first);
        if (number.isEmpty()) return Kind.FREE;
        String code = currency.toUpperCase(Locale.ROOT);
        boolean whole = WHOLE.contains(code);
        String cents = whole ? "" : THOUSANDTHS.equals(code) ? "000" : "00";
        if (!number.endsWith(cents)) return Kind.REAL;
        number = number.substring(0, number.length() - cents.length());
        return standsIn(number, whole) ? Kind.STAND_IN : Kind.REAL;
    }

    private static boolean standsIn(String number, boolean whole) {
        if (number.equals("1")) return true;
        if (number.length() < FEWEST_DIGITS) return false;
        return IN_A_ROW.startsWith(number) || all(number, '1')
                || number.length() >= (whole ? FEWEST_NINES_WHOLE : FEWEST_NINES) && all(number, '9');
    }

    private static boolean all(String number, char digit) {
        for (int i = 0; i < number.length(); i++) {
            if (number.charAt(i) != digit) return false;
        }
        return true;
    }

    @Nullable
    private static MarketplaceSearchAds.Value price(String s, MarketplaceSearchAds.Value value, int depth) {
        if (value.kind != '{' || depth > 6) return null;
        MarketplaceSearchAds.Value price = value.member(s, LISTING_PRICE);
        if (price != null && price.kind == '{') return price;
        for (MarketplaceSearchAds.Value child : value.items) {
            MarketplaceSearchAds.Value found = price(s, child, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    @Nullable
    private static String string(String s, @Nullable MarketplaceSearchAds.Value value) {
        return value == null || value.kind != '"' ? null : s.substring(value.start + 1, value.end - 1);
    }

    static boolean freeAsked() {
        return freeAsked;
    }

    static void searched(@Nullable String variables, boolean results) {
        if (variables == null || variables.isEmpty()) return;
        boolean asks;
        try {
            MarketplaceSearchAds.Value root = MarketplaceSearchAds.Parser.whole(variables);
            asks = asks(variables, root, "");
        } catch (Exception unreadable) {
            asks = true;
        }
        if (asks || results) freeAsked = asks;
    }

    private static boolean asks(String s, MarketplaceSearchAds.Value value, String name) {
        if (value.kind == '{' || value.kind == '[') {
            boolean asks = false;
            for (int i = 0; i < value.items.size(); i++) {
                String inner = value.kind == '[' ? name
                        : s.substring(value.names.get(i)[0], value.names.get(i)[1]).toLowerCase(Locale.ROOT);
                asks |= asks(s, value.items.get(i), inner);
            }
            return asks;
        }
        String text = value.kind == '"' ? s.substring(value.start + 1, value.end - 1) : s.substring(value.start, value.end);
        if (name.contains("price")) {
            return text.equals("0") && (name.contains("max") || name.contains("upper"));
        }
        if (name.contains("seo") || name.contains("category") || name.contains("vanity")) {
            return text.equalsIgnoreCase("free") || text.toLowerCase(Locale.ROOT).endsWith("/free");
        }
        return name.contains("query") && value.kind == '"'
                && saysFree(MarketplaceSearchSyntax.Json.unescape(s, value.start + 1, value.end - 1));
    }

    static boolean saysFree(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String word : lower.split("[^\\p{L}\\p{M}\\p{N}-]+")) {
            if (FREE_WORDS.contains(word)) return true;
        }
        for (String free : FREE_ANYWHERE) {
            if (lower.contains(free)) return true;
        }
        return false;
    }

    static void forget() {
        freeAsked = false;
    }
}

/*
 * Copyright 2026 josselinonduty
 * https://github.com/josselinonduty/morphe-patches (GPL-3.0).
 * Modified for Flyboy Patches: standalone patch-time SQL contact filtering (no runtime settings UI).
 */
package app.morphe.extension.snapchat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes accounts (My AI, Team Snapchat) from Snapchat's contact lists (new chat, send to,
 * search, groups, chat list) at the source by rewriting SQL queries on Friend/Feed tables.
 * Pure Java (no android.* imports) so unit tests run directly with javac + JUnit.
 */
@SuppressWarnings("unused")
public final class ContactFilter {
    private ContactFilter() {}

    public static final int MY_AI = 1;
    public static final int TEAM_SNAPCHAT = 2;

    private static volatile int enabled;

    private static final Pattern SOURCE = Pattern.compile(
            "(?i)\\bFROM\\s+(FriendWithUsername|Friend|Feed)\\b(?:\\s+AS\\s+(\\w+))?");

    // Single-account lookups stay unfiltered so profiles/threads resolved by id keep working.
    private static final Pattern LOOKUP = Pattern.compile(
            "(?i)\\b(?:userId|username|_id|key)\\s*=\\s*\\?");

    public static void enable(int mask) {
        enabled |= mask;
    }

    static void resetForTest() {
        enabled = 0;
    }

    /** Called with every SQL query before it runs. Returns it unchanged when nothing applies. */
    public static String rewrite(String sql) {
        if (sql == null || enabled == 0 || (sql.indexOf("Friend") < 0 && sql.indexOf("Feed") < 0)) {
            return sql;
        }
        List<String[]> removed = removedAccounts();
        if (removed.isEmpty() || LOOKUP.matcher(sql).find()) return sql;

        String usernames = quoted(removed, 0);
        String userIds = quoted(removed, 1);

        Matcher source = SOURCE.matcher(sql);
        StringBuffer out = new StringBuffer(sql.length() + 96);
        boolean changed = false;
        while (source.find()) {
            String table = source.group(1);
            String alias = source.group(2) != null ? source.group(2) : table;
            String account = "COALESCE(username, '') NOT IN (" + usernames + ")"
                    + " AND COALESCE(userId, '') NOT IN (" + userIds + ")";
            // Keep group conversations (friendRowId IS NULL).
            String where = table.equalsIgnoreCase("Feed")
                    ? "friendRowId IS NULL OR friendRowId IN (SELECT _id FROM Friend WHERE " + account + ")"
                    : account;
            source.appendReplacement(out, Matcher.quoteReplacement(
                    "FROM (SELECT * FROM " + table + " WHERE " + where + ") AS " + alias));
            changed = true;
        }
        if (!changed) return sql;
        source.appendTail(out);
        return out.toString();
    }

    private static List<String[]> removedAccounts() {
        List<String[]> removed = new ArrayList<>(2);
        if ((enabled & MY_AI) != 0) {
            removed.add(new String[]{"myai", "b42f1f70-5a8b-4c53-8c25-34e7ec9e6781"});
        }
        if ((enabled & TEAM_SNAPCHAT) != 0) {
            removed.add(new String[]{"teamsnapchat", "84ee8839-3911-492d-8b94-72dd80f3713a"});
        }
        return removed;
    }

    private static String quoted(List<String[]> accounts, int column) {
        StringBuilder out = new StringBuilder();
        for (String[] account : accounts) {
            if (out.length() > 0) out.append(',');
            out.append('\'').append(account[column]).append('\'');
        }
        return out.toString();
    }
}

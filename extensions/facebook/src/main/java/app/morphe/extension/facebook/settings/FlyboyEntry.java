/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * The launcher shortcut and the way it reaches Facebook's main screen follow Hushfacebook's
 * SettingsEntry (https://github.com/SysAdminDoC/Hushfacebook, GPL-3.0, Copyright 2026 Hushfacebook
 * contributors), reduced to what one small dialog needs.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.extension.facebook.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.facebook.ads.MarketplaceAdFilter;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Opens the Marketplace only settings: a launcher shortcut ("Marketplace settings", long-press
 * Facebook's icon) starts Facebook with an extra, and the main screen shows a dialog for it. Nothing
 * here edits Facebook's manifest or resources.
 *
 * <p>Every method fails open: a failure leaves Facebook as it was and writes a log line.
 */
@SuppressWarnings("unused")
public final class FlyboyEntry {
    static final String EXTRA_OPEN_SETTINGS = "app.morphe.extension.facebook.FLYBOY_SETTINGS";
    private static final String SHORTCUT_ID = "flyboy_marketplace_settings";
    /** The launcher entry Facebook's own icon starts, which forwards its extras to the main screen. */
    private static final String LAUNCHER = "com.facebook.katana.LoginActivity";
    private static final String TAG = "morphe: FlyboyEntry";
    private static final long SHOW_DELAY_MS = 700;

    private static final AtomicBoolean showing = new AtomicBoolean();

    private FlyboyEntry() {
    }

    /**
     * Injection point at the start of the application's onCreate, in every process Facebook runs.
     * Gives the settings file its place and, in the main process, puts the shortcut on the icon.
     */
    public static void onApplicationCreate(Context context) {
        try {
            FlyboySettings.init(context);
            if (isMainProcess(context)) {
                Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
                new Thread(() -> publishShortcut(app), "flyboy-shortcut").start();
            }
        } catch (Throwable failure) {
            Log.w(TAG, "application start failed", failure);
        }
    }

    /** Injection point at the start of the main screen's onCreate. */
    public static void onActivityCreate(Activity activity) {
        noteIntent(activity, activity == null ? null : activity.getIntent());
        watchTitles(activity);
    }

    /** Injection point at the start of the main screen's onNewIntent. */
    public static void onNewIntent(Activity activity, Intent intent) {
        noteIntent(activity, intent);
    }

    private static void noteIntent(@Nullable Activity activity, @Nullable Intent intent) {
        try {
            if (activity == null || intent == null || !intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) return;
            intent.removeExtra(EXTRA_OPEN_SETTINGS);
            // Facebook builds its screen first; the dialog opens over it once it is up.
            new Handler(Looper.getMainLooper()).postDelayed(() -> show(activity), SHOW_DELAY_MS);
        } catch (Throwable failure) {
            Log.w(TAG, "could not note the settings request", failure);
        }
    }

    /** The screen title is only looked for in the top part of the window. */
    private static final float TITLE_AREA = 0.15f;
    /** Smaller text than this is not a screen title. */
    private static final float TITLE_MIN_SP = 24f;
    private static final long SCAN_DELAY_MS = 400;
    private static final String HINT_SHOWN = "settings_hint_shown";

    /** Titles that already carry the long press, held weakly so a closed screen frees them. */
    private static final Set<View> marked = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * Gives the big title at the top of the screen ("Marketplace", "Notifications", the profile
     * screen's) a long press that opens the settings. The title is found by how it looks, a large
     * text near the top of the window, not by anything in Facebook's code, which Facebook renames
     * between releases. Facebook rebuilds its screens as you switch tabs, so the search runs again,
     * at most every few tenths of a second, whenever the layout changes.
     */
    private static void watchTitles(@Nullable Activity activity) {
        try {
            if (activity == null) return;
            View decor = activity.getWindow().getDecorView();
            Handler handler = new Handler(Looper.getMainLooper());
            AtomicBoolean queued = new AtomicBoolean();
            ViewTreeObserver.OnGlobalLayoutListener listener = () -> {
                if (!queued.compareAndSet(false, true)) return;
                handler.postDelayed(() -> {
                    queued.set(false);
                    try {
                        if (!activity.isFinishing() && !activity.isDestroyed()) markTitles(activity, decor);
                    } catch (Throwable failure) {
                        Log.w(TAG, "title scan failed", failure);
                    }
                }, SCAN_DELAY_MS);
            };
            decor.getViewTreeObserver().addOnGlobalLayoutListener(listener);
        } catch (Throwable failure) {
            Log.w(TAG, "could not watch the titles", failure);
        }
    }

    private static void markTitles(Activity activity, View root) {
        int height = root.getHeight();
        if (height <= 0) return;
        float minPixels = TITLE_MIN_SP * activity.getResources().getDisplayMetrics().scaledDensity;
        int[] at = new int[2];
        if (markTitlesIn(activity, root, height * TITLE_AREA, minPixels, at)) hintOnce(activity);
    }

    /** Returns whether a title was newly marked in [view] or below it. */
    private static boolean markTitlesIn(Activity activity, View view, float limit, float minPixels, int[] at) {
        if (view.getVisibility() != View.VISIBLE) return false;
        boolean marked = false;
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            if (text.getTextSize() >= minPixels && text.getText() != null && text.getText().length() > 0
                    && !FlyboyEntry.marked.contains(view)) {
                view.getLocationInWindow(at);
                if (at[1] >= 0 && at[1] < limit) {
                    view.setOnLongClickListener(v -> {
                        show(activity);
                        return true;
                    });
                    FlyboyEntry.marked.add(view);
                    marked = true;
                }
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                marked |= markTitlesIn(activity, group.getChildAt(i), limit, minPixels, at);
            }
        }
        return marked;
    }

    /** Tells the person once, after the first title was marked, where the settings are. */
    private static void hintOnce(Activity activity) {
        try {
            if (FlyboySettings.get(HINT_SHOWN, false)) return;
            FlyboySettings.set(HINT_SHOWN, true);
            Toast.makeText(activity, "Long-press the title at the top for Marketplace settings",
                    Toast.LENGTH_LONG).show();
        } catch (Throwable failure) {
            Log.w(TAG, "could not show the hint", failure);
        }
    }

    private static boolean isMainProcess(Context context) {
        return context.getPackageName().equals(Application.getProcessName());
    }

    private static void publishShortcut(Context app) {
        try {
            ShortcutManager manager = app.getSystemService(ShortcutManager.class);
            if (manager == null) return;
            Intent open = new Intent(Intent.ACTION_VIEW)
                    .setComponent(new ComponentName(app.getPackageName(), LAUNCHER))
                    .putExtra(EXTRA_OPEN_SETTINGS, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ShortcutInfo info = new ShortcutInfo.Builder(app, SHORTCUT_ID)
                    .setShortLabel("Settings")
                    .setLongLabel("Marketplace settings")
                    .setIcon(Icon.createWithResource(app, app.getApplicationInfo().icon))
                    .setIntent(open)
                    .setRank(0)
                    .build();
            // Pushes out the lowest-ranked dynamic shortcut when Facebook's own fill the limit.
            manager.pushDynamicShortcut(info);
        } catch (Throwable failure) {
            Log.w(TAG, "could not publish the shortcut", failure);
        }
    }

    /** Shown under the title. Changes with the bundle's version in gradle.properties. */
    private static final String VERSION = "2.28.0";
    private static final int ACCENT = 0xFF1877F2;

    private static void show(Activity activity) {
        try {
            if (activity.isFinishing() || activity.isDestroyed() || !showing.compareAndSet(false, true)) return;
            float density = activity.getResources().getDisplayMetrics().density;
            int pad = (int) (20 * density);

            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(pad, (int) (4 * density), pad, (int) (8 * density));

            column.addView(section(activity, "Ads"));
            column.addView(row(activity, "Hide sponsored listings",
                    "Asks Facebook to leave ads out of the Marketplace feed, takes out any that still come, "
                            + "skips the ad-only requests and doesn't draw video ads.",
                    FlyboySettings.HIDE_SPONSORED, true));
            column.addView(row(activity, "Hide ads in search",
                    "Takes ads out of Marketplace search results before they are drawn.",
                    FlyboySettings.HIDE_SEARCH_ADS, true));

            column.addView(section(activity, "Listings"));
            column.addView(row(activity, "Hide listings by title words",
                    "Drops listings whose title holds a word from your list, in search and in the feed. "
                            + "Whole words only, so a word never matches the middle of another.",
                    FlyboySettings.HIDE_TITLES, true));
            column.addView(wordList(activity));
            column.addView(row(activity, "Hide made-up prices",
                    "Drops listings priced $1, $123, $1,234, $1,111, or $999,999 as placeholders.",
                    FlyboySettings.HIDE_FAKE_PRICES, true));
            column.addView(row(activity, "Hide free listings",
                    "Drops $0 listings unless your search explicitly asks for free.",
                    FlyboySettings.HIDE_FREE_LISTINGS, false));
            column.addView(sellerList(activity));

            column.addView(section(activity, "Notifications"));
            column.addView(row(activity, "Quiet notifications",
                    "Stops pushes about feed videos, memories, birthdays, group and event activity, "
                            + "friend suggestions, likes and live videos. Marketplace, chat, comments, "
                            + "friend requests and login alerts still arrive. Does not change the "
                            + "list inside the Notifications tab.",
                    FlyboySettings.QUIET_NOTIFICATIONS, true));

            column.addView(section(activity, "Chat privacy"));
            column.addView(row(activity, "Hide typing indicator",
                    "Others don't see that you're typing in chats and comment boxes.",
                    FlyboySettings.HIDE_TYPING, false));
            column.addView(row(activity, "Hide read receipts",
                    "People don't see that you read their chat messages. Replying may still show it.",
                    FlyboySettings.HIDE_READ_RECEIPTS, false));

            column.addView(section(activity, "App"));
            column.addView(row(activity, "Stop update prompts",
                    "Facebook can't update a patched app, so its update prompts lead nowhere. "
                            + "Update through Morphe Manager instead.",
                    FlyboySettings.STOP_UPDATES, true));

            column.addView(section(activity, "Since Facebook started"));
            TextView counts = new TextView(activity);
            counts.setText(MarketplaceAdFilter.activity());
            counts.setTextSize(14);
            counts.setLineSpacing(0, 1.2f);
            counts.setPadding(0, (int) (6 * density), 0, 0);
            column.addView(counts);

            TextView footer = new TextView(activity);
            footer.setText("Ad and title changes apply to the next thing Marketplace loads. Pull to refresh "
                    + "if a screen is already open. If something breaks, turn its switch off here.");
            footer.setTextSize(12);
            footer.setAlpha(0.6f);
            footer.setPadding(0, (int) (16 * density), 0, 0);
            column.addView(footer);

            ScrollView scroll = new ScrollView(activity);
            scroll.addView(column);

            LinearLayout header = new LinearLayout(activity);
            header.setOrientation(LinearLayout.VERTICAL);
            header.setPadding(pad, (int) (20 * density), pad, (int) (8 * density));
            TextView title = new TextView(activity);
            title.setText("Marketplace settings");
            title.setTextSize(22);
            title.setTypeface(null, Typeface.BOLD);
            header.addView(title);
            TextView version = new TextView(activity);
            version.setText("Flyboy Patches " + VERSION + " \u00b7 Facebook 585 / 589 / 591");
            version.setTextSize(13);
            version.setAlpha(0.6f);
            header.addView(version);

            new AlertDialog.Builder(activity)
                    .setCustomTitle(header)
                    .setView(scroll)
                    .setPositiveButton("Done", null)
                    .setOnDismissListener(dialog -> showing.set(false))
                    .show();
        } catch (Throwable failure) {
            showing.set(false);
            Log.w(TAG, "could not show the settings", failure);
        }
    }

    private static View section(Context context, String name) {
        TextView label = new TextView(context);
        label.setText(name.toUpperCase(java.util.Locale.ROOT));
        label.setTextSize(12);
        label.setTypeface(null, Typeface.BOLD);
        label.setLetterSpacing(0.08f);
        label.setTextColor(ACCENT);
        float density = context.getResources().getDisplayMetrics().density;
        label.setPadding(0, (int) (20 * density), 0, (int) (2 * density));
        return label;
    }

    /** A switch row: the name and what it does on the left, the switch on the right. */
    private static View row(Context context, String title, String summary, String key, boolean fallback) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, (int) (10 * density), 0, (int) (10 * density));

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(context);
        name.setText(title);
        name.setTextSize(16);
        text.addView(name);
        TextView note = new TextView(context);
        note.setText(summary);
        note.setTextSize(13);
        note.setAlpha(0.65f);
        text.addView(note);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(context);
        toggle.setChecked(FlyboySettings.get(key, fallback));
        toggle.setOnCheckedChangeListener((button, checked) -> FlyboySettings.set(key, checked));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.setMarginStart((int) (16 * density));
        row.addView(toggle, at);
        row.setOnClickListener(v -> toggle.toggle());
        return row;
    }

    /** The editable word list under its switch, saved as it is typed. */
    private static View wordList(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, (int) (6 * density));

        EditText words = new EditText(context);
        words.setText(FlyboySettings.getString(FlyboySettings.TITLE_WORDS, FlyboySettings.DEFAULT_TITLE_WORDS));
        words.setHint("words, separated by commas");
        words.setTextSize(14);
        words.setMinLines(3);
        words.setGravity(Gravity.TOP | Gravity.START);
        words.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        words.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                FlyboySettings.setString(FlyboySettings.TITLE_WORDS, s.toString());
            }
        });
        box.addView(words);

        TextView reset = new TextView(context);
        reset.setText("Reset to the starting list");
        reset.setTextSize(13);
        reset.setTextColor(ACCENT);
        reset.setPadding(0, (int) (8 * density), 0, (int) (4 * density));
        reset.setOnClickListener(v -> words.setText(FlyboySettings.DEFAULT_TITLE_WORDS));
        box.addView(reset);
        return box;
    }

    /** Editable list of blocked Marketplace seller IDs (numeric profile IDs), saved as typed. */
    private static View sellerList(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, (int) (6 * density), 0, (int) (6 * density));

        TextView label = new TextView(context);
        label.setText("Blocked seller IDs");
        label.setTextSize(15);
        box.addView(label);

        TextView hint = new TextView(context);
        hint.setText("Comma-separated numeric Facebook seller IDs to hide from Marketplace.");
        hint.setTextSize(12);
        hint.setAlpha(0.65f);
        box.addView(hint);

        EditText sellers = new EditText(context);
        sellers.setText(FlyboySettings.getString(FlyboySettings.BLOCKED_SELLERS, ""));
        sellers.setHint("e.g. 100001234567890, 61550123456789");
        sellers.setTextSize(14);
        sellers.setMinLines(1);
        sellers.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        sellers.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                FlyboySettings.setString(FlyboySettings.BLOCKED_SELLERS, s.toString());
            }
        });
        box.addView(sellers);
        return box;
    }
}

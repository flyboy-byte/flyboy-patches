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
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Toast;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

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

    private static void show(Activity activity) {
        try {
            if (activity.isFinishing() || activity.isDestroyed() || !showing.compareAndSet(false, true)) return;

            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (20 * activity.getResources().getDisplayMetrics().density);
            column.setPadding(pad, pad / 2, pad, 0);

            column.addView(row(activity, "Quiet notifications",
                    "Stops pushes about feed videos, memories, birthdays, group and event activity, "
                            + "friend suggestions, likes and live videos. Marketplace, chat, comments, "
                            + "friend requests and login alerts still arrive. Does not change the "
                            + "list inside the Notifications tab.",
                    FlyboySettings.QUIET_NOTIFICATIONS, true));

            ScrollView scroll = new ScrollView(activity);
            scroll.addView(column);
            new AlertDialog.Builder(activity)
                    .setTitle("Marketplace settings")
                    .setView(scroll)
                    .setPositiveButton("Done", null)
                    .setOnDismissListener(dialog -> showing.set(false))
                    .show();
        } catch (Throwable failure) {
            showing.set(false);
            Log.w(TAG, "could not show the settings", failure);
        }
    }

    private static View row(Context context, String title, String summary, String key, boolean fallback) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        int gap = (int) (12 * context.getResources().getDisplayMetrics().density);
        row.setPadding(0, gap, 0, gap);

        CheckBox box = new CheckBox(context);
        box.setText(title);
        box.setTextSize(16);
        box.setChecked(FlyboySettings.get(key, fallback));
        box.setOnCheckedChangeListener((button, checked) -> FlyboySettings.set(key, checked));
        row.addView(box);

        TextView note = new TextView(context);
        note.setText(summary);
        note.setTextSize(13);
        note.setAlpha(0.7f);
        note.setPadding((int) (32 * context.getResources().getDisplayMetrics().density), 0, 0, 0);
        row.addView(note);
        return row;
    }
}

/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * Adapted from FlyboyEntry (Facebook) / Hushfacebook SettingsEntry (GPL-3.0).
 * Opens an in-app Flyboy X Settings dialog from a launcher shortcut ("X settings") or by
 * long-pressing the top title/header inside X. Zero manifest or resource edits.
 */
package app.morphe.extension.newx.settings;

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
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import app.morphe.extension.newx.ProductivityFilter;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@SuppressWarnings("unused")
public final class FlyboyXEntry {
    static final String EXTRA_OPEN_SETTINGS = "app.morphe.extension.newx.FLYBOY_SETTINGS";
    private static final String SHORTCUT_ID = "flyboy_x_settings";
    private static final String TAG = "morphe: FlyboyXEntry";
    private static final String VERSION = "2.32.0";
    private static final int ACCENT = 0xFF1D9BF0;
    private static final long SHOW_DELAY_MS = 600;
    private static final long SCAN_DELAY_MS = 400;
    private static final float TITLE_AREA = 0.14f;
    private static final float TITLE_MIN_SP = 20f;
    private static final String HINT_SHOWN = "settings_hint_shown";

    private static final AtomicBoolean showing = new AtomicBoolean();
    private static final Set<View> marked = Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile String launcherClassName = "";

    private FlyboyXEntry() {
    }

    /** Patch-time hook at Application.onCreate() start. */
    public static void onApplicationCreate(Context context) {
        try {
            FlyboyXSettings.init(context);
            String pkg = context.getPackageName();
            if (pkg.equals(Application.getProcessName())) {
                Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
                new Thread(() -> publishShortcut(app), "flyboy-x-shortcut").start();
            }
        } catch (Throwable failure) {
            Log.w(TAG, "application start failed", failure);
        }
    }

    /** Patch-time stub returning the manifest launcher Activity class name. */
    public static String launcherActivityClass() {
        return launcherClassName;
    }

    /** Patch-time hook at launcher Activity.onCreate(). */
    public static void onActivityCreate(Activity activity) {
        if (activity != null) launcherClassName = activity.getClass().getName();
        noteIntent(activity, activity == null ? null : activity.getIntent());
        watchTitles(activity);
    }

    /** Patch-time hook at launcher Activity.onNewIntent(). */
    public static void onNewIntent(Activity activity, Intent intent) {
        noteIntent(activity, intent);
    }

    private static void noteIntent(Activity activity, Intent intent) {
        try {
            if (activity == null || intent == null || !intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) return;
            intent.removeExtra(EXTRA_OPEN_SETTINGS);
            new Handler(Looper.getMainLooper()).postDelayed(() -> show(activity), SHOW_DELAY_MS);
        } catch (Throwable failure) {
            Log.w(TAG, "could not note settings request", failure);
        }
    }

    private static void watchTitles(Activity activity) {
        try {
            if (activity == null) return;
            View decor = activity.getWindow().getDecorView();
            Handler handler = new Handler(Looper.getMainLooper());
            AtomicBoolean queued = new AtomicBoolean();
            decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (!queued.compareAndSet(false, true)) return;
                handler.postDelayed(() -> {
                    queued.set(false);
                    try {
                        if (!activity.isFinishing() && !activity.isDestroyed()) markTitles(activity, decor);
                    } catch (Throwable failure) {
                        Log.w(TAG, "title scan failed", failure);
                    }
                }, SCAN_DELAY_MS);
            });
        } catch (Throwable failure) {
            Log.w(TAG, "could not watch titles", failure);
        }
    }

    private static void markTitles(Activity activity, View root) {
        int height = root.getHeight();
        if (height <= 0) return;
        float minPixels = TITLE_MIN_SP * activity.getResources().getDisplayMetrics().scaledDensity;
        int[] at = new int[2];
        if (markTitlesIn(activity, root, height * TITLE_AREA, minPixels, at)) hintOnce(activity);
    }

    private static boolean markTitlesIn(Activity activity, View view, float limit, float minPixels, int[] at) {
        if (view.getVisibility() != View.VISIBLE) return false;
        boolean newlyMarked = false;
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            if (text.getTextSize() >= minPixels && text.getText() != null && text.getText().length() > 0
                    && !marked.contains(view)) {
                view.getLocationInWindow(at);
                if (at[1] >= 0 && at[1] < limit) {
                    view.setOnLongClickListener(v -> {
                        show(activity);
                        return true;
                    });
                    marked.add(view);
                    newlyMarked = true;
                }
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                newlyMarked |= markTitlesIn(activity, group.getChildAt(i), limit, minPixels, at);
            }
        }
        return newlyMarked;
    }

    private static void hintOnce(Activity activity) {
        try {
            if (FlyboyXSettings.get(HINT_SHOWN, false)) return;
            FlyboyXSettings.set(HINT_SHOWN, true);
            Toast.makeText(activity, "Long-press X's top header (or icon shortcut) for Flyboy X settings",
                    Toast.LENGTH_LONG).show();
        } catch (Throwable failure) {
            Log.w(TAG, "hint failed", failure);
        }
    }

    private static void publishShortcut(Context app) {
        try {
            ShortcutManager manager = app.getSystemService(ShortcutManager.class);
            if (manager == null) return;
            String target = launcherActivityClass();
            Intent open;
            if (target != null && !target.isEmpty()) {
                open = new Intent(Intent.ACTION_VIEW)
                        .setComponent(new ComponentName(app.getPackageName(), target));
            } else {
                open = app.getPackageManager().getLaunchIntentForPackage(app.getPackageName());
            }
            if (open == null) return;
            open.putExtra(EXTRA_OPEN_SETTINGS, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ShortcutInfo info = new ShortcutInfo.Builder(app, SHORTCUT_ID)
                    .setShortLabel("X settings")
                    .setLongLabel("Flyboy X settings")
                    .setIcon(Icon.createWithResource(app, app.getApplicationInfo().icon))
                    .setIntent(open)
                    .setRank(0)
                    .build();
            manager.pushDynamicShortcut(info);
        } catch (Throwable failure) {
            Log.w(TAG, "could not publish shortcut", failure);
        }
    }

    private static void show(Activity activity) {
        try {
            if (activity.isFinishing() || activity.isDestroyed() || !showing.compareAndSet(false, true)) return;
            float density = activity.getResources().getDisplayMetrics().density;
            int pad = (int) (20 * density);

            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(pad, (int) (4 * density), pad, (int) (8 * density));

            boolean anyRow = false;

            // Grok & Navigation
            boolean hasNavTabs = ProductivityFilter.installedNavTabs();
            boolean hasGrokDrawer = ProductivityFilter.installedGrokDrawer();
            if (hasNavTabs || hasGrokDrawer) {
                column.addView(section(activity, "Grok & Navigation"));
                if (hasNavTabs) {
                    column.addView(row(activity, "Hide Grok tab",
                            "Off by default so your Grok bot stays easy to reach. Restart X to apply.",
                            FlyboyXSettings.HIDE_GROK_TAB, false));
                    column.addView(row(activity, "Hide Spaces tab",
                            "Removes the Spaces tab from the navigation bar. Restart X to apply.",
                            FlyboyXSettings.HIDE_SPACES_TAB, true));
                    column.addView(row(activity, "Hide Communities tab",
                            "Removes the Communities tab from the navigation bar. Restart X to apply.",
                            FlyboyXSettings.HIDE_COMMUNITIES_TAB, true));
                }
                if (hasGrokDrawer) {
                    column.addView(row(activity, "Hide Grok button in drawer",
                            "Off by default so Grok stays accessible in the slide-out drawer.",
                            FlyboyXSettings.HIDE_GROK_DRAWER, false));
                }
                anyRow = true;
            }

            // Timeline & Feed
            boolean hasForYou = ProductivityFilter.installedForYou();
            boolean hasSlop = ProductivityFilter.hideSlopEnabled();
            boolean hasKeywords = ProductivityFilter.hideKeywordsEnabled();
            boolean hasPill = ProductivityFilter.installedNewPostsPill();
            boolean hasSpacesBar = ProductivityFilter.installedSpacesBar();
            if (hasForYou || hasSlop || hasKeywords || hasPill || hasSpacesBar) {
                column.addView(section(activity, "Timeline & Feed"));
                if (hasForYou) {
                    column.addView(row(activity, "Hide For You tab",
                            "Keeps Home focused on Following. Restart X to apply.",
                            FlyboyXSettings.HIDE_FOR_YOU_TAB, true));
                }
                if (hasSlop) {
                    column.addView(row(activity, "Hide promoted posts / ads",
                            "Drops promoted tweets and RTB image ads from timelines.",
                            FlyboyXSettings.HIDE_ADS, true));
                    column.addView(row(activity, "Hide Who to follow",
                            "Removes Who to follow / subscribe suggestion modules.",
                            FlyboyXSettings.HIDE_WHO_TO_FOLLOW, true));
                    column.addView(row(activity, "Hide Discover more",
                            "Removes Discover more carousels below threads.",
                            FlyboyXSettings.HIDE_DISCOVER_MORE, true));
                    column.addView(row(activity, "Hide Videos for you",
                            "Removes vertical video carousels from timelines.",
                            FlyboyXSettings.HIDE_VIDEOS_FOR_YOU, true));
                    column.addView(row(activity, "Hide AI-disclosed posts",
                            "Drops posts flagged with X's AI-generated disclosure.",
                            FlyboyXSettings.HIDE_AI_DISCLOSED, true));
                }
                if (hasPill) {
                    column.addView(row(activity, "Hide new posts pill",
                            "Removes the floating \"new posts\" pill while scrolling.",
                            FlyboyXSettings.HIDE_NEW_POSTS_PILL, true));
                }
                if (hasSpacesBar) {
                    column.addView(row(activity, "Hide Spaces bar",
                            "Clears the live Spaces bar at the top of timelines.",
                            FlyboyXSettings.HIDE_SPACES_BAR, true));
                }
                if (hasKeywords) {
                    boolean defaultKwOn = !ProductivityFilter.blockedKeywordsCsv().trim().isEmpty();
                    column.addView(row(activity, "Filter posts by keyword",
                            "Hides timeline posts matching the words/phrases below.",
                            FlyboyXSettings.HIDE_KEYWORDS, defaultKwOn));
                    column.addView(keywordBox(activity));
                }
                anyRow = true;
            }

            // Links & Clutter
            boolean hasCanonical = ProductivityFilter.installedCanonicalUrls();
            boolean hasShareStrip = ProductivityFilter.installedShareTracking();
            boolean hasPremium = ProductivityFilter.installedPremiumUpsell();
            boolean hasVideoScroll = ProductivityFilter.installedVideoScroll();
            if (hasCanonical || hasShareStrip || hasPremium || hasVideoScroll) {
                column.addView(section(activity, "Links & Clutter"));
                if (hasCanonical) {
                    column.addView(row(activity, "Open canonical URLs",
                            "Opens expanded destination URLs directly instead of t.co links.",
                            FlyboyXSettings.CANONICAL_URLS, true));
                }
                if (hasShareStrip) {
                    column.addView(row(activity, "Remove share tracking",
                            "Strips s= and a= tracking parameters from shared links.",
                            FlyboyXSettings.STRIP_SHARE_TRACKING, true));
                }
                if (hasPremium) {
                    column.addView(row(activity, "Hide Premium upsell",
                            "Removes the Premium upsell chip from the home top bar.",
                            FlyboyXSettings.HIDE_PREMIUM_UPSELL, true));
                }
                if (hasVideoScroll) {
                    column.addView(row(activity, "Disable video vertical scrolling",
                            "Stops vertical swipe-to-next inside the video player.",
                            FlyboyXSettings.DISABLE_VIDEO_SCROLL, true));
                }
                anyRow = true;
            }

            if (!anyRow) {
                TextView empty = new TextView(activity);
                empty.setText("No Flyboy X toggles were patched into this APK yet.");
                empty.setTextSize(14f);
                empty.setPadding(0, (int) (12 * density), 0, (int) (12 * density));
                column.addView(empty);
            }

            TextView footer = new TextView(activity);
            footer.setText("Flyboy X Settings · v" + VERSION + "\nTab, drawer, and For You changes apply after restarting X.");
            footer.setTextSize(11f);
            footer.setAlpha(0.65f);
            footer.setPadding(0, (int) (14 * density), 0, (int) (4 * density));
            column.addView(footer);

            ScrollView scroll = new ScrollView(activity);
            scroll.addView(column);

            AlertDialog dialog = new AlertDialog.Builder(activity)
                    .setTitle("Flyboy X Settings")
                    .setView(scroll)
                    .setPositiveButton("Done", null)
                    .setNeutralButton("Restart X", (d, w) -> restartApp(activity))
                    .create();
            dialog.setOnDismissListener(d -> showing.set(false));
            dialog.show();
        } catch (Throwable failure) {
            showing.set(false);
            Log.w(TAG, "could not show dialog", failure);
        }
    }

    private static void restartApp(Activity activity) {
        try {
            Intent launch = activity.getPackageManager().getLaunchIntentForPackage(activity.getPackageName());
            if (launch == null) return;
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity.startActivity(launch);
            activity.finishAffinity();
            Runtime.getRuntime().exit(0);
        } catch (Throwable failure) {
            Log.w(TAG, "restart failed", failure);
        }
    }

    private static View section(Context context, String label) {
        float d = context.getResources().getDisplayMetrics().density;
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextColor(ACCENT);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setTextSize(13f);
        view.setPadding(0, (int) (14 * d), 0, (int) (4 * d));
        return view;
    }

    private static View row(Context context, String title, String summary, String key, boolean fallback) {
        float d = context.getResources().getDisplayMetrics().density;
        LinearLayout line = new LinearLayout(context);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, (int) (8 * d), 0, (int) (8 * d));

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginEnd((int) (12 * d));
        text.setLayoutParams(textLp);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(15f);
        text.addView(titleView);

        TextView summaryView = new TextView(context);
        summaryView.setText(summary);
        summaryView.setTextSize(12f);
        summaryView.setAlpha(0.75f);
        text.addView(summaryView);

        Switch toggle = new Switch(context);
        toggle.setChecked(FlyboyXSettings.get(key, fallback));
        toggle.setOnCheckedChangeListener((btn, checked) -> FlyboyXSettings.set(key, checked));

        line.setOnClickListener(v -> toggle.setChecked(!toggle.isChecked()));
        line.addView(text);
        line.addView(toggle);
        return line;
    }

    private static View keywordBox(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        EditText edit = new EditText(context);
        edit.setHint("Comma-separated words/phrases (e.g. crypto, spoiler)");
        edit.setTextSize(13f);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        edit.setMaxLines(3);
        String initial = FlyboyXSettings.getString(
                FlyboyXSettings.BLOCKED_KEYWORDS,
                ProductivityFilter.blockedKeywordsCsv()
        );
        edit.setText(initial);
        edit.setPadding((int) (8 * d), (int) (6 * d), (int) (8 * d), (int) (8 * d));
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                FlyboyXSettings.setString(FlyboyXSettings.BLOCKED_KEYWORDS, s == null ? "" : s.toString());
                ProductivityFilter.invalidateKeywordsCache();
            }
        });
        return edit;
    }
}

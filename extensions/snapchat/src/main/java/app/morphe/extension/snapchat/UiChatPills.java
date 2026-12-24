/*
 * Flyboy Patches - client-side UI cleanup for Snapchat's Chat shortcut pills.
 * Zero impact on other users' privacy or ephemeral message rules.
 */
package app.morphe.extension.snapchat;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Hides distraction pills ("My AI", "Games") inside the Chat shortcut bar at the top of the
 * screen. Strictly scoped to horizontal chip containers in the top 25% of the window so it never
 * touches friend chat rows or message text.
 */
@SuppressWarnings("unused")
public final class UiChatPills {
    private static final String TAG = "FlyboySnap";
    private static final String MAIN_ACTIVITY_NAME = "com.snap.mushroom.MainActivity";
    private static final float MAX_TOP_FRACTION = 0.25f;
    private static final long SCAN_DELAY_MS = 350;
    private static final Set<String> HIDDEN_LABELS =
            new HashSet<>(Arrays.asList("My AI", "Games"));

    private UiChatPills() {}

    /** Hook attached to the declaring onCreate(Bundle) on MainActivity's class chain. */
    public static void watch(Activity activity) {
        if (activity == null || !MAIN_ACTIVITY_NAME.equals(activity.getClass().getName())) return;
        Handler handler = new Handler(Looper.getMainLooper());
        // Defer until after onCreate finishes so getDecorView() never runs before theme/features.
        handler.post(() -> {
            try {
                if (activity.isFinishing() || activity.isDestroyed() || activity.getWindow() == null) {
                    return;
                }
                View decor = activity.getWindow().getDecorView();
                AtomicBoolean queued = new AtomicBoolean();
                Runnable runScan = () -> {
                    queued.set(false);
                    try {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            scan(decor);
                        }
                    } catch (Throwable failure) {
                        Log.w(TAG, "pill scan failed", failure);
                    }
                };
                decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                    if (!queued.compareAndSet(false, true)) return;
                    handler.postDelayed(runScan, SCAN_DELAY_MS);
                });
                handler.postDelayed(runScan, SCAN_DELAY_MS);
            } catch (Throwable failure) {
                Log.w(TAG, "could not attach pill watcher", failure);
            }
        });
    }

    private static void scan(View root) {
        int height = root.getHeight();
        if (height <= 0) return;
        float limitY = height * MAX_TOP_FRACTION;
        int[] at = new int[2];
        walk(root, limitY, at, false);
    }

    private static void walk(View view, float limitY, int[] at, boolean inChipBar) {
        if (view == null || view.getVisibility() == View.GONE) return;
        boolean chipContext = inChipBar || isHorizontalChipBar(view);

        if (chipContext) {
            String label = extractExactLabel(view);
            if (label != null && HIDDEN_LABELS.contains(label)) {
                view.getLocationInWindow(at);
                if (at[1] >= 0 && at[1] < limitY) {
                    View target = climbChipContainer(view);
                    target.setVisibility(View.GONE);
                    ViewGroup.LayoutParams lp = target.getLayoutParams();
                    if (lp != null && (lp.width != 0 || lp.height != 0)) {
                        lp.width = 0;
                        lp.height = 0;
                        target.setLayoutParams(lp);
                    }
                    return;
                }
            }
        }

        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                walk(group.getChildAt(i), limitY, at, chipContext);
            }
        }
    }

    private static String extractExactLabel(View view) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                String trimmed = text.toString().trim();
                if (!trimmed.isEmpty()) return trimmed;
            }
        }
        CharSequence cd = view.getContentDescription();
        return cd == null ? null : cd.toString().trim();
    }

    /** If a TextView sits inside a single-pill wrapper inside the chip row, hide the wrapper. */
    private static boolean isHorizontalChipBar(View view) {
        if (view instanceof HorizontalScrollView) return true;
        String name = view.getClass().getName();
        return name.contains("RecyclerView")
                && !view.canScrollVertically(1)
                && !view.canScrollVertically(-1)
                && (view.canScrollHorizontally(1) || view.canScrollHorizontally(-1));
    }

    private static View climbChipContainer(View view) {
        View current = view;
        while (current.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) current.getParent();
            if (isHorizontalChipBar(parent)) break;
            if (parent.getChildCount() > 3) break;
            // Only climb while the wrapper looks like a compact chip (<= 3 children).
            current = parent;
        }
        return current;
    }
}

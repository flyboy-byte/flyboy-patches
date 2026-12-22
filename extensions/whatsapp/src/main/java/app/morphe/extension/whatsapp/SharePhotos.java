/* Flyboy Patches, 2026. SPDX-License-Identifier: GPL-3.0-only */
package app.morphe.extension.whatsapp;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicBoolean;

/** Uses WhatsApp's eligibility predicate and MediaProvider; no direct file sharing. */
public final class SharePhotos {
    private static final String TAG = "FlyboySharePhotos";
    private static final AtomicBoolean busy = new AtomicBoolean();

    /** Implemented on the app's ordinary share action by the bytecode patch. */
    public interface Bridge {
        boolean flyboyCanSharePhoto(Object message);
        Uri flyboyPhotoUri(Object message);
    }

    private SharePhotos() {}

    public static boolean canShare(Bridge bridge, Collection<?> selection) {
        if (bridge == null || selection == null || selection.size() < 2) return false;
        try {
            for (Object message : selection) {
                if (message == null || !bridge.flyboyCanSharePhoto(message)) return false;
            }
            return true;
        } catch (RuntimeException exception) {
            // A failed app predicate must not turn a restricted selection into a shareable one.
            return false;
        }
    }

    /** Called on the UI thread. Copy the selection before the app clears its selection mode. */
    public static void share(Activity activity, Collection<?> selection, Bridge bridge) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (bridge == null || selection == null) {
            Toast.makeText(activity, "This selection can't be shared as photos.", Toast.LENGTH_LONG).show();
            return;
        }
        ArrayList<?> snapshot = new ArrayList<>(selection);
        if (!canShare(bridge, snapshot)) {
            Toast.makeText(activity, "This selection can't be shared as photos.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!busy.compareAndSet(false, true)) return;
        WeakReference<Activity> owner = new WeakReference<>(activity);
        Handler main = new Handler(Looper.getMainLooper());
        try {
            new Thread(() -> {
                Intent prepared = null;
                try {
                    prepared = prepare(bridge, snapshot);
                } catch (Exception exception) {
                    Log.w(TAG, "Unable to prepare every selected photo", exception);
                }
                Intent target = prepared;
                if (!main.post(() -> {
                    try {
                        Activity current = owner.get();
                        if (current == null || current.isFinishing() || current.isDestroyed()) return;
                        if (target == null) {
                            showFailure(current);
                            return;
                        }
                        try {
                            current.startActivity(Intent.createChooser(target, null)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                        } catch (RuntimeException exception) {
                            Log.w(TAG, "Unable to open the share sheet", exception);
                            showFailure(current);
                        }
                    } finally {
                        busy.set(false);
                    }
                })) {
                    busy.set(false);
                }
            }, "flyboy-share-photos").start();
        } catch (RuntimeException exception) {
            busy.set(false);
            Log.w(TAG, "Unable to start photo sharing", exception);
            showFailure(activity);
        }
    }

    static Intent prepare(Bridge bridge, Collection<?> snapshot) {
        if (!canShare(bridge, snapshot)) throw new IllegalArgumentException("Ineligible selection");
        ArrayList<Uri> streams = new ArrayList<>(snapshot.size());
        for (Object message : snapshot) {
            Uri uri = bridge.flyboyPhotoUri(message);
            if (uri == null || !"content".equals(uri.getScheme())) {
                // Do not silently omit an item or expose a file:// URI.
                throw new IllegalStateException("A selected photo is unavailable");
            }
            streams.add(uri);
        }
        ClipData clip = new ClipData("Photos", new String[]{"image/*"},
                new ClipData.Item(streams.get(0)));
        for (int i = 1; i < streams.size(); i++) clip.addItem(new ClipData.Item(streams.get(i)));
        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
        intent.setType("image/*");
        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, streams);
        intent.setClipData(clip);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }

    private static void showFailure(Activity activity) {
        Toast.makeText(activity, "Couldn't share all selected photos. Make sure they're downloaded.",
                Toast.LENGTH_LONG).show();
    }
}

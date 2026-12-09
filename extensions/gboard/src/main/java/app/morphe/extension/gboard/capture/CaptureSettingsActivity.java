package app.morphe.extension.gboard.capture;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * Typing capture settings, shown as its own icon next to the patched keyboard's launcher icon.
 * Plain framework views only, so it needs no AndroidX or resource files.
 */
public class CaptureSettingsActivity extends Activity {
    private TextView stats;
    private TextView diag;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Typing capture");
        final int pad = dp(16);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        // Android 15+ draws apps edge to edge; the manifest uses a no-action-bar theme, so this is the title.
        TextView title = new TextView(this);
        title.setText("Typing capture");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, 0, 0, pad);
        root.addView(title);

        TextView intro = new TextView(this);
        intro.setText("Logs typing statistics on this phone only: word lengths, whether autocorrect kept "
                + "or changed a word and by how many letters, key and delete timing in ranges, and the "
                + "app (name and category). No letters or keys are stored, and numbers are never logged "
                + "as words. It skips password, email, URL, number, name, address and incognito fields. "
                + "Logs are kept 14 days and are left out of Android backups.");
        root.addView(intro);

        stats = new TextView(this);
        stats.setTypeface(Typeface.MONOSPACE);
        stats.setPadding(0, pad, 0, pad);
        root.addView(stats);

        final Switch paused = new Switch(this);
        paused.setText("Pause capture");
        paused.setChecked(CapturePrefs.paused(this));
        paused.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                CapturePrefs.setPaused(CaptureSettingsActivity.this, checked);
            }
        });
        root.addView(paused);

        Switch auto = new Switch(this);
        auto.setText("Also export automatically once an hour");
        auto.setChecked(CapturePrefs.autoExport(this));
        auto.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                CapturePrefs.setAutoExport(CaptureSettingsActivity.this, checked);
            }
        });
        root.addView(auto);

        Switch taps = new Switch(this);
        taps.setText("Record taps (may break the clipboard panel)");
        taps.setChecked(CapturePrefs.recordTaps(this));
        taps.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                CapturePrefs.setRecordTaps(CaptureSettingsActivity.this, checked);
            }
        });
        root.addView(taps);

        Switch samples = new Switch(this);
        samples.setText("Word samples: save the typed and corrected word when autocorrect fixes or you "
                + "undo a fix, common dictionary words only, kept 7 days");
        samples.setChecked(CapturePrefs.wordSamples(this));
        samples.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                CapturePrefs.setWordSamples(CaptureSettingsActivity.this, checked);
                // Turning it off deletes the samples already saved.
                if (!checked) TypingCapture.wipeWords(logDir());
                refresh();
            }
        });
        root.addView(samples);

        Button export = new Button(this);
        export.setText("Export to Downloads now");
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { exportNow(); }
        });
        root.addView(export);

        Button wipe = new Button(this);
        wipe.setText("Delete all captured data");
        wipe.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { confirmWipe(); }
        });
        root.addView(wipe);

        TextView diagTitle = new TextView(this);
        diagTitle.setText("Diagnostics");
        diagTitle.setTypeface(Typeface.DEFAULT_BOLD);
        diagTitle.setPadding(0, pad, 0, 0);
        root.addView(diagTitle);

        diag = new TextView(this);
        diag.setTypeface(Typeface.MONOSPACE);
        diag.setTextSize(12);
        root.addView(diag);

        Button test = new Button(this);
        test.setText("Write a test line (checks storage)");
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CaptureLog l = TypingCapture.mainLog(logDir());
                long before = l.linesWritten;
                l.event(System.currentTimeMillis(), "test");
                refresh();
                Toast.makeText(CaptureSettingsActivity.this,
                        l.linesWritten == before + 1 ? "Test line written and read back" : "Write failed: " + l.lastError,
                        Toast.LENGTH_LONG).show();
            }
        });
        root.addView(test);

        Button reload = new Button(this);
        reload.setText("Refresh");
        reload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { refresh(); }
        });
        root.addView(reload);

        TextView where = new TextView(this);
        where.setText("Exports go to Downloads/gboard-capture/ as gboard-capture-YYYYMMDD.txt "
                + "(and gboard-words-YYYYMMDD.txt with word samples on). Delete them from Downloads "
                + "once you have copied them off the phone.");
        where.setPadding(0, pad, 0, 0);
        root.addView(where);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        // Keep content clear of the status bar and navigation bar.
        scroll.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            @SuppressWarnings("deprecation")
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
                return insets;
            }
        });
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private File logDir() {
        return TypingCapture.logDir(this);
    }

    private void refresh() {
        stats.setText(CaptureStats.summarize(logDir()));
        diag.setText(CaptureDiag.read(new File(getFilesDir(), "capture-diag.txt")));
    }

    private void exportNow() {
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg;
                try {
                    int n = CaptureExport.exportNow(CaptureSettingsActivity.this, logDir());
                    msg = n == 0 ? "Nothing to export yet."
                            : "Exported " + n + " file(s) to Downloads/gboard-capture/";
                } catch (Throwable t) {
                    msg = "Export failed: " + t.getClass().getSimpleName();
                }
                final String shown = msg;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(CaptureSettingsActivity.this, shown, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "capture-export-now").start();
    }

    private void confirmWipe() {
        new AlertDialog.Builder(this)
                .setTitle("Delete all captured data?")
                .setMessage("This deletes the logs on this phone and the exported copies in Downloads/gboard-capture/.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        TypingCapture.wipe(CaptureSettingsActivity.this, logDir());
                        refresh();
                        Toast.makeText(CaptureSettingsActivity.this, "Deleted", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}

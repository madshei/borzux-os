// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Isolated, offline developer probe. No automatic test or data access. */
public final class ProbeActivity extends Activity {
    private static final java.util.concurrent.atomic.AtomicBoolean RUNNING =
        new java.util.concurrent.atomic.AtomicBoolean(false);
    private static volatile String lastReport = "";
    private Button start, copy;
    private TextView output;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = (int)(16 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, p);
        TextView heading = new TextView(this);
        heading.setText("Borzux H3 — ARM64 Device Probe");
        heading.setTextSize(21);
        layout.addView(heading);
        TextView note = new TextView(this);
        note.setText("Developer test only. Offline, diskless Linux; no Borzux user data. "
            + "Keep this screen open while the test runs. No automatic start.");
        layout.addView(note);
        start = new Button(this);
        start.setText("Run ARM64 Native & QEMU Test");
        layout.addView(start);
        copy = new Button(this);
        copy.setText("Copy report");
        layout.addView(copy);
        output = new TextView(this);
        output.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(output);
        layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(layout);
        refresh();
        start.setOnClickListener(v -> runProbe());
        copy.setOnClickListener(v -> {
            String report = lastReport;
            if (!report.isEmpty()) {
                ClipboardManager cm = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Borzux H3 report", report));
            }
        });
    }
    private void refresh() {
        boolean busy = RUNNING.get();
        start.setEnabled(!busy);
        copy.setEnabled(!busy && !lastReport.isEmpty());
        output.setText(busy ? "Test running…" : lastReport.isEmpty() ? "Ready." : lastReport);
        if (busy) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void runProbe() {
        if (!RUNNING.compareAndSet(false, true)) return;
        lastReport = "";
        refresh();
        Context app = getApplicationContext();
        new Thread(() -> {
            try { lastReport = ProbeRunner.run(app, true, true).report(); }
            finally {
                RUNNING.set(false);
                runOnUiThread(() -> { if (!isDestroyed()) refresh(); });
            }
        }, "BorzuxArm64Probe").start();
    }
    @Override protected void onResume() { super.onResume(); if (output != null) refresh(); }
}

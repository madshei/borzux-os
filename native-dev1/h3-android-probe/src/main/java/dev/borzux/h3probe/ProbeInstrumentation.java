// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

/** CI entry point. Uses exactly the same core probe as the phone activity. */
public final class ProbeInstrumentation extends Instrumentation {
    private boolean qemuBoot;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        qemuBoot = args != null && "true".equals(args.getString("qemu_boot"));
        start();
    }
    @Override public void onStart() {
        ProbeRunner.Result result = ProbeRunner.run(getTargetContext(), qemuBoot, false);
        finish(result.passed ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result.values);
    }
}

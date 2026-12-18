// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.engine;

/** Shared Android engine admission/ownership boundary. No fallback or storage policy. */
public final class AndroidEngineGate {
    public enum Mode { PRODUCTION_WASM_ONLY, OFFLINE_DEVELOPMENT }
    private final Mode mode;
    private Lease owner;
    private boolean quarantined;
    public AndroidEngineGate(Mode mode) { this.mode = java.util.Objects.requireNonNull(mode); }
    public synchronized Lease acquire(String engine, boolean development, boolean online) {
        if (mode == Mode.PRODUCTION_WASM_ONLY) {
            if (development || !"v8-wasm".equals(engine))
                throw new IllegalArgumentException("Only production WASM is admitted");
        } else if (!development || online ||
                !("native-smoke".equals(engine) || "qemu-linux-smoke".equals(engine))) {
            throw new IllegalArgumentException("Explicit offline development fixture required");
        }
        if (owner != null || quarantined)
            throw new IllegalStateException("Engine session already active or quarantined");
        return owner = new Lease(engine);
    }
    public synchronized boolean safeToReuse() { return owner == null && !quarantined; }
    public final class Lease {
        private final String engine;
        private Lease(String engine) { this.engine = engine; }
        public String engine() { return engine; }
        // Only the owning adapter may call this after its termination observation.
        public void confirmEnded() {
            synchronized (AndroidEngineGate.this) {
                if (owner != this || quarantined) throw new IllegalStateException("Invalid lease release");
                owner = null;
            }
        }
        public void quarantine() {
            synchronized (AndroidEngineGate.this) {
                if (owner != this) throw new IllegalStateException("Invalid lease quarantine");
                quarantined = true;
            }
        }
    }
}

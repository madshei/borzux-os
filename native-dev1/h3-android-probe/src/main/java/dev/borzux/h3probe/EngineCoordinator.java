// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** API v1 Android development adapter boundary. No disk or arbitrary command input. */
final class EngineCoordinator {
    static final int API_VERSION = 1;
    interface Adapter {
        String id();
        boolean available();
        Session start() throws Exception;
    }
    interface Session {
        String engine();
        String await() throws Exception;
        boolean ended();
        void stop();
    }
    private final Map<String, Adapter> adapters = new LinkedHashMap<>();
    private boolean starting, quarantined;
    private Session owner;
    synchronized void register(Adapter adapter) {
        if (starting || owner != null || quarantined) throw new IllegalStateException("Registry already active");
        if (!List.of("native-smoke", "qemu-linux-smoke").contains(adapter.id())
                || adapters.putIfAbsent(adapter.id(), adapter) != null)
            throw new IllegalArgumentException("Invalid or duplicate development engine");
    }
    synchronized Map<String, Boolean> list() {
        Map<String, Boolean> result = new LinkedHashMap<>();
        for (Adapter a : adapters.values()) {
            try { result.put(a.id(), a.available()); }
            catch (RuntimeException | LinkageError error) { result.put(a.id(), false); }
        }
        return result;
    }
    synchronized boolean safeToReuse() { return !starting && !quarantined && (owner == null || owner.ended()); }
    synchronized Session start(String id, boolean development, boolean online) throws Exception {
        if (!development || online) throw new IllegalArgumentException("Explicit offline development fixture required");
        Adapter adapter = adapters.get(id);
        if (adapter == null) throw new IllegalArgumentException("Unknown engine");
        if (quarantined || starting || (owner != null && !owner.ended()))
            throw new IllegalStateException("Engine session already active or quarantined");
        if (!adapter.available()) throw new IllegalStateException("Unavailable engine");
        starting = true;
        try {
            Session session = adapter.start();
            if (session == null || !id.equals(session.engine())) throw new IllegalStateException("Invalid session");
            owner = session;
            return session;
        } catch (Exception | Error failure) {
            // A failed launch could leave an uncertain process. Never admit a replacement.
            quarantined = true;
            throw failure;
        } finally { starting = false; }
    }
}

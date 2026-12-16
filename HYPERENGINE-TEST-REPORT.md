# Headless integration failure — 2026-12-16

CI run 49738541094 (commit 48e7ef7c9141cbd9658ac3e79af0147f182a5d68): Engine API 3/3 passed; offline/online boot, 1/2/4 CPUs, 4/8/16 GiB disks, secondary shell, signed APT and clean shutdown passed. Fresh-disk launcher Nano installation returned {} at check.mjs:275. Root cause not proven; host-side APT success is a separate test. No test may infer success from the package database alone.

Changes: explicitly construct transaction replies, reject missing terminal status, exercise successful and failed replies in unit tests, and record transaction history and package state on real guest failure. Also require matching persisted Completed history on success. No signature checks or core integration gates weakened. No graphics branch changes.

Tests for this revision: CI pending. If failure persists, inspect the new evidence before changing execution or retry policy.

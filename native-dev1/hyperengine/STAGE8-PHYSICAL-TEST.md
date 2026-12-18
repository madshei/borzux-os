# H3 physical thermal and battery check

This check is for an ordinary ARM64 Android phone and the isolated H3 debug probe. It does not change the production app or guest settings.

## Run on a phone

1. Build/install the debug APK from the H3 branch using the project's existing probe build instructions.
2. Keep the phone in normal room conditions and its usual power state. Do not deliberately heat, cool, or discharge it.
3. Open **H3 Physical Probe** and tap **Run ARM64 Native & QEMU Test** once.
4. Copy the report shown by the app. Preserve the `environment_start_*`, `environment_end_*`, `environment_battery_capacity_delta_pct`, `qemu_*`, and `device_thermal_battery` fields.
5. Before sharing, remove device identifiers or personal build details if present. The probe does not upload data.

The report captures thermal status, battery capacity/current/charge counter where exposed, battery temperature and voltage, plug state, and elapsed realtime before and after the probe. Android may return `UNAVAILABLE` for any sensor. `device_thermal_battery=PASS` confirms the read-only snapshot path completed; it does not mean that thermal headroom, battery endurance, or sustained performance passed.

## Completion gates

- Emulator CI verifies that telemetry is collected and reported without making unavailable sensors fatal.
- Stage 8.7 and the physical part of 8.10 remain open until a real ARM64 phone report is reviewed. One short run is an observational smoke check; endurance, repeated charging-state runs, and representative sustained-load checks need separate protocol and device-owner agreement.


A physical run cannot be simulated by the API 35 x86_64 emulator. Until an actual ARM64 phone report is reviewed, the handset-specific thermal/battery and H3 qualification gates remain pending even if every GitHub Actions job passes.

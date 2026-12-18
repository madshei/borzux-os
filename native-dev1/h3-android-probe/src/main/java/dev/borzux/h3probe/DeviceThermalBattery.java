// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;

/** Best-effort read-only environment snapshots. Missing sensors are reported, never fatal. */
final class DeviceThermalBattery {
    private DeviceThermalBattery() {}
    static Bundle sample(Context context) {
        Bundle result = new Bundle();
        result.putString("elapsed_realtime_ms", Long.toString(SystemClock.elapsedRealtime()));
        result.putString("thermal_status", thermalStatus(context));
        result.putString("power_save_mode", powerSave(context));
        BatteryManager battery = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        result.putString("battery_capacity_pct", batteryProperty(battery, BatteryManager.BATTERY_PROPERTY_CAPACITY));
        result.putString("battery_charge_counter_uah", batteryProperty(battery, BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER));
        result.putString("battery_current_now_ua", batteryProperty(battery, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW));
        Intent state = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        result.putString("battery_temperature_tenths_c", state == null ? "UNAVAILABLE" : integerExtra(state, BatteryManager.EXTRA_TEMPERATURE));
        result.putString("battery_voltage_mv", state == null ? "UNAVAILABLE" : integerExtra(state, BatteryManager.EXTRA_VOLTAGE));
        result.putString("battery_plugged", state == null ? "UNAVAILABLE" : integerExtra(state, BatteryManager.EXTRA_PLUGGED));
        return result;
    }
    private static String batteryProperty(BatteryManager battery, int property) {
        if (battery == null) return "UNAVAILABLE";
        try { int value = battery.getIntProperty(property); return value == Integer.MIN_VALUE ? "UNAVAILABLE" : Integer.toString(value); }
        catch (RuntimeException unavailable) { return "UNAVAILABLE"; }
    }
    private static String integerExtra(Intent intent, String key) {
        try { return intent.hasExtra(key) ? Integer.toString(intent.getIntExtra(key, Integer.MIN_VALUE)) : "UNAVAILABLE"; }
        catch (RuntimeException unavailable) { return "UNAVAILABLE"; }
    }
    private static String powerSave(Context context) {
        try {
            PowerManager manager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return manager == null ? "UNAVAILABLE" : Boolean.toString(manager.isPowerSaveMode());
        } catch (RuntimeException unavailable) { return "UNAVAILABLE"; }
    }
    private static String thermalStatus(Context context) {
        if (Build.VERSION.SDK_INT < 29) return "UNAVAILABLE";
        try {
            PowerManager manager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (manager == null) return "UNAVAILABLE";
            switch (manager.getCurrentThermalStatus()) {
                case PowerManager.THERMAL_STATUS_NONE: return "NONE";
                case PowerManager.THERMAL_STATUS_LIGHT: return "LIGHT";
                case PowerManager.THERMAL_STATUS_MODERATE: return "MODERATE";
                case PowerManager.THERMAL_STATUS_SEVERE: return "SEVERE";
                case PowerManager.THERMAL_STATUS_CRITICAL: return "CRITICAL";
                case PowerManager.THERMAL_STATUS_EMERGENCY: return "EMERGENCY";
                case PowerManager.THERMAL_STATUS_SHUTDOWN: return "SHUTDOWN";
                default: return "UNKNOWN";
            }
        } catch (RuntimeException unavailable) { return "UNAVAILABLE"; }
    }
    static void copy(Bundle destination, String prefix, Bundle source) {
        for (String key : source.keySet()) destination.putString(prefix + key, source.getString(key));
    }
    static String capacityDelta(Bundle start, Bundle end) {
        try { return Integer.toString(Integer.parseInt(end.getString("battery_capacity_pct")) - Integer.parseInt(start.getString("battery_capacity_pct"))); }
        catch (RuntimeException unavailable) { return "UNAVAILABLE"; }
    }
}

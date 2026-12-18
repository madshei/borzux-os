// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

/**
 * In-process H4.0 capability survey. It never escalates privileges and never
 * treats a shell-only result as proof of app-level VM access.
 */
final class AvfKvmProbe {
    private static final String VM_PERMISSION = "android.permission.MANAGE_VIRTUAL_MACHINE";

    private AvfKvmProbe() {}

    static void append(Context context, android.os.Bundle out) {
        out.putString("h4_capability_api_version", "1");
        out.putString("h4_device_model", safe(Build.MODEL));
        out.putString("h4_device_manufacturer", safe(Build.MANUFACTURER));
        out.putString("h4_android_release", safe(Build.VERSION.RELEASE));
        out.putString("h4_android_sdk", Integer.toString(Build.VERSION.SDK_INT));
        out.putString("h4_primary_abi", Build.SUPPORTED_ABIS.length == 0 ? "" : Build.SUPPORTED_ABIS[0]);
        out.putString("h4_selinux", selinuxState());
        out.putString("h4_kvm_device", kvmDeviceState());
        out.putString("h4_avf_java_api", avfApiState());
        out.putString("h4_avf_permission", permissionState(context));
        out.putString("h4_virtualization_service", serviceState(context));
        out.putString("h4_pvm_hint", pvmHint());
        out.putString("h4_verdict", verdict(out));
    }

    private static String verdict(android.os.Bundle out) {
        String avf = out.getString("h4_avf_java_api", "");
        String permission = out.getString("h4_avf_permission", "");
        String kvm = out.getString("h4_kvm_device", "");
        if ("present".equals(avf) && "granted".equals(permission)) return "avf_app_authorized_candidate";
        if ("open".equals(kvm)) return "kvm_app_accessible_candidate";
        if (kvm.startsWith("denied:")) return "tcg_only_or_avf_permission_required";
        if ("absent".equals(avf) && "absent".equals(kvm)) return "tcg_only";
        return "capability_unknown";
    }

    private static String permissionState(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            if (pm.checkPermission(VM_PERMISSION, context.getPackageName()) != PackageManager.PERMISSION_GRANTED)
                return "denied";
            return context.checkSelfPermission(VM_PERMISSION) == PackageManager.PERMISSION_GRANTED
                ? "granted" : "declared_not_granted";
        } catch (Throwable t) {
            return "unknown:" + t.getClass().getSimpleName();
        }
    }

    private static String avfApiState() {
        for (String name : new String[] {
            "android.system.virtualmachine.VirtualMachineManager",
            "android.system.virtualmachine.VirtualMachineConfig",
            "android.system.virtualmachine.VirtualMachine"
        }) {
            try {
                Class.forName(name, false, AvfKvmProbe.class.getClassLoader());
                return "present";
            } catch (ClassNotFoundException ignored) {
                // Optional API is expected to be absent on ordinary devices.
            } catch (Throwable error) {
                return "error:" + error.getClass().getSimpleName();
            }
        }
        return "absent";
    }

    private static String serviceState(Context context) {
        try {
            Object service = context.getSystemService("android.system.virtualmachine");
            return service == null ? "absent" : "present";
        } catch (Throwable t) {
            return "unknown:" + t.getClass().getSimpleName();
        }
    }

    private static String kvmDeviceState() {
        File device = new File("/dev/kvm");
        if (!device.exists()) return "absent";
        try (FileInputStream ignored = new FileInputStream(device)) {
            return "open";
        } catch (Throwable t) {
            return "denied:" + t.getClass().getSimpleName();
        }
    }

    private static String selinuxState() {
        try {
            Class<?> type = Class.forName("android.os.SELinux");
            Method method = type.getMethod("isSELinuxEnforced");
            return Boolean.TRUE.equals(method.invoke(null)) ? "enforcing" : "permissive";
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String pvmHint() {
        try {
            byte[] data = new byte[16384];
            int n;
            try (FileInputStream in = new FileInputStream("/proc/cpuinfo")) {
                n = in.read(data);
            }
            if (n <= 0) return "unknown";
            String cpuinfo = new String(data, 0, n, StandardCharsets.US_ASCII).toLowerCase(java.util.Locale.ROOT);
            if (cpuinfo.contains("hyp") || cpuinfo.contains("hypervisor")) return "cpu_hypervisor_hint";
            return "no_cpu_hypervisor_hint";
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value.replace((char)10, ' ').replace((char)13, ' ');
    }
}

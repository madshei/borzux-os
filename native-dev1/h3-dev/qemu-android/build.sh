#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Copyright (C) 2026 Madshei
# Experimental upstream source cross-build; no package publication.
set -euo pipefail
bash -n "$0"
here="$(cd "$(dirname "$0")" && pwd)"
root="$(mktemp -d "${RUNNER_TEMP:-/tmp}/borzux-qemu.XXXXXXXX")"
trap 'echo "Cross-build workspace: $root"' EXIT
prefix="$root/prefix"
mkdir -p "$prefix" "$root/src" "$root/build" "$root/downloads"
ndk="${ANDROID_HOME:?}/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
abi="${BX_QEMU_ABI:-arm64-v8a}"
case "$abi" in
    arm64-v8a) triple=aarch64-linux-android; cpu=aarch64 ;;
    x86_64) triple=x86_64-linux-android; cpu=x86_64 ;;
    *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
esac
test -x "$ndk/${triple}29-clang"
export CC="$ndk/${triple}29-clang"
export CXX="$ndk/${triple}29-clang++"
export AR="$ndk/llvm-ar" NM="$ndk/llvm-nm" RANLIB="$ndk/llvm-ranlib" STRIP="$ndk/llvm-strip"
export PKG_CONFIG="$(command -v pkg-config)"
export PKG_CONFIG_LIBDIR="$prefix/lib/pkgconfig:$prefix/share/pkgconfig"
unset PKG_CONFIG_PATH PKG_CONFIG_SYSROOT_DIR
export CFLAGS="-O2 -fPIC -fstack-protector-strong"
export CXXFLAGS="$CFLAGS"
export CPPFLAGS="-I$prefix/include"
export LDFLAGS="-L$prefix/lib -Wl,-z,relro,-z,now,-z,max-page-size=16384"
jobs="$(nproc)"
"$CC" --version
meson --version
while read -r name version url hash; do
    [[ "$name" =~ ^[a-z0-9]+$ && "$hash" =~ ^[a-f0-9]{64}$ && "$url" == https://* ]]
    archive="$root/downloads/$name.tar"
    # X.Org publishes the identical Pixman release archive; never change the pin.
    # Fall back only after a transport failure, never after a digest mismatch.
    if ! curl --proto '=https' --proto-redir '=https' --tlsv1.2 --fail --location --connect-timeout 20 --max-time 180 --retry 1 --output "$archive" "$url"; then
        if [[ "$name" != pixman || "$version" != 0.46.4 ]]; then exit 1; fi
        rm -f "$archive"
        if curl --proto '=https' --proto-redir '=https' --tlsv1.2 --fail --location --connect-timeout 20 --max-time 180 --retry 1 --output "$archive" \
            'https://www.x.org/releases/individual/lib/pixman-0.46.4.tar.gz'; then
            echo "PINNED_SOURCE_MIRROR pixman $version"
        else
            # Verified source-only recovery from the earlier successful
            # paired artifact (expires 2027-01-16). No binaries are reused.
            rm -f "$archive"
            test -n "${GH_TOKEN:-}"
            bundle="$root/downloads/previous-source.zip"
            gh api repos/madshei/borzux-os/actions/artifacts/17167113740/zip > "$bundle"
            python3 "$here/recover-pixman.py" "$bundle" "$archive"
            rm -f "$bundle"
        fi
    fi
    printf '%s  %s\n' "$hash" "$archive" | sha256sum --check --strict
    mkdir "$root/src/$name"
    tar -xf "$archive" -C "$root/src/$name" --strip-components=1 --no-same-owner --no-same-permissions
    printf 'SOURCE_VERIFIED %s %s\n' "$name" "$version"
done < "$here/sources.lock"
unset GH_TOKEN

# Verify and patch the pinned upstream tree before compiling dependencies.
"$CC" -dM -E -x c /dev/null | grep -Fx '#define __ANDROID__ 1'
python3 "$here/patch-bionic.py" "$root/src/qemu"
if [[ -n "${BX_SOURCE_REVIEW_DIR:-}" ]]; then
    review="$BX_SOURCE_REVIEW_DIR"
    mkdir -p "$review/upstream" "$review/provenance"
    cp "$here/sources.lock" "$review/upstream/"
    while read -r name version url hash; do
        cp "$root/downloads/$name.tar" "$review/upstream/$name.tar"
    done < "$here/sources.lock"
    cp "$here/patch-bionic.py" "$review/provenance/"
    "$CC" --version > "$review/provenance/ndk-compiler.txt"
    python3 --version > "$review/provenance/python-version.txt"
    python3 -m pip freeze > "$review/provenance/python-packages.txt"
fi

# No native host library discovery for target dependencies.
cat > "$root/android.cross" <<EOF
[binaries]
c = '$CC'
cpp = '$CXX'
ar = '$AR'
strip = '$STRIP'
pkg-config = '$PKG_CONFIG'
[host_machine]
system = 'android'
cpu_family = '$cpu'
cpu = '$cpu'
endian = 'little'
[properties]
needs_exe_wrapper = true
pkg_config_libdir = ['$prefix/lib/pkgconfig', '$prefix/share/pkgconfig']
[built-in options]
c_args = ['-O2', '-fPIC', '-fstack-protector-strong', '-I$prefix/include']
c_link_args = ['-L$prefix/lib', '-Wl,-z,relro,-z,now,-z,max-page-size=16384']
EOF

build_autoconf() (
    name="$1"; shift
    mkdir "$root/build/$name"
    cd "$root/build/$name"
    "$root/src/$name/configure" --host="$triple" --build="$(gcc -dumpmachine)" \
        --prefix="$prefix" --libdir="$prefix/lib" --disable-shared --enable-static "$@"
    make -j"$jobs"
    make install
)
build_meson() {
    name="$1"; shift
    meson setup "$root/build/$name" "$root/src/$name" --cross-file "$root/android.cross" \
        --prefix "$prefix" --libdir lib --default-library static --wrap-mode nodownload "$@"
    meson compile -C "$root/build/$name" -j "$jobs"
    meson install -C "$root/build/$name"
}
build_autoconf libffi --disable-multi-os-directory
build_autoconf pcre2 --disable-jit
# GLib's own pinned fallback supplies libintl on Bionic, even with NLS disabled.
# Stage verified source locally rather than enabling Meson network downloads.
test ! -e "$root/src/glib/subprojects/proxy-libintl-0.5"
mv "$root/src/proxylibintl" "$root/src/glib/subprojects/proxy-libintl-0.5"
build_meson glib -Dnls=disabled -Dintrospection=disabled -Dlibmount=disabled -Dtests=false
build_meson pixman -Dlibpng=disabled
# libfdt has a small C-only build; avoid unrelated device-tree tools.
make -C "$root/src/dtc" -j"$jobs" NO_PYTHON=1 CC="$CC" AR="$AR" libfdt/libfdt.a
install -m 644 "$root/src/dtc/libfdt/libfdt.a" "$prefix/lib/"
install -m 644 "$root/src/dtc/libfdt/"*.h "$prefix/include/"

# Confirm target archives before invoking the QEMU configuration.
for lib in glib-2.0 gthread-2.0 pixman-1; do
    "$PKG_CONFIG" --static --cflags --libs "$lib"
    case "$("$PKG_CONFIG" --variable=libdir "$lib")" in "$prefix"/*) ;; *) exit 1 ;; esac
done
# Request private dependency flags for our static target libraries, without
# making the final Android executable fully static (Android PIE is required).
real_pkg_config="$PKG_CONFIG"
cat > "$root/pkg-config-static" <<EOF
#!/bin/sh
exec "$real_pkg_config" --static "\$@"
EOF
chmod 755 "$root/pkg-config-static"
export PKG_CONFIG="$root/pkg-config-static"
mkdir "$root/build/qemu"
cd "$root/build/qemu"
"$root/src/qemu/configure" \
    --cross-prefix="$ndk/$triple-" --cc="$CC" --cxx="$CXX" --host-cc=gcc --python="$(command -v python3)" \
    --target-list=aarch64-softmmu --without-default-features --enable-tcg --enable-fdt=system \
    --enable-pixman --disable-user --disable-kvm --disable-plugins --disable-rust \
    --disable-docs --disable-tools --disable-containers --disable-download \
    --prefix="$prefix" --extra-cflags="$CFLAGS $CPPFLAGS" --extra-ldflags="$LDFLAGS"
ninja -d keeprsp -j"$jobs" qemu-system-aarch64
python3 "$here/verify-elf.py" "$ndk/llvm-readelf" qemu-system-aarch64 "$abi"
sha256sum qemu-system-aarch64
if [[ -n "${BX_SOURCE_REVIEW_DIR:-}" ]]; then
    cp config-meson.cross "$review/provenance/qemu-config-meson.cross"
    cp meson-info/intro-buildoptions.json "$review/provenance/qemu-buildoptions.json"
    ninja -t commands qemu-system-aarch64 > "$review/provenance/qemu-build-commands.txt"
    "$ndk/llvm-readelf" -h -lW -dW qemu-system-aarch64 > "$review/provenance/qemu-elf.txt"
    sha256sum qemu-system-aarch64 > "$review/provenance/qemu-sha256.txt"
    # Preserve the actual objects, archives and linker inputs for LGPL relinking.
    python3 "$here/prepare-relink.py" "$root" "$review" "$ndk" "$abi"
fi
if [[ -n "${BX_QEMU_OUT:-}" ]]; then
    mkdir -p "$BX_QEMU_OUT"
    install -m 755 qemu-system-aarch64 "$BX_QEMU_OUT/qemu-system-aarch64"
fi
echo "ANDROID_QEMU_CROSSBUILD_PASS $abi"

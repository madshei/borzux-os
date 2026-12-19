# H2.2 legacy disk rescue (Android 12 / debug previews)

Build 96 and earlier debug-signed APKs may not update to the permanent owner
certificate. Never uninstall or clear their data as a workaround. Android
automatic backup is disabled and guest files live under no_backup. A differently
signed package cannot read them directly.

The read-only export helper uses authorized Android Debug Bridge and run-as,
which works only for debuggable packages if supported by the device. It is not
a bypass for Android sandbox security and needs no root. A phone-only Termux
setup may use Android 11+ wireless debugging on a trusted Wi-Fi network; OEM
restrictions can prevent this. See https://developer.android.com/tools/adb.

1. Cleanly shut down the guest through Power; confirm Clean shutdown. Exit
   Borzux and force stop it in Android Settings. Do not clear storage.
2. In Termux install android-tools and python. Pair and connect to the phone
   through Developer options > Wireless debugging; use the distinct pairing
   and connection ports shown by Android. Do not share pairing codes.
3. Check `adb devices`. The current modular preview package is
   `dev.borzux.lab.preview030`; older debug builds may use
   `dev.borzux.lab`. The export helper auto-detects exactly one supported,
   debuggable package. Stop if detection is ambiguous or run-as fails; do not
   uninstall or clear app data.
4. Save the helper to Termux private storage, and run:
   bash export-legacy-disk.sh SERIAL fedora fedora-build105.ext4.gz
   Replace SERIAL with the exact connected device identifier. Each distro is
   exported separately. The helper validates source size, EXT4 magic, full
   SHA-256, and source stability. It never writes to the original app.
5. Keep the verified gzip archive private and make an encrypted offline backup.
   It can contain passwords, keys and personal guest files. Do not upload it
   to GitHub or chat. Disable wireless debugging after the operation.

This is an export-only rescue utility. Restore into a permanently signed APK
must be separately qualified (including sparse file geometry, matching EROFS
base, no-overwrite handling and clean boot). A successful export does not by
itself establish that migration works. Do not delete the old app.

## Manifest verification

New exports create a companion .json manifest with distribution, logical size,
EXT4 SHA-256 and original EROFS SHA-256. Keep both files together privately.
An incomplete pair is not a valid backup. Verify with:

```sh
python3 verify-legacy-backup.py fedora-build105.ext4.gz fedora-build105.ext4.gz.json --distro fedora --base-sha256 TRUSTED_BASE_SHA256
```

Replace TRUSTED_BASE_SHA256 with the independently verified target EROFS hash
from the trusted distribution catalog, not the manifest. This checks identity
and integrity, not authenticity of an untrusted archive or filesystem health.
No restore is performed. Keep the original application installed.

## Sparse restore staging

The restore helper reconstructs a new verified sparse EXT4 file in private
Termux storage (requires Python 3.11+ and a filesystem supporting hard links).
It does not install into Android or overwrite any existing disk.

```sh
python3 restore-legacy-backup.py fedora-build105.ext4.gz fedora-build105.ext4.gz.json restored-fedora.ext4 --distro fedora --base-sha256 TRUSTED_BASE_SHA256
```

Keep the original app and backup. Destination app import and clean boot are
separate qualification steps. This checks integrity, not filesystem health.
Run synthetic tests with python3 native-dev1/tools/test-restore-legacy-backup.py.

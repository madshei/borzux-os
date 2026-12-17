# Permanent Android signing (H2.2)

The CI must never publish an APK signed by an ephemeral runner debug key.
Both the main and independent Test APK use the same permanent owner key and
must match the pinned public certificate fingerprint. Their application IDs remain distinct.

## Owner setup (outside CI)

On a trusted owner computer with JDK 17, create a PKCS12 keystore only if no
appropriate existing owner key can be recovered:

```sh
keytool -genkeypair -keystore borzux-owner.p12 -storetype PKCS12 -alias borzux -keyalg RSA -keysize 3072 -validity 10000
keytool -list -v -keystore borzux-owner.p12 -alias borzux
```

Keep encrypted offline backups of the keystore and credentials. Do not commit
the keystore, passwords, or Base64 content. Base64 is not encryption.

In repository Settings > Secrets and variables > Actions, set repository secrets:
BX_STORE_B64 (Base64 of the keystore), BX_STORE_PASSWORD, BX_KEY_ALIAS,
BX_KEY_PASSWORD. PKCS12 normally uses the same key and store password.
Set repository variable BX_CERT_SHA256 to the SHA256 certificate fingerprint
from keytool (colon-separated or continuous hex). Keep this fingerprint fixed
across releases; any key rotation requires a deliberately reviewed migration.

CI verifies both APKs using apksigner and publishes the public fingerprint.
Missing secrets or certificate mismatch blocks APK publication; runtime tests
still run. Never replace a missing key with an ephemeral debug key.

## Existing installations

A new permanent key cannot update an old APK signed with an unrelated debug
key. Recover the exact old private key if available, or preserve the installed
app until a tested, non-destructive data migration is available. Do not uninstall
or clear data to bypass a signing mismatch. The independent Test APK has
separate private data and is not an automatic migration route.

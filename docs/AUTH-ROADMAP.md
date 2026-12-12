# Authentication architecture — RC3 and v0.3.0

RC3 retains the Linux PAM and sudo authority. The console frame changes presentation only; the existing terminal path handles input and PAM controls echo. No separate password modal, biometric API, key enrollment or signing bridge is shipped. The first-run bootstrap still permits passwordless sudo until account migration completes; do not treat it as a locked session. Suspend is not a security lock.

## Planned v0.3.0 biometric provider

- Explicit opt-in only after Linux password authentication. Bind an Android Keystore EC P-256 public key to the specific guest/account; root-owned guest enrollment. No Linux password escrow.
- AndroidX BiometricPrompt with BIOMETRIC_STRONG and an authentication-per-use Signature CryptoObject. Invalidate key on enrollment changes where supported. Password fallback remains available.
- A dedicated PAM service or module generates a random one-time challenge, binds it to guest identity, UID, boot/session identifier and purpose (login versus sudo), and rejects expired or repeated challenges. Verify signatures before authorizing a session. No generic JavaScript signing endpoint or automatic unlock on callback.
- Audit the local origin, native bridge, suspend/restore, root and alternate runtime paths. Guest authentication is not disk encryption or protection against a compromised Android host.
- Future glass password UI and sudo prompt integration must keep credential input transient, isolated from diagnostics, clipboard and persistence. Test echo-off, timeout, cancellation, retry and accessibility.

No Android TV, fingerprint or graphical sudo implementation is claimed for RC3.

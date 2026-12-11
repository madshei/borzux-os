#!/bin/bash
# Passwords are handled only by passwd in the guest PTY.
setup_account() (
 set -eu
 printf '\nBORZUX OS — PRIMARY ACCOUNT SETUP\n'
 current=$(id -un)
 [[ $(id -u) == 1000 ]] || { echo 'Open this wizard from the primary desktop account (UID 1000).'; return 1; }
 [[ $current == user ]] || { echo "Primary account already configured: $current"; return 0; }
 printf 'Rename the primary account on the next clean boot? [y/N]: '; read -r answer
 [[ $answer == y || $answer == Y || $answer == yes ]] || return 0
 printf 'Linux username: '; read -r name
 [[ $name =~ ^[a-z][a-z0-9_-]{0,31}$ && $name != root && $name != user ]] || { echo 'Invalid or reserved name'; return 1; }
 if getent passwd "$name" >/dev/null || getent group "$name" >/dev/null || [[ -e /home/$name || -L /home/$name ]]; then echo 'Name/group/home already exists. No accounts changed. Back up and resolve the existing secondary account before migration.'; return 1; fi
 printf 'Rename user to %s, preserve UID/GID and home, and enable password-protected sudo? [y/N]: ' "$name"; read -r answer
 [[ $answer == y || $answer == Y || $answer == yes ]] || return 0
 sudo -v
 if sudo test -e /var/lib/borzux-account/pending || sudo test -e /var/lib/borzux-account/in-progress; then echo "A migration is already staged or recovering. Check the boot migration status and shut down (not suspend) before retrying."; return 1; fi
 # Set a password while the original account is still valid.
 sudo passwd user
 sudo install -d -m 0700 /var/lib/borzux-account
 sudo tee /var/lib/borzux-account/migrate.sh >/dev/null <<'MIGRATE'
#!/bin/bash
# Invoked by Debian init before console and kwtty start. Never log passwords.
set -Eeuo pipefail
state=/var/lib/borzux-account
valid_name() { [[ $1 =~ ^[a-z][a-z0-9_-]{0,31}$ && $1 != root && $1 != user ]]; }
rollback() {
 trap - ERR
 echo 'Borzux account migration interrupted or failed; restoring account database.' >&2
 [[ -f "$state/recovery/ready" ]] || { echo 'Recovery incomplete; manual recovery required.' >&2; return 1; }
 if [ -d /home/"$name" ] && [ ! -e /home/user ]; then mv -- /home/"$name" /home/user || return 1; fi
 for f in passwd shadow group gshadow; do cp -a "$state/recovery/$f" /etc/"$f" || return 1; done
 if [ -f "$state/recovery/kw-user" ]; then cp -a "$state/recovery/kw-user" /etc/sudoers.d/kw-user || return 1; fi
 mv "$state/in-progress" "$state/failed" || return 1
 sync
}
if [ -f "$state/in-progress" ]; then
 read -r name < "$state/in-progress"
 valid_name "$name" || exit 1
 rollback
 exit 1
fi
[ -f "$state/pending" ] || exit 0
read -r name < "$state/pending"
valid_name "$name" || exit 1
[[ $(id -u user) == 1000 && $(id -g user) == 1000 ]] || exit 1
[[ $(getent group 1000 | cut -d: -f1) == user ]] || exit 1
! getent passwd "$name" >/dev/null && ! getent group "$name" >/dev/null && [[ ! -e /home/$name && ! -L /home/$name ]] || exit 1
[[ -d /home/user && ! -L /home/user ]] || exit 1
getent group sudo >/dev/null
# A password must exist before removing the old passwordless sudo rule.
shadow=$(getent shadow user | cut -d: -f2)
[[ -n $shadow && $shadow != '!'* && $shadow != '*'* ]] || exit 1
unset shadow
# Keep a root-only recovery copy before any account mutation.
install -d -m 0700 "$state/recovery"
rm -f "$state/recovery/ready" "$state/recovery/kw-user"
cp -a /etc/passwd /etc/shadow /etc/group /etc/gshadow "$state/recovery/"
if [ -f /etc/sudoers.d/kw-user ]; then cp -a /etc/sudoers.d/kw-user "$state/recovery/"; fi
: > "$state/recovery/ready"
sync
mv "$state/pending" "$state/in-progress"
sync
trap 'rollback; exit 1' ERR
usermod -l "$name" -d "/home/$name" -m -s /usr/bin/zsh user
groupmod -n "$name" user
usermod -aG sudo "$name"
# Only remove upstream's known dedicated rule, not arbitrary local policies.
if [ -f /etc/sudoers.d/kw-user ]; then rm -- /etc/sudoers.d/kw-user; fi
visudo -c >/dev/null
sudo -l -U "$name" >/dev/null
[[ $(id -u "$name") == 1000 && $(id -g "$name") == 1000 ]]
sync
mv "$state/in-progress" "$state/completed"
trap - ERR
sync
printf 'Borzux primary account configured: %s\n' "$name"
MIGRATE
 sudo chmod 0700 /var/lib/borzux-account/migrate.sh
 # Preserve the actual installed init, patch exactly one stable anchor.
 sudo /bin/bash -c 'set -eu
p=/usr/local/sbin/kw-init
hook="/bin/bash /var/lib/borzux-account/migrate.sh || echo Borzux-account-migration-failed >&2"
if ! grep -Fxq "$hook" "$p" && ! grep -Fq "/usr/share/borzux/primary-migrate.sh" "$p"; then
 [ "$(grep -Fxc /usr/lib/kw/rc "$p")" = 1 ] || { echo "Unsupported init layout"; exit 1; }
 t=$(mktemp /usr/local/sbin/.kw-init-borzux.XXXXXX)
 awk -v hook="$hook" '\''{print; if ($0 == "/usr/lib/kw/rc") print hook}'\'' "$p" > "$t"
 chmod --reference="$p" "$t"; chown --reference="$p" "$t"; mv -f "$t" "$p"
fi'
 printf '%s\n' "$name" | sudo tee /var/lib/borzux-account/pending >/dev/null
 sudo chmod 0600 /var/lib/borzux-account/pending
 sync
 printf '\nMigration armed. Save all work, then run sudo poweroff. Boot again using Borzux Home. Do not resume a saved snapshot. After boot run whoami and id. If still user, run sudo ls -l /var/lib/borzux-account.\n'
)
setup_account
result=$?
if [ "$result" != 0 ]; then printf '\nSetup not completed. Review the error above.\n'; fi
exec /usr/bin/zsh -l

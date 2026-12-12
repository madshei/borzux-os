#!/bin/bash
# The guest handles passwords in passwd; never pass a password as a command argument.
setup_account() (
 set -eu
 state=/var/lib/borzux-account
 printf '\nBORZUX OS — PRIMARY ACCOUNT SETUP\n'
 current=$(id -un)
 [[ $(id -u) == 1000 ]] || { echo 'Open this wizard from UID 1000.'; return 1; }
 [[ $current == user ]] || { echo "Primary account already configured: $current"; return 0; }
 # The pristine bootstrap account has NOPASSWD; sudo -v can still request a
 # nonexistent password. Probe an actual noninteractive command instead.
 sudo -n true || { echo 'Initial administrator access unavailable. Use account recovery.'; return 1; }
 if sudo test -e "$state/pending" || sudo test -e "$state/in-progress"; then
  echo 'A migration is pending. Save work and run sudo poweroff; boot again, do not resume.'; return 0
 fi
 if sudo test -e "$state/failed"; then echo 'Previous migration failed. See sudo cat /var/lib/borzux-account/migration.log'; fi
 printf 'Configure your personal Linux account? [y/N]: '; read -r answer || return 1
 if [[ $answer != y && $answer != Y && $answer != yes ]]; then
  sudo install -d -m 0700 "$state"
  sudo touch "$state/deferred"
  echo 'Setup deferred. Reopen Account setup / recovery from Developer tools.'; return 0
 fi
 printf 'Linux username: '; read -r name || return 1
 [[ $name =~ ^[a-z][a-z0-9_-]{0,31}$ && $name != root && $name != user ]] || { echo 'Invalid or reserved name'; return 1; }
 if getent passwd "$name" >/dev/null || getent group "$name" >/dev/null || [[ -e /home/$name || -L /home/$name ]]; then echo 'Name/group/home already exists; no accounts changed.'; return 1; fi
 printf 'Rename user to %s, preserve home, require a password and enable sudo? [y/N]: ' "$name"; read -r answer || return 1
 [[ $answer == y || $answer == Y || $answer == yes ]] || { echo 'Cancelled; no account changes.'; return 0; }
 sudo test -x /usr/share/borzux/primary-migrate.sh || { echo 'Borzux System migration script missing; update system bundle.'; return 1; }
 echo 'Step 1/2: choose your Linux password (input is hidden).'
 sudo passwd user || { echo 'Password setup failed; migration not staged.'; return 1; }
 echo 'Step 2/2: saving migration request.'
 # Root shell writes an atomic request; never run it from a user-controlled directory.
 sudo /bin/bash -c 'set -eu; umask 077; state=/var/lib/borzux-account
 install -d -m 0700 "$state"
 [ ! -e "$state/pending" ] && [ ! -e "$state/in-progress" ] || exit 1
 tmp=$(mktemp "$state/.pending.XXXXXX")
 printf "%s\n" "$1" > "$tmp"
 mv -f "$tmp" "$state/pending"
 rm -f "$state/deferred" "$state/failed"
 sync' borzux-stage "$name" || { echo 'Could not save request.'; return 1; }
 sudo test -s "$state/pending" || { echo 'Request verification failed'; return 1; }
 printf '\nMigration armed. Save work, then run sudo poweroff and boot again. Do not resume a snapshot.\n'
)
setup_account
result=$?
if [ "$result" != 0 ]; then printf '\nSetup not completed. Review the error above.\n'; fi
exec /usr/bin/zsh -l

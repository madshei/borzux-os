#!/bin/bash
# Runs in a real guest PTY. Password entry belongs to passwd, not Android or JS.
# An additional personal account is deliberately separate from the runtime's fixed user.
setup_account() (
 set -eu
 printf '\nBORZUX OS — PERSONAL ACCOUNT SETUP\nBeyond the Kernel\n\n'
 printf 'Create a real Linux account. Existing accounts and files are preserved.\n'
 printf 'The desktop runtime still uses its compatibility account (user).\n'
 printf 'Create a personal account now? [y/N]: '
 read -r answer; [[ $answer == y || $answer == Y || $answer == yes ]] || return 0
 printf 'Full name (optional): '; read -r full
 [[ ${#full} -le 80 && $full != *:* && $full != *$'\r'* ]] || { echo 'Invalid full name'; return 1; }
 printf 'Linux username (lowercase, 1–32 characters): '; read -r name
 [[ $name =~ ^[a-z][a-z0-9_-]{0,31}$ ]] && [[ $name != root && $name != user ]] || { echo 'Invalid or reserved username'; return 1; }
 if getent passwd "$name" >/dev/null || getent group "$name" >/dev/null || [[ -e /home/$name || -L /home/$name ]]; then echo 'Account, group or home already exists; no changes made.'; return 1; fi
 printf 'Grant sudo to the new account (requires its password)? [y/N]: '; read -r admin
 printf 'Create account %s? [y/N]: ' "$name"; read -r answer
 [[ $answer == y || $answer == Y || $answer == yes ]] || return 0
 sudo -v
 sudo useradd --create-home --user-group --shell /usr/bin/zsh --comment "$full" -- "$name"
 if ! sudo passwd "$name"; then
  echo 'Password setup failed. The new account may be locked; use sudo passwd USERNAME to finish. No existing account was changed.'; return 1
 fi
 case "$admin" in y|Y|yes) sudo usermod -aG sudo -- "$name";; esac
 # Existing global Zsh startup initializes Borzux templates in the new home.
 sync
 printf '\nAccount %s created. Open a personal shell with: su - %s\n' "$name" "$name"
 printf 'Open that shell now? [y/N]: '; read -r answer
 case "$answer" in y|Y|yes) su - "$name";; esac
)
setup_account || printf '\nSetup did not finish. Review the error above. Existing accounts are not deleted.\n'
exec /usr/bin/zsh -l

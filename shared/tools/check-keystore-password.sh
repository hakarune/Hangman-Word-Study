#!/usr/bin/env bash
#
# Diagnose a keystore password without changing anything.
#
# setup-signing.sh reads the password with the echo turned off, which is right for
# normal use and useless when the password is being rejected and you cannot see what
# arrived. This echoes it back so you can check, and touches nothing either way.
#
#   bash shared/tools/check-keystore-password.sh <keystore-file>
set -euo pipefail

KEYSTORE="${1:-}"
if [ -z "$KEYSTORE" ] || [ ! -f "$KEYSTORE" ]; then
    echo "usage: $0 <keystore-file>" >&2
    exit 1
fi
if [ ! -t 0 ]; then
    echo "This needs a real terminal." >&2
    exit 1
fi

echo "Keystore: $KEYSTORE"
echo "  sha256: $(sha256sum "$KEYSTORE" | cut -d' ' -f1)"
echo
echo "The password will be VISIBLE as you type, so you can see exactly what arrives."
read -rp "Keystore password: " PASS
echo
printf 'You typed %d characters: [%s]\n' "${#PASS}" "$PASS"
# Anything non-printable, or a stray leading/trailing space, is the usual culprit and
# is invisible in a normal prompt.
printf 'As bytes: '
printf '%s' "$PASS" | od -c | head -3

echo
if keytool -list -keystore "$KEYSTORE" -storepass "$PASS" >/dev/null 2>&1; then
    echo "ACCEPTED. The password is correct for this keystore."
    echo
    echo "Key aliases in it:"
    keytool -list -keystore "$KEYSTORE" -storepass "$PASS" 2>/dev/null \
        | awk -F, '/PrivateKeyEntry/ {print "  " $1}'
    echo
    echo "Now run the real script with the same password:"
    echo "  bash shared/tools/setup-signing.sh \"$KEYSTORE\" hakarune/Hangman-Word-Study"
else
    echo "REJECTED by keytool."
    echo
    echo "keytool's own message:"
    keytool -list -keystore "$KEYSTORE" -storepass "$PASS" 2>&1 | head -4 | sed 's/^/  /'
fi

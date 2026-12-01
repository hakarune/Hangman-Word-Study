#!/usr/bin/env bash
#
# One-time setup: point this at a keystore and it configures the four GitHub
# Actions secrets that .github/workflows/build-apk.yml needs to sign releases.
#
#   ./tools/setup-signing.sh /path/to/release.keystore [owner/repo]
#
# The password is read from the terminal and never written to disk, never echoed,
# and never passed as a command-line argument (which would land in your shell
# history and in /proc). It goes straight to keytool and to `gh secret set`.
set -euo pipefail

KEYSTORE="${1:-}"
REPO="${2:-$(gh repo view --json nameWithOwner --jq .nameWithOwner)}"
# Accept a bare repo name; gh needs owner/repo and silently 404s without it.
case "$REPO" in
    */*) ;;
    *) REPO="$(gh api user --jq .login)/$REPO" ;;
esac

if [ -z "$KEYSTORE" ] || [ ! -f "$KEYSTORE" ]; then
    echo "usage: $0 <keystore-file> [owner/repo]" >&2
    exit 1
fi

# Without a terminal, `read -rsp` gets EOF immediately and `set -e` kills the
# script with no output at all - which looks like it did nothing. Say so instead.
if [ ! -t 0 ]; then
    cat >&2 <<'MSG'
This script needs an interactive terminal: it prompts for your keystore password
and reads it with the echo turned off, which requires a TTY.

You are running it somewhere without one (a pipe, a CI step, or an assistant's
shell). Open a normal terminal session and run it again from there.
MSG
    exit 1
fi

echo "Keystore: $KEYSTORE"
echo "Repo:     $REPO"
echo

read -rsp "Keystore (store) password: " STORE_PASS; echo
if ! keytool -list -keystore "$KEYSTORE" -storepass "$STORE_PASS" >/dev/null 2>&1; then
    echo "That password did not open the keystore." >&2
    exit 1
fi

# Discover the alias rather than asking for it; a keystore usually holds one key.
mapfile -t ALIASES < <(
    keytool -list -keystore "$KEYSTORE" -storepass "$STORE_PASS" 2>/dev/null \
        | awk -F, '/PrivateKeyEntry/ {print $1}'
)
if [ "${#ALIASES[@]}" -eq 0 ]; then
    echo "No private key entries found in that keystore." >&2
    exit 1
elif [ "${#ALIASES[@]}" -eq 1 ]; then
    ALIAS="${ALIASES[0]}"
    echo "Found key alias: $ALIAS"
else
    echo "This keystore holds several keys:"
    printf '  %s\n' "${ALIASES[@]}"
    read -rp "Which alias? " ALIAS
fi

read -rsp "Key password (press Enter if same as the keystore password): " KEY_PASS; echo
[ -z "$KEY_PASS" ] && KEY_PASS="$STORE_PASS"

# Non-destructive check that the key password is right: generating a CSR needs the
# private key but changes nothing in the keystore.
if ! keytool -certreq -alias "$ALIAS" -keystore "$KEYSTORE" \
        -storepass "$STORE_PASS" -keypass "$KEY_PASS" >/dev/null 2>&1; then
    echo "The key password is wrong for alias '$ALIAS'." >&2
    exit 1
fi
echo "Key password verified."
echo

base64 -w0 "$KEYSTORE" | gh secret set KEYSTORE_BASE64 --repo "$REPO"
printf '%s' "$STORE_PASS"  | gh secret set KEYSTORE_PASSWORD --repo "$REPO"
printf '%s' "$ALIAS"       | gh secret set KEY_ALIAS --repo "$REPO"
printf '%s' "$KEY_PASS"    | gh secret set KEY_PASSWORD --repo "$REPO"

echo
echo "Done. Secrets now set on $REPO:"
gh secret list --repo "$REPO"
echo
echo "Next: push a tag to cut a signed release, e.g."
echo "    git tag v0.4.0 && git push origin v0.4.0"

#!/usr/bin/env bash
# Contrôle avant publication d'une version.
# Usage : check-privacy.sh <app.apk> <notes.md>
set -euo pipefail

apk="$1"; notes="$2"
failed=0
fail() { echo "CONFIDENTIALITÉ : $1" >&2; failed=1; }

bash "$(dirname "$0")/check-source.sh" || failed=1

secrets='(ghp|gho|ghu|ghs)_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|-----BEGIN [A-Z ]*PRIVATE KEY-----'

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
unzip -q "$apk" -d "$work/apk"

# L'APK contient les mentions de bibliothèques tierces : seuls les jetons, les clés et les termes privés y sont cherchés.
grep -rqaE "$secrets" "$work/apk" && fail "jeton ou clé privée dans l'APK"
if [ -n "${PRIVATE_TERMS:-}" ]; then
    printf '%s\n' "$PRIVATE_TERMS" | tr -d '\r' | sed '/^[[:space:]]*$/d' > "$work/terms"
    if [ -s "$work/terms" ]; then
        grep -rqiaF -f "$work/terms" "$work/apk" "$notes" && fail "terme privé dans la publication"
    fi
fi

# Le certificat de signature ne doit contenir que le nom de l'application.
signer="${ANDROID_HOME}/build-tools/37.0.0/apksigner"
dn="$("$signer" verify --print-certs "$apk" | grep 'certificate DN' | sed 's/.*certificate DN: //')"
[ "$dn" = "CN=Echeo" ] || fail "certificat de signature inattendu"

[ "$failed" -eq 0 ] && echo "Contrôle de confidentialité réussi."
exit "$failed"

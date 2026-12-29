#!/usr/bin/env bash
# Contrôle du code et de tout l'historique : rien de privé ne doit partir dans ce dépôt public.
# PRIVATE_TERMS (ou le fichier ~/echeo-cle/termes-prives.txt) : un terme par ligne, jamais affiché.
set -euo pipefail

failed=0
fail() { echo "CONFIDENTIALITÉ : $1" >&2; failed=1; }

secrets='(ghp|gho|ghu|ghs)_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|-----BEGIN [A-Z ]*PRIVATE KEY-----'
iban='\b[A-Z]{2}[0-9]{2}( ?[0-9]{4}){5}'
email='[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+\.(com|fr|net|org|eu)\b'
noreply='[A-Za-z0-9._%+-]+@users\.noreply\.github\.com|noreply@github\.com'

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

# Messages, auteurs et contenu de tous les commits, puis fichiers suivis.
{
    git log --all --format='%an %ae %cn %ce%n%B' -p --no-color -- . ':!gradlew' ':!gradlew.bat' ':!gradle/wrapper'
    git log --all --format='%an %ae %cn %ce%n%B'
    git grep -hI '' -- . ':!gradlew' ':!gradlew.bat' || true
} > "$work/all"

# Pas de « commande | grep -q » : avec pipefail, une détection pourrait être ignorée.
sed -E "s/$noreply//g" "$work/all" > "$work/clean"
if grep -qE "$secrets|$iban|$email" "$work/clean"; then
    fail "jeton, IBAN ou adresse e-mail dans le code ou l'historique"
fi

terms="${PRIVATE_TERMS:-}"
if [ -z "$terms" ] && [ -f "$HOME/echeo-cle/termes-prives.txt" ]; then
    terms="$(cat "$HOME/echeo-cle/termes-prives.txt")"
fi
printf '%s\n' "$terms" | tr -d '\r' | sed '1s/^\xEF\xBB\xBF//; /^[[:space:]]*$/d' > "$work/terms"
if [ -s "$work/terms" ]; then
    grep -qiF -f "$work/terms" "$work/all" && fail "terme privé dans le code ou l'historique"
else
    echo "Attention : aucun terme privé défini, noms et banque non vérifiés." >&2
fi

git log --all --format='%ae%n%ce' > "$work/authors"
if grep -qvE "^($noreply)$" "$work/authors"; then
    fail "un commit n'utilise pas l'adresse noreply de GitHub"
fi

git ls-files > "$work/files"
if grep -qiE '\.(jks|keystore|p12|b64)$|(^|/)local\.properties$|sauvegarde.*\.json$' "$work/files"; then
    fail "clé, sauvegarde ou fichier local suivi par git"
fi

[ "$failed" -eq 0 ] && echo "Contrôle du code réussi."
exit "$failed"

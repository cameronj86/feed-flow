#!/usr/bin/env bash
# Signs a personal FeedFlow build. The first run creates the key; every later one must use the same key.
# Usage: sign-personal-build.sh <unsigned.apk>
# Needs apksigner and keytool (Debian: sudo apt install apksigner default-jre-headless).
set -euo pipefail

KEY="${FEEDFLOW_KEY:-$HOME/.local/share/feedflow-signing/feedflow-release.p12}"
ALIAS=feedflow

[[ $# -eq 1 && -f "$1" ]] || { echo "usage: $0 <unsigned.apk>" >&2; exit 2; }
for tool in apksigner keytool; do
  command -v "$tool" >/dev/null || { echo "error: $tool is missing: sudo apt install apksigner default-jre-headless" >&2; exit 1; }
done

IN="$1"
OUT="${IN%.apk}"
OUT="${OUT%-unsigned}-signed.apk"

umask 077
if [[ ! -f "$KEY" ]]; then
  echo "No key at $KEY."
  echo "If you have signed a build before, stop here and restore the key from your backup:"
  echo "a new key can't update the installed app."
  read -rp "Type 'new' to create a key: " answer
  [[ "$answer" == new ]] || exit 1
  mkdir -p "$(dirname "$KEY")"
  # keytool asks for the password itself, so it never shows up in the process list or the shell history
  keytool -genkeypair -storetype PKCS12 -keystore "$KEY" -alias "$ALIAS" \
    -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=FeedFlow personal build"
  echo
  echo "Created $KEY. Back up this file and its password now."
  echo
fi

rm -f "$OUT"
apksigner sign --ks "$KEY" --ks-key-alias "$ALIAS" --out "$OUT" "$IN"
rm -f "$OUT.idsig"
chmod 644 "$OUT"

echo
apksigner verify --print-certs "$OUT" | grep 'certificate SHA-256'
echo "Signed: $OUT"
echo "The SHA-256 above has to be the same for every build."

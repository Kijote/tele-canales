#!/usr/bin/env bash
# Ejecutar una vez en una terminal con acceso a los secretos de Actions.
set -euo pipefail
umask 077
repo=Kijote/tele-canales
dir="${XDG_DATA_HOME:-$HOME/.local/share}/tele-canales/firma"
alias_firma=telecanales
if ! existentes=$(gh secret list --repo "$repo" --json name --jq '.[].name'); then
    echo "La sesión de GitHub necesita permiso Secrets: write sobre $repo." >&2
    exit 1
fi
nombres=(ANDROID_KEYSTORE_BASE64 ANDROID_KEYSTORE_PASSWORD ANDROID_KEY_ALIAS ANDROID_KEY_PASSWORD)
for nombre in "${nombres[@]}"; do
    if grep -Fxq "$nombre" <<< "$existentes"; then
        if [[ ! -s "$dir/subida-pendiente" ]]; then
            echo "Ya existe $nombre. Se conserva la firma actual." >&2
            exit 1
        fi
    fi
done

mkdir -p "$dir"
if [[ ! -f "$dir/clave.p12" ]]; then
    if [[ -e "$dir/subida-pendiente" ]]; then
        echo "Restaurá el respaldo de la firma antes de reintentar." >&2
        exit 1
    fi
    openssl rand -hex 32 > "$dir/password"
    keytool -genkeypair -keystore "$dir/clave.p12" -storetype PKCS12 \
        -storepass:file "$dir/password" -keypass:file "$dir/password" \
        -alias "$alias_firma" -keyalg RSA -keysize 3072 -validity 10000 \
        -dname "CN=Tele Canales"
fi
keytool -list -keystore "$dir/clave.p12" -storepass:file "$dir/password" -alias "$alias_firma" >/dev/null
echo "$repo" > "$dir/subida-pendiente"
for nombre in "${nombres[@]}"; do
    if grep -Fxq "$nombre" <<< "$existentes"; then continue; fi
    case "$nombre" in
        ANDROID_KEYSTORE_BASE64) base64 -w0 "$dir/clave.p12" ;;
        ANDROID_KEY_ALIAS) printf '%s' "$alias_firma" ;;
        *) tr -d '\r\n' < "$dir/password" ;;
    esac | gh secret set "$nombre" --repo "$repo"
done
rm "$dir/subida-pendiente"
echo "Firma configurada. Guardá un respaldo privado de clave.p12 y password de $dir antes de eliminar este entorno."

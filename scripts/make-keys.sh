#!/usr/bin/env bash
# Creates the RSA key pair that User Service uses to sign access tokens (RS256).
# The files go to keys/ (or to JWT_KEY_DIR). They are never committed:
# keys/ and *.pem are both listed in .gitignore.
set -euo pipefail
cd "$(dirname "$0")/.."

dir="${JWT_KEY_DIR:-keys}"
if [ -e "$dir/jwt-private.pem" ]; then
  echo "$dir/jwt-private.pem already exists, not overwriting it." >&2
  exit 1
fi

umask 077
mkdir -p "$dir"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$dir/jwt-private.pem"
openssl pkey -in "$dir/jwt-private.pem" -pubout -out "$dir/jwt-public.pem"
chmod 644 "$dir/jwt-public.pem"
echo "Created $dir/jwt-private.pem and $dir/jwt-public.pem (RSA 2048)."

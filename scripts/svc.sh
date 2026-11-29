#!/usr/bin/env bash
# Runs a Maven command for one service, with the settings from .env loaded.
# Example: scripts/svc.sh user-service spring-boot:run
set -euo pipefail
cd "$(dirname "$0")/.."

service="${1:-}"
if [ -z "$service" ] || [ ! -d "backend/$service" ]; then
  echo "Usage: scripts/svc.sh <service> <maven goals>   (for example: user-service spring-boot:run)" >&2
  exit 1
fi
shift

if [ ! -f .env ]; then
  echo "No .env file. Run scripts/make-env.sh first." >&2
  exit 1
fi

set -a
# shellcheck disable=SC1091
. ./.env
set +a

cd "backend/$service"
exec ./mvnw "$@"

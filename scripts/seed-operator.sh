#!/usr/bin/env bash
# Creates an operator account and prints its generated password once.
# There is no endpoint for operators (docs/api/user-service.md, section 1).
# Example: scripts/seed-operator.sh 01712345678 "Rahim Transport"
set -euo pipefail
cd "$(dirname "$0")/.."

if [ "$#" -ne 2 ]; then
  echo "Usage: scripts/seed-operator.sh <phone> <full name>" >&2
  exit 1
fi

# The phone and the name travel as environment variables, so spaces in the name need no quoting.
export BUSMATE_SEED_OPERATOR_PHONE="$1"
export BUSMATE_SEED_OPERATOR_NAME="$2"

# A short run without a web server: the seeder creates the account, prints the password and the program ends.
exec scripts/svc.sh user-service spring-boot:run -q "-Dspring-boot.run.arguments=--spring.main.web-application-type=none --spring.main.banner-mode=off --logging.level.root=WARN"

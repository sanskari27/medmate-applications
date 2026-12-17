#!/bin/bash
# Forced command for the GitHub Actions key. Holds the deploy lock until exit.
set -euo pipefail
umask 077
state="${HOME}/.medmate-deploy"
mkdir -p "$state"
exec 9>"$state/lock"
flock 9
node "$state/dispatch.mjs"
status=$?
flock -u 9 || true
exit "$status"

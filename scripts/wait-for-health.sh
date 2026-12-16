#!/usr/bin/env bash
set -euo pipefail

url="$1"
timeout="${2:-120}"

echo "Waiting for $url (max ${timeout}s)"
deadline=$((SECONDS + timeout))
until curl -sf "$url" | grep -q '"status":"UP"'; do
  if [ "$SECONDS" -ge "$deadline" ]; then
    echo "Timed out waiting for $url" >&2
    exit 1
  fi
  sleep 2
done
echo "$url is UP"
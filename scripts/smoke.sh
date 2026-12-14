#!/usr/bin/env bash
set -euo pipefail

ORDER_URL="${ORDER_URL:-http://localhost:8080}"
INVENTORY_URL="${INVENTORY_URL:-http://localhost:8081}"
TIMEOUT="${TIMEOUT:-30}"
SKU="smoke-$(date +%s)"

fail() {
  echo "SMOKE FAILED: $*" >&2
  exit 1
}

echo "Seeding stock for $SKU"
curl -sf -X PUT "$INVENTORY_URL/stock/$SKU" \
  -H 'Content-Type: application/json' \
  -d '{"availableQuantity": 10}' > /dev/null || fail "could not seed stock"

echo "Creating order"
location=$(curl -sf -i -X POST "$ORDER_URL/orders" \
  -H 'Content-Type: application/json' \
  -d "{\"customerId\":\"smoke\",\"items\":[{\"productId\":\"$SKU\",\"quantity\":1,\"unitPrice\":5.00}]}" \
  | tr -d '\r' | awk 'tolower($1)=="location:" {print $2}') || fail "could not create order"
[ -n "$location" ] || fail "no Location header in response"

echo "Waiting for $location to be CONFIRMED (max ${TIMEOUT}s)"
deadline=$((SECONDS + TIMEOUT))
while [ "$SECONDS" -lt "$deadline" ]; do
  body=$(curl -sf "$location") || fail "could not fetch $location"
  case "$body" in
    *'"status":"CONFIRMED"'*)
      curl -sf "$INVENTORY_URL/stock/$SKU" | grep -q '"availableQuantity":9' \
        || fail "order confirmed but stock was not reduced to 9"
      echo "SMOKE OK"
      exit 0
      ;;
    *'"status":"CANCELLED"'*)
      fail "order was cancelled: $body"
      ;;
  esac
  sleep 1
done

fail "order not CONFIRMED within ${TIMEOUT}s"
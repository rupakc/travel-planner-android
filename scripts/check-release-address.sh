#!/usr/bin/env bash
# Checks the server address built into a release (gradle.properties, or the file given).
#
# A release must use https. A name under sslip.io belongs to someone else, so it is only a warning until Voyager has its
# own domain; then set the repository variable REQUIRE_OWN_DOMAIN to "true" and it fails (web repo, docs/Deployment-GCP.md).
set -euo pipefail

file="${1:-$(dirname "$0")/../gradle.properties}"
failed=0
for name in PROD_BASE_URL WEB_BASE_URL; do
  url=$(sed -n "s/^$name=//p" "$file")
  if [[ ! "$url" =~ ^https://[A-Za-z0-9.-]+$ ]]; then
    echo "::error::$name must be an https address without a path: '$url'"
    failed=1
  elif [[ "${url,,}" =~ (^https://|\.)(sslip|nip)\.io$ ]]; then
    if [[ "${REQUIRE_OWN_DOMAIN:-}" == true ]]; then
      echo "::error::$name is not on Voyager's own domain: $url"
      failed=1
    else
      echo "::warning::$name is not on Voyager's own domain yet: $url"
    fi
  fi
done
exit "$failed"

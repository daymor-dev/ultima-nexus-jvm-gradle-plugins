#!/usr/bin/env bash
set -euo pipefail

dir="${1:-$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)}"
manifest="$dir/central-bundles.txt"
base_url="${BASE_URL:-https://central.sonatype.com}"
type="${PUBLISHING_TYPE:-USER_MANAGED}"
prefix="${DEPLOYMENT_NAME:-$(basename "$dir")}"
start_at="${START_AT:-1}"
max_wait="${MAX_WAIT_SECONDS:-3600}"
poll="${POLL_SECONDS:-15}"

: "${CENTRAL_USER:?set CENTRAL_USER to the Central Portal user token name}"
: "${CENTRAL_TOKEN:?set CENTRAL_TOKEN to the Central Portal user token}"
[[ -f "$manifest" ]] || { echo "Missing $manifest" >&2; exit 1; }
case "$type" in
  USER_MANAGED) target=VALIDATED ;;
  AUTOMATIC) target=PUBLISHED ;;
  *) echo "PUBLISHING_TYPE must be USER_MANAGED or AUTOMATIC" >&2; exit 1 ;;
esac

auth() { printf 'header = "Authorization: Bearer %s"\n' "$(printf '%s:%s' "$CENTRAL_USER" "$CENTRAL_TOKEN" | base64 -w0)"; }

state_of() { sed -n 's/.*"deploymentState"[[:space:]]*:[[:space:]]*"\([A-Z_]*\)".*/\1/p' <<<"$1" | head -n1; }

bundles=()
while IFS=$'\t' read -r file components bytes sha; do
  [[ -z "$file" || "$file" == \#* ]] && continue
  bundles+=("$file|$components|$bytes|$sha")
done <"$manifest"
total="${#bundles[@]}"
ids=()
n=0
for entry in "${bundles[@]}"; do
  n=$((n + 1))
  IFS='|' read -r file components bytes sha <<<"$entry"
  if (( n < start_at )); then continue; fi
  actual="$(sha256sum "$dir/$file" | cut -d' ' -f1)"
  [[ "$actual" == "$sha" ]] || { echo "$file does not match the checksum in the manifest" >&2; exit 1; }
  echo "[$n/$total] uploading $file ($components components, $bytes bytes)"
  id="$(curl --fail-with-body --silent --show-error --request POST --config <(auth) \
        --form "bundle=@$dir/$file;type=application/octet-stream" \
        "$base_url/api/v1/publisher/upload?publishingType=$type&name=$prefix-$n-of-$total")"
  echo "[$n/$total] deployment id $id; waiting for $target"
  ids+=("$id")
  waited=0
  while true; do
    body="$(curl --fail-with-body --silent --show-error --request POST --config <(auth) \
            "$base_url/api/v1/publisher/status?id=$id")"
    state="$(state_of "$body")"
    echo "[$n/$total] $state"
    if [[ "$state" == "$target" ]] || { [[ "$target" == VALIDATED ]] && [[ "$state" == PUBLISHING || "$state" == PUBLISHED ]]; }; then
      break
    fi
    if [[ "$state" == FAILED ]]; then
      echo "Deployment $id FAILED. Fix the cause, drop it in the Portal (or: curl --request DELETE --config <(...) $base_url/api/v1/publisher/deployment/$id), then resume with START_AT=$n." >&2
      echo "$body" >&2
      exit 1
    fi
    waited=$((waited + poll))
    (( waited <= max_wait )) || { echo "Timed out after ${max_wait}s waiting for $target (last state $state); resume with START_AT=$n after checking the Portal." >&2; exit 1; }
    sleep "$poll"
  done
done

echo "All uploaded bundles reached $target. Deployment ids, in order: ${ids[*]:-none}"
if [[ "$type" == USER_MANAGED ]]; then
  echo "Publish them in this order, each only after the previous is PUBLISHED (Portal: https://central.sonatype.com/publishing/deployments, or"
  echo "POST $base_url/api/v1/publisher/deployment/<id>; a bundle that should not go out is dropped with DELETE on the same URL):"
  for id in "${ids[@]}"; do echo "  $id"; done
fi

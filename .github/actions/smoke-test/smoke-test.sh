#!/usr/bin/env bash
# The checks behind the smoke-test action. Usage, also on your own computer:
#
#   BASE_URL=https://d1234abcd.cloudfront.net bash smoke-test.sh
set -euo pipefail

base="${BASE_URL:?Set BASE_URL, such as https://d1234abcd.cloudfront.net}"
base="${base%/}"
deadline=$((SECONDS + ${TIMEOUT_SECONDS:-300}))
body=$(mktemp)
summary="${GITHUB_STEP_SUMMARY:-/dev/null}"

echo "### Smoke test: $base" >> "$summary"

# check <description> <path> <test>: GETs the path until it answers 200 and <test> (a command
# that reads the body on standard input) succeeds, or the deadline passes.
check() {
  local description="$1" path="$2" test="$3" status
  while true; do
    status=$(curl --silent --show-error --output "$body" --write-out '%{http_code}' \
      --max-time 10 --user-agent "LootDrop-smoke-test" "$base$path" 2> /dev/null) || status="no answer"

    if [ "$status" = 200 ] && bash -c "$test" < "$body"; then
      echo "✅ $description"
      echo "- ✅ $description" >> "$summary"
      return 0
    fi

    if [ "$SECONDS" -ge "$deadline" ]; then
      echo "::error title=Smoke test failed::$description: GET $base$path answered $status"
      echo "First 500 bytes of the response:"
      head -c 500 "$body" || true
      echo
      echo "- ❌ $description: GET \`$path\` answered $status" >> "$summary"
      return 1
    fi

    echo "… $description: GET $path answered $status; trying again in 10 seconds"
    sleep 10
  done
}

# Spring Boot's health endpoint: UP once the database and the app itself are ready.
check "The API is healthy" "/api/actuator/health" 'jq -e ".status == \"UP\"" > /dev/null'

# A public endpoint served from the database: proves CloudFront, the load balancer, the API and
# PostgreSQL all work together, without depending on Steam or Epic being up right now.
check "The API answers from the database" "/api/epic/free-games" 'jq -e ".freeNow | type == \"array\"" > /dev/null'

# The web app, from S3 through CloudFront.
check "The web app loads" "/" 'grep -q "<div id=\"root\">"'

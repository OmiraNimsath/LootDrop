#!/usr/bin/env bash
# Writes a table of test counts to the GitHub Actions job summary.
#
# Usage: junit-summary.sh "<title>" <junit-report.xml>...
#
# Works with any JUnit XML report (Maven Surefire, Vitest, ...): it adds up the
# tests/failures/errors/skipped attributes of every <testsuite> element.
set -eu

title="$1"
shift
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"

if [ "$#" -eq 0 ]; then
  echo "### $title: no test reports found" >> "$summary"
  exit 0
fi

# sum <attribute> <files...>: total of that attribute over all <testsuite> tags.
sum() {
  local attribute="$1"
  shift
  { grep -ho '<testsuite [^>]*' "$@" || true; } \
    | { grep -o " $attribute=\"[0-9]*\"" || true; } \
    | { grep -o '[0-9]*' || true; } \
    | awk '{ total += $1 } END { print total + 0 }'
}

{
  echo "### $title"
  echo "| Total | Failures | Errors | Skipped |"
  echo "|---|---|---|---|"
  echo "| $(sum tests "$@") | $(sum failures "$@") | $(sum errors "$@") | $(sum skipped "$@") |"
} >> "$summary"

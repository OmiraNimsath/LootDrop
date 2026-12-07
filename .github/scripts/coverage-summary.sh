#!/usr/bin/env bash
# Writes a table of line coverage per package, from JaCoCo's CSV report, to the GitHub Actions
# job summary. The build itself enforces the minimum (see the jacoco-maven-plugin "check" rule in
# backend/pom.xml); this only shows the numbers.
#
# Usage: coverage-summary.sh <jacoco.csv>
set -eu

csv="$1"
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"

if [ ! -f "$csv" ]; then
  echo "### Coverage: no JaCoCo report found" >> "$summary"
  exit 0
fi

# CSV columns: GROUP,PACKAGE,CLASS,INSTRUCTION_MISSED,INSTRUCTION_COVERED,BRANCH_MISSED,
# BRANCH_COVERED,LINE_MISSED,LINE_COVERED,...
# per_package prints "<package> <covered> <lines>" per package; the last line is "TOTAL ...".
per_package=$(awk -F, '
  NR > 1 {
    package = $2
    sub(/^com\.omiranimsath\.lootdrop\.?/, "", package)
    if (package == "") package = "(root)"
    missed[package] += $8; covered[package] += $9
    all_missed += $8; all_covered += $9
  }
  END {
    for (package in missed) print package, covered[package], missed[package] + covered[package]
    print "TOTAL", all_covered, all_missed + all_covered
  }
' "$csv")

{
  echo "$per_package" | awk '$1 == "TOTAL" { printf "### Backend line coverage: %.1f%%\n\n", 100 * $2 / $3 }'
  echo "| Package | Lines covered |"
  echo "| --- | ---: |"
  echo "$per_package" | grep -v '^TOTAL ' | sort \
    | awk '{ printf "| %s | %.1f%% (%d of %d) |\n", $1, 100 * $2 / $3, $2, $3 }'
} >> "$summary"

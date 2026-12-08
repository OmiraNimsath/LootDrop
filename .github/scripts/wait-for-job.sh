#!/usr/bin/env bash
# Waits for a job of another workflow's run for this same commit, if there is such a run.
#
# A merge to main can change both the infrastructure and the app. The Infrastructure and Deploy
# workflows then start together, and the deploy must not use, say, a task definition the
# Terraform apply is still changing. So each deploy step first waits for the matching apply job.
# If the commit didn't touch infra/, there is no Infrastructure run, and this returns at once.
#
# Usage: wait-for-job.sh <workflow file> <job name>
#   for example: wait-for-job.sh infra.yml "Apply staging"
# Needs: GH_TOKEN (with actions: read), GITHUB_SHA.
set -euo pipefail

workflow="$1"
job="$2"
deadline=$((SECONDS + 5400)) # 90 minutes: a production apply waits for a person's approval

# The other run is created at the same moment as this one; give the API a few seconds to list it.
sleep 10
run=$(gh run list --workflow "$workflow" --commit "$GITHUB_SHA" --event push --limit 1 \
  --json databaseId --jq '.[0].databaseId // empty')

if [ -z "$run" ]; then
  echo "No $workflow run for this commit; nothing to wait for."
  exit 0
fi
echo "Waiting for \"$job\" in $workflow run $run"

while true; do
  run_state=$(gh run view "$run" --json status,conclusion --jq '.status + " " + (.conclusion // "")')
  job_state=$(gh run view "$run" --json jobs \
    --jq ".jobs[] | select(.name == \"$job\") | .status + \" \" + (.conclusion // \"\")")

  case "$job_state" in
    "completed success" | "completed skipped")
      echo "\"$job\" finished: ${job_state#completed }."
      exit 0
      ;;
    completed*)
      echo "::error::\"$job\" in $workflow ended with ${job_state#completed }; not deploying on top of it."
      exit 1
      ;;
  esac

  # A job that never started (an earlier job failed) doesn't appear once the run is over.
  if [ -z "$job_state" ] && [[ "$run_state" == completed* ]]; then
    if [ "$run_state" = "completed success" ]; then
      echo "$workflow finished without running \"$job\"."
      exit 0
    fi
    echo "::error::$workflow ended with ${run_state#completed } before \"$job\" ran; not deploying."
    exit 1
  fi

  if [ "$SECONDS" -ge "$deadline" ]; then
    echo "::error::Gave up waiting for \"$job\" after 90 minutes."
    exit 1
  fi
  sleep 20
done

#!/usr/bin/env bash
# After the nightly plan of one stack: opens an issue when AWS no longer matches the Terraform
# code (drift), updates it while the drift lasts, and closes it once they match again.
#
# Usage: terraform-drift-issue.sh <stack> <plan-exit-code> <plan-output-file>
#   plan-exit-code: from terraform plan -detailed-exitcode: 0 matches, 2 differs
# Needs: GH_TOKEN, and the AWS sign-in (to learn the account number).
set -euo pipefail

stack="$1"
exit_code="$2"
plan_file="$3"
title="Infrastructure drift in $stack"
body_file=$(mktemp)

gh label create drift --color D93F0B --description "AWS doesn't match the Terraform code" --force > /dev/null

open_issue=$(gh issue list --state open --label drift --search "\"$title\" in:title" \
  --json number,title --jq ".[] | select(.title == \"$title\") | .number" | head -n 1)

if [ "$exit_code" = 0 ]; then
  if [ -n "$open_issue" ]; then
    gh issue close "$open_issue" --comment "AWS matches the Terraform code for \`$stack\` again ($(date -u +%Y-%m-%d))."
    echo "Closed drift issue #$open_issue."
  else
    echo "No drift in $stack."
  fi
  exit 0
fi

# Public repository: hide email addresses and the AWS account number, as in plan comments.
account=$(aws sts get-caller-identity --query Account --output text 2> /dev/null || echo "no-account")
plan=$(grep -v -E 'Refreshing state\.\.\.|Reading\.\.\.$|Read complete after' "$plan_file" \
  | sed -E -e "s/$account/<account>/g" \
    -e 's/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/<email>/g' \
  | head -c 60000 || true)

cat > "$body_file" << EOF
The nightly check found that AWS no longer matches the Terraform code on \`main\` for the \`$stack\` stack: someone changed something outside Terraform, or a change on \`main\` hasn't been applied.

What to do (docs/runbook.md, "Drift"): read the plan below. If the change in AWS was wrong, run the Infrastructure workflow to put things back. If it was right, make the same change in the Terraform code.

<details><summary>The plan, $(date -u +%Y-%m-%d)</summary>

\`\`\`
$plan
\`\`\`

</details>

[Workflow run]($GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID)
EOF

if [ -n "$open_issue" ]; then
  gh issue comment "$open_issue" --body-file "$body_file" > /dev/null
  echo "Drift in $stack: updated issue #$open_issue."
else
  gh issue create --title "$title" --label drift --body-file "$body_file"
fi

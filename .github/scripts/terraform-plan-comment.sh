#!/usr/bin/env bash
# Posts a stack's Terraform plan on the pull request: one comment per stack, which later runs edit
# instead of adding another.
#
# Usage: terraform-plan-comment.sh <stack> <outcome> <plan-output-file>
#   outcome: the plan step's outcome (success or failure)
# Needs: GH_TOKEN, PR_NUMBER, HEAD_SHA, and the AWS sign-in (to learn the account number).
set -euo pipefail

stack="$1"
outcome="$2"
plan_file="$3"
marker="<!-- terraform-plan:$stack -->"
body_file=$(mktemp)

# The repository is public, so its comments are too: hide email addresses and the AWS account
# number. Also drop the "Refreshing state..." lines, which only list what Terraform read.
account=$(aws sts get-caller-identity --query Account --output text 2> /dev/null || echo "no-account")
plan=$(grep -v -E 'Refreshing state\.\.\.|Reading\.\.\.$|Read complete after' "$plan_file" \
  | sed -E -e "s/$account/<account>/g" \
    -e 's/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/<email>/g' || true)

# A comment holds at most 65,536 characters.
limit=60000
if [ "${#plan}" -gt "$limit" ]; then
  plan="${plan:0:$limit}
...
(Cut short here. The whole plan is in the workflow run's log.)"
fi

if [ "$outcome" = success ]; then
  result=$(grep -E '^(Plan: |No changes\.)' <<< "$plan" | tail -n 1 || true)
  heading="✅ Terraform plan for \`$stack\`: ${result:-see below}"
else
  heading="❌ Terraform plan for \`$stack\` failed"
fi

cat > "$body_file" << EOF
$marker
### $heading

<details><summary>Show the plan</summary>

\`\`\`
$plan
\`\`\`

</details>

For commit ${HEAD_SHA:0:7}, [workflow run]($GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID). Nothing is applied until the change reaches \`main\`.
EOF

existing=$(gh api --paginate "repos/$GITHUB_REPOSITORY/issues/$PR_NUMBER/comments" \
  --jq ".[] | select(.body | startswith(\"$marker\")) | .id" | head -n 1)

if [ -n "$existing" ]; then
  gh api --method PATCH "repos/$GITHUB_REPOSITORY/issues/comments/$existing" -F "body=@$body_file" > /dev/null
  echo "Updated the plan comment for $stack."
else
  gh api --method POST "repos/$GITHUB_REPOSITORY/issues/$PR_NUMBER/comments" -F "body=@$body_file" > /dev/null
  echo "Posted the plan comment for $stack."
fi

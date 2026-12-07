#!/usr/bin/env bash
# Turns the repository's settings into Terraform variables for one stack: each becomes a
# TF_VAR_<name> environment variable for the rest of the job. A setting that is empty is left
# out, so the Terraform variable keeps its default (null) instead of becoming "".
#
# Reads these environment variables, which the workflow maps from the repository's settings
# (see infra/README.md, "2. Connect GitHub"):
#   STACK                        shared, staging or production
#   TF_STATE_BUCKET              variable: the Terraform state bucket
#   OWNER_EMAIL                  secret: gets budget and alarm emails; sends alerts until there is a domain
#   PRODUCTION_DOMAIN            optional variable, such as lootdrop.example.com
#   PRODUCTION_CERTIFICATE_ARN   optional variable: its ACM certificate in us-east-1
#   STAGING_DOMAIN               optional variable, such as staging.lootdrop.example.com
#   STAGING_CERTIFICATE_ARN      optional variable
#   STAGING_DESIRED_COUNT        optional variable: 0 stops staging's services to save money
set -euo pipefail

: "${STACK:?}"
: "${TF_STATE_BUCKET:?Set the repository variable TF_STATE_BUCKET (see infra/README.md)}"
: "${OWNER_EMAIL:?Set the repository secret OWNER_EMAIL (see infra/README.md)}"

# pass <name> <value>: sets TF_VAR_<name>, unless the value is empty.
pass() {
  if [ -n "$2" ]; then
    echo "TF_VAR_$1=$2" >> "$GITHUB_ENV"
  fi
}

owner_list="[\"$OWNER_EMAIL\"]"

case "$STACK" in
  shared)
    domain="${PRODUCTION_DOMAIN:-}"
    if [ -n "$domain" ]; then
      # With a domain, alerts come from it, and the owner's address must be verified as a
      # recipient while SES is in the sandbox.
      pass domain_name "$domain"
      pass sender_email "alerts@$domain"
      pass ses_verified_recipients "$owner_list"
    else
      # Without one, the owner's own address is the sender, and verifying it as the sender also
      # lets it receive.
      pass sender_email "$OWNER_EMAIL"
    fi
    pass budget_emails "$owner_list"
    ;;

  staging | production)
    upper=$(echo "$STACK" | tr '[:lower:]' '[:upper:]')
    domain_setting="${upper}_DOMAIN"
    certificate_setting="${upper}_CERTIFICATE_ARN"

    pass state_bucket "$TF_STATE_BUCKET"
    pass alarm_emails "$owner_list"
    pass domain_name "${!domain_setting:-}"
    pass certificate_arn "${!certificate_setting:-}"

    if [ "$STACK" = staging ]; then
      pass api_desired_count "${STAGING_DESIRED_COUNT:-}"
      pass worker_desired_count "${STAGING_DESIRED_COUNT:-}"
    fi
    ;;

  *)
    echo "::error::Unknown stack '$STACK': expected shared, staging or production."
    exit 1
    ;;
esac

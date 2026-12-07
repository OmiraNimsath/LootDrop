#!/usr/bin/env bash
# Registers a new revision of an ECS task definition that runs another tag of the same image,
# and prints its ARN. Everything else (CPU, memory, environment, secrets, roles, logging) is
# copied from the newest revision, which Terraform may have changed since the last deploy.
#
# Usage: ecs-new-revision.sh <family> <image tag>
#   family:    for example lootdrop-staging-api
#   image tag: the commit SHA the image was built from
set -euo pipefail

family="$1"
tag="$2"
current=$(mktemp)
next=$(mktemp)

aws ecs describe-task-definition --task-definition "$family" --include TAGS --output json > "$current"

# In the "app" container, replace the image's tag (after the last ":") and keep the registry
# and repository. Then drop the fields AWS adds to a registered revision (ARN, revision number,
# status, ...), which register-task-definition doesn't accept.
jq --arg tag "$tag" '
  .taskDefinition
  | .containerDefinitions |= map(
      if .name == "app" then .image = (.image | sub(":[^:/]+$"; "")) + ":" + $tag else . end)
  | del(.taskDefinitionArn, .revision, .status, .requiresAttributes, .compatibilities,
        .registeredAt, .registeredBy, .deregisteredAt)
' "$current" > "$next"

# Keep the tags Terraform set (Project, Environment, ...), if any.
tags=$(jq -c '.tags // []' "$current")
if [ "$tags" != "[]" ]; then
  jq --argjson tags "$tags" '. + {tags: $tags}' "$next" > "$next.tagged" && mv "$next.tagged" "$next"
fi

image=$(jq -r '.containerDefinitions[] | select(.name == "app") | .image' "$next")
echo "New $family revision runs $image" >&2

aws ecs register-task-definition --cli-input-json "file://$next" \
  --query 'taskDefinition.taskDefinitionArn' --output text

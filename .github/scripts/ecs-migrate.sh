#!/usr/bin/env bash
# Runs the database migration as a one-off ECS task and waits for it. Fails, with the task's
# log, unless the task exits with code 0 (see MigrateAndExit in the backend).
#
# Usage: ecs-migrate.sh <cluster> <task-definition-arn> <subnet-ids> <security-group-id> <log-group>
#   subnet-ids: comma-separated
set -euo pipefail

cluster="$1"
task_definition="$2"
subnets="$3"
security_group="$4"
log_group="$5"

echo "Starting the migration task ($task_definition)"
task=$(aws ecs run-task \
  --cluster "$cluster" \
  --task-definition "$task_definition" \
  --launch-type FARGATE \
  --started-by "github-run-${GITHUB_RUN_ID:-local}" \
  --network-configuration "awsvpcConfiguration={subnets=[$subnets],securityGroups=[$security_group],assignPublicIp=ENABLED}" \
  --query 'tasks[0].taskArn' --output text)

if [ -z "$task" ] || [ "$task" = None ]; then
  echo "::error::ECS didn't start the migration task."
  exit 1
fi
task_id="${task##*/}"
echo "Task $task_id started; waiting for it to finish"

# Polls every 6 seconds for up to 10 minutes; the migration itself takes well under a minute.
aws ecs wait tasks-stopped --cluster "$cluster" --tasks "$task"

read -r exit_code stop_reason < <(aws ecs describe-tasks --cluster "$cluster" --tasks "$task" \
  --query 'tasks[0].[containers[?name==`app`].exitCode | [0], stoppedReason]' --output text)

# The container's log stream is <prefix>/<container>/<task id> (see modules/ecs-service).
echo "::group::Migration log"
aws logs get-log-events --log-group-name "$log_group" --log-stream-name "app/app/$task_id" \
  --start-from-head --query 'events[].message' --output text 2> /dev/null | tr '\t' '\n' | tail -n 200 \
  || echo "(no log found)"
echo "::endgroup::"

if [ "$exit_code" != 0 ]; then
  echo "::error title=Migration failed::The migration task exited with code $exit_code ($stop_reason). The services were not changed."
  exit 1
fi
echo "Migration finished (exit code 0)."

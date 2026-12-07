#!/usr/bin/env bash
# Points an ECS service at a new task definition revision and waits until the new version is
# running and healthy.
#
# ECS starts new tasks before stopping old ones. If the new tasks keep failing, the deployment
# circuit breaker rolls back to the last version that worked; the service is then "stable"
# again, but on the old version. So this checks which version the service ended up on, not
# only that it is stable.
#
# Usage: ecs-deploy-service.sh <cluster> <service> <task-definition-arn>
set -euo pipefail

cluster="$1"
service="$2"
task_definition="$3"

echo "Deploying $task_definition to $service"
aws ecs update-service --cluster "$cluster" --service "$service" \
  --task-definition "$task_definition" --query 'service.serviceName' --output text > /dev/null

# Up to 20 minutes, in polls of 15 seconds; checking the rollout state each time.
deadline=$((SECONDS + 1200))
while true; do
  read -r rollout running desired < <(aws ecs describe-services --cluster "$cluster" --services "$service" \
    --query "services[0].deployments[?taskDefinition=='$task_definition'] | [0].[rolloutState, runningCount, desiredCount]" \
    --output text)

  case "$rollout" in
    COMPLETED)
      echo "✅ $service runs the new version ($running of $desired tasks)."
      exit 0
      ;;
    FAILED | None)
      # None: the deployment is gone, replaced by the circuit breaker's rollback.
      reason=$(aws ecs describe-services --cluster "$cluster" --services "$service" \
        --query 'services[0].events[0:5].message' --output text | tr '\t' '\n')
      echo "::error title=Deploy of $service failed::The new tasks didn't become healthy, so ECS rolled back to the previous version."
      echo "Latest service events:"
      echo "$reason"
      exit 1
      ;;
  esac

  if [ "$SECONDS" -ge "$deadline" ]; then
    echo "::error title=Deploy of $service timed out::Still $rollout after 20 minutes ($running of $desired tasks running)."
    exit 1
  fi
  echo "… $service: $rollout, $running of $desired new tasks running"
  sleep 15
done

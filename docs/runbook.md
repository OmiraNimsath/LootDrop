# Runbook

What to do when LootDrop on AWS needs attention: an alarm email, a bad release, a bill that's too
high, or the end of the project. Each section stands on its own.

Names below use `<env>` for `staging` or `production`. The commands use the AWS CLI with
credentials for the account and region `ap-south-1`
(`aws configure set region ap-south-1`).

## Where to look first

| What | Where |
| --- | --- |
| Overview: requests, errors, checks, alerts, queues | CloudWatch → Dashboards → `lootdrop-<env>` |
| Logs | CloudWatch → Log groups → `/ecs/lootdrop-<env>-api`, `-worker`, `-migrate` (kept 14 days) |
| Services and tasks | ECS → Clusters → `lootdrop-<env>` |
| Queues | SQS → `lootdrop-<env>-price-checks`, `lootdrop-<env>-notifications`, and each one's `-dlq` |
| Releases | GitHub → Actions → Deploy (each run's summary names the image it deployed) |

The logs are JSON, one object per line, so **CloudWatch Logs Insights** can filter on any field.
Useful queries (pick the log group, then paste):

```
# Errors in the last hour, newest first
fields @timestamp, log.logger, message, error.message
| filter log.level = "ERROR"
| sort @timestamp desc

# Everything one request did (the X-Request-Id response header, or requestId in any log line)
fields @timestamp, log.level, message
| filter requestId = "<the id>"
| sort @timestamp asc
```

## Alarms

Every alarm emails `OWNER_EMAIL` through the SNS topic `lootdrop-<env>-alarms`, and emails again
when it's back to OK.

### `lootdrop-<env>-price-checks-dlq-has-messages` / `lootdrop-<env>-notifications-dlq-has-messages`

**Meaning:** a message failed 5 times and was moved to a dead-letter queue. A price check or an
alert is stuck. Something is broken, not just slow.

1. Read the message: SQS → the `-dlq` queue → **Send and receive messages** → **Poll for
   messages**. A price-check message lists tracker IDs; a notification message holds the
   notification's ID.
2. Find why it failed: search the worker's log group for that ID, or use the error query above
   around the time of the alarm.
3. Fix the cause (release a fix, or wait out a Steam or Discord outage).
4. Send the messages back to be processed: SQS → the `-dlq` queue → **Start DLQ redrive** →
   **Redrive to source queue(s)**. Or from the command line:

   ```sh
   aws sqs start-message-move-task --source-arn <the dead-letter queue's ARN>
   ```

Redriving is safe even if some messages were already handled: the consumers are idempotent
([ADR 0004](adr/0004-sqs-and-transactional-outbox.md)), so a notification that was sent is not
sent again. Messages stay in a dead-letter queue for 14 days.

### `lootdrop-<env>-price-check-failures`

**Meaning:** more than half of the price checks failed for 15 minutes.

- Usually Steam: it's down, or it's limiting LootDrop's requests (HTTP 429). Check the worker's
  log for `GameStoreUnavailableException` or 429s. The worker backs off by itself (each failure
  waits twice as long as the last, up to the 6-hour check interval), so it recovers on its own
  when Steam does. Nothing to do but wait.
- If Steam works in a browser but checks keep failing, Steam may have changed its response. The
  log shows the parsing error. Compare a live response with the fixtures in
  `backend/src/test/resources`, update the parser and its tests, and release.

### `lootdrop-<env>-api-5xx`

**Meaning:** the API answered with more than 5 server errors in 5 minutes.

1. Run the error query on `/ecs/lootdrop-<env>-api`.
2. If it started with a release, [roll back](#roll-back-a-release) first and investigate after.
3. If the errors mention the database (connections refused, timeouts), check RDS → `lootdrop` →
   Monitoring: CPU, free storage, connections.

### `lootdrop-<env>-api-no-healthy-task`

**Meaning:** no API task has passed the load balancer's health check for 5 minutes. The site
loads, but every API call fails.

1. ECS → `lootdrop-<env>` → `lootdrop-<env>-api` → **Events** says why tasks stop (failed
   health checks, can't pull the image, out of memory, Fargate Spot interruption).
2. **Stopped tasks** → a task → **Stopped reason** and **Exit code**, and its log stream.
3. If tasks fail at startup with a configuration error after a Terraform change, fix and
   release; after a deploy, [roll back](#roll-back-a-release).
4. On staging, Fargate Spot capacity can be taken back by AWS. ECS starts a new task by itself
   within minutes; if the alarm clears on its own, that was it.

If staging is scaled to zero on purpose, this alarm stays in ALARM. That's expected.

### `lootdrop-<env>-worker-not-running`

**Meaning:** no worker task has run for 10 minutes, so prices aren't checked and alerts aren't
sent. The worker runs on Fargate Spot, so AWS may have interrupted it; ECS replaces it.

Check ECS → `lootdrop-<env>-worker` → **Events**, as for the API above. If it keeps failing, its
log says why.

### Budget emails ("AWS Budgets: lootdrop has exceeded...")

AWS Budgets emails when the month's bill passes US$10, US$25, or is forecast to pass US$25. A
budget only warns: it never stops anything. See [Costs](../README.md#costs) for what to expect,
then [save money](#save-money) or [tear down](#tear-everything-down).

## Releases

### Deploy

A merge into `main` deploys by itself: the **Deploy** workflow builds the image, deploys staging,
smoke-tests it, and waits for approval before production. To approve: Actions → the Deploy run →
**Review deployments** → `production` → **Approve and deploy**.

If the smoke test fails on staging, production isn't deployed. The run's log says which check
failed and what came back.

### Roll back a release

1. Find the last good image: GitHub → Actions → Deploy → the last successful run before the bad
   one. Its summary shows the image tag, the full commit SHA it was built from.
2. Actions → **Deploy** → **Run workflow** → branch `main`, image-tag: that SHA.
3. It deploys that image to staging and, after approval, production. It doesn't build anything.

The registry keeps the newest 30 images, so any of the last 30 releases can be restored this way.

**Database migrations don't roll back.** The old code runs against the new schema. That works as
long as each migration is backwards compatible with the release before it: add columns and
tables, don't rename or drop them in the same release that stops using them. Remove the old
column in a later release, once no running code needs it.

If a migration itself fails, the deploy stops before touching the services, and the old version
keeps running. The migrate step prints the task's log. Fix the migration and release again.

### Infrastructure changes

Terraform changes are applied by the **Infrastructure** workflow when they reach `main`, staging
first, production after approval (see [infra/README.md](../infra/README.md)).

The **Drift check** workflow plans every stack each night against `main`. If AWS no longer
matches, it opens an issue labelled `drift` with the plan. Either:

- someone changed something by hand that should stay: put the change in Terraform and release
  it; or
- the change shouldn't be there: run **Infrastructure** → **Run workflow** on `main` to apply the
  code again.

The issue closes by itself after the next clean check.

## Save money

**Scale staging to zero** when you're not using it (saves about US$15 a month):

1. GitHub → Settings → Secrets and variables → Actions → Variables → set `STAGING_DESIRED_COUNT`
   to `0`.
2. Actions → **Infrastructure** → **Run workflow** on `main`.

Staging's API and worker stop. Its web app still loads, but API calls fail, and its
`api-no-healthy-task` alarm goes off. Deploys still update staging's task definitions and skip
its smoke test. Set the variable back to `1` (or delete it) and run the workflow again to start
it.

The load balancer, the database and public IPv4 addresses cost money whether anything runs or
not. To stop paying for those, tear down.

## Rotate a secret

- **The database password:** in `infra/live/shared/main.tf`, add `password_version = 2` (one more
  than the current value) to `module "database"`, and release it. Terraform makes a new password
  and sets it in RDS and Secrets Manager. Running tasks keep their connections until they
  restart, so then redeploy the current image (Deploy → Run workflow with the image-tag of the
  current release) so every task reads the new password.
- **The encryption key** (`lootdrop-<env>/encryption-key`): don't rotate it by replacing the
  secret. It encrypts the Discord webhook URLs stored in the database, and those would no longer
  decrypt. Rotating it needs code that decrypts with the old key and encrypts with the new one.

## Let anyone receive alert emails (SES production access)

SES starts in the sandbox: it only delivers to verified addresses, at most 200 emails a day.
Fine for a demo; other people's alert emails aren't delivered.

1. Add a domain first ([infra/README.md](../infra/README.md#adding-a-domain)), so alerts come
   from `alerts@<your domain>` signed with DKIM. Mail from your own domain is far more likely to
   reach inboxes, and AWS is more likely to approve the request.
2. SES console (region `ap-south-1`) → **Account dashboard** → **Request production access**.
   Describe the use: alerts that users opted into, sent when a watched game's price changes, a
   few per user per month; bounces and complaints are handled by SES's account-level
   suppression list.
3. AWS usually answers within a day. Nothing in LootDrop changes afterwards.

## Tear everything down

When the project is over, or to stop all charges. **This deletes all data.** It's the one time
Terraform runs from your computer, with administrator credentials, because the pipeline's roles
can't delete the state bucket or the roles themselves.

You need the state bucket name (`lootdrop-tfstate-<account number>`) and, in each `infra/live/*`
folder, a `terraform.tfvars` copied from `terraform.tfvars.example` and filled in.

1. **Empty each environment's web app bucket** (Terraform won't delete a bucket with files in
   it). The bucket names are in each environment's `terraform output -json deploy`
   (`site_bucket`):

   ```sh
   aws s3 rm s3://<site bucket> --recursive
   ```

2. **Destroy production, then staging:**

   ```sh
   cd infra/live/production
   terraform init -backend-config="bucket=lootdrop-tfstate-<account number>"
   terraform destroy
   ```

   Then the same in `infra/live/staging`.

3. **Turn off the database's deletion protection and empty the image registry**, then destroy
   `shared`:

   ```sh
   aws rds modify-db-instance --db-instance-identifier lootdrop --no-deletion-protection --apply-immediately
   aws ecr list-images --repository-name lootdrop --query 'imageIds[*]' --output json > images.json
   aws ecr batch-delete-image --repository-name lootdrop --image-ids file://images.json
   cd infra/live/shared
   terraform init -backend-config="bucket=lootdrop-tfstate-<account number>"
   terraform destroy
   ```

   RDS takes a final snapshot, `lootdrop-final`, before deleting the instance. Keep it to restore
   the data later, or delete it to stop its storage charge:
   `aws rds delete-db-snapshot --db-snapshot-identifier lootdrop-final`.

4. **Optional: remove the bootstrap** (the GitHub roles and the state bucket). They cost almost
   nothing, so you can keep them to set LootDrop up again later. To remove them: in
   `infra/bootstrap/main.tf`, delete the `lifecycle { prevent_destroy = true }` block on the
   state bucket, empty the bucket including old versions (S3 console → the bucket → **Empty**),
   then run `terraform destroy` in `infra/bootstrap`.

5. Delete the repository variables (Settings → Secrets and variables → Actions), so the
   workflows skip their AWS jobs again.

Secrets Manager keeps deleted secrets for 7 days before removing them for good. Setting
LootDrop up again within that time fails with "a secret with this name is already scheduled for
deletion". Delete it at once with
`aws secretsmanager delete-secret --secret-id <name> --force-delete-without-recovery`.

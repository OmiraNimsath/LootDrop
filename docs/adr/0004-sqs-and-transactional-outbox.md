# 0004. SQS queues, with a transactional outbox for alerts

Status: Accepted (December 2026)

## Context

Two kinds of slow, unreliable work happen in the background:

1. **Price checks.** Asking Steam for prices takes time, Steam limits how often it may be asked,
   and requests sometimes fail.
2. **Alerts.** Sending an email (SES) or a Discord message can fail or time out, and must not
   happen twice for the same alert.

An alert must be sent if and only if the price change that caused it was saved. Saving the price
in the database and then sending the alert is two separate systems. If the app crashes between
them, either the alert is lost (saved, not sent) or sent for a change that was rolled back. This
is the "dual write" problem.

## Decision

**Two SQS queues, each with a dead-letter queue.**

- The scheduler (one worker at a time, through ShedLock) finds the price trackers that are due
  and puts them on the `price-checks` queue in batches of up to 50.
- Workers read the queue, ask Steam for the batch's prices in one request, and record them.
- A message that fails is tried again after its visibility timeout. After 5 tries it moves to
  the dead-letter queue, and an alarm emails the owner.

**Alerts go through a transactional outbox.**

- When a check finds a change that matches someone's alert rule, the alert is inserted into the
  `notification` table **in the same database transaction as the new price**. Both are saved, or
  neither is.
- Every few seconds, the outbox relay (`OutboxRelay`, one worker at a time) moves new rows to
  the `notifications` queue.
- The notification worker reads the queue and sends the email and the Discord message. Before
  sending, it locks the row and checks its status, so a message delivered twice sends once.

## Consequences

- No lost alerts and no alerts for changes that weren't saved. A crash at any point leaves the
  row in the outbox, and the relay queues it again.
- Delivery is "at least once" all the way, so every consumer is **idempotent**: a price check
  recorded twice changes nothing the second time, and an alert row that is already sent isn't
  sent again. The integration tests check that a sale sends exactly one alert by email and
  Discord, and that a send that fails for a moment is retried until it goes through.
- More workers can be added: SQS hands each message to one worker at a time, and ShedLock keeps
  the scheduler and the relay to one worker at a time.
- Failures are visible: a message that keeps failing ends up in a dead-letter queue with an
  alarm, instead of being retried forever or dropped. The [runbook](../runbook.md) explains how
  to redrive it.
- An alert can be up to a few seconds late (the relay interval). That's fine for price alerts.
- More moving parts than calling Discord directly: two queues, two dead-letter queues, a relay,
  and a status on each notification row. That is the cost of the guarantees above.
- Locally, ElasticMQ provides the same SQS API (see [0008](0008-aws-sdk-and-local-emulators.md)),
  so the code that runs on AWS is the code that is tested.
